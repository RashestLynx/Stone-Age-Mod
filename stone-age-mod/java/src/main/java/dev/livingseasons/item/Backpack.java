package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.arms.Worn;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Worn on the back, in a slot of its own next to the one for the shield. While it is there the inventory has 27 more
 * slots, between its own and the hotbar. What is in them is kept in the backpack itself, so it stays in it wherever the backpack goes.
 */
public class Backpack extends Item {
	public static final int SLOTS = 27;
	/** Where its slots are in the inventory: the back right after all of the game's own, and then what is in it. */
	public static final int BACK = 46, FIRST = 47, END = FIRST + SLOTS;
	/** Three more rows above the game's own, with a title over each three: that is this much taller. */
	public static final int TALLER = 74;
	private static final Identifier NOTHING_WORN = LivingSeasons.id("container/slot/backpack");

	/** What somebody wears on the back. Others see it too. */
	private static final AttachmentType<ItemStack> WORN = AttachmentRegistry.create(LivingSeasons.id("back"),
		b -> b.persistent(ItemStack.OPTIONAL_CODEC).syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));

	public static final Item BACKPACK = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("backpack")), Backpack::new,
		new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));

	public Backpack(Properties props) {
		super(props);
	}

	/** The color of the parachute on it, if it has one. */
	public static @org.jspecify.annotations.Nullable DyeColor chute(ItemStack pack) {
		return pack.is(BACKPACK) ? pack.get(DataComponents.BASE_COLOR) : null;
	}

	@Override
	public net.minecraft.network.chat.Component getName(ItemStack s) {
		return chute(s) == null ? super.getName(s) : net.minecraft.network.chat.Component.translatable("item.living_seasons.parachute_backpack");
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(BACKPACK));
		PayloadTypeRegistry.playC2S().register(Key.TYPE, Key.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Key.TYPE, (payload, context) -> key(context.player()));
		ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
			if (!(dead instanceof ServerPlayer p) || p.isSpectator() || p.level().getGameRules().get(GameRules.KEEP_INVENTORY)) return;
			ItemStack pack = worn(p);
			wear(p, ItemStack.EMPTY);
			if (!pack.isEmpty()) p.drop(pack, true, false);
		});
		// Whoever kept their things keeps this too.
		ServerPlayerEvents.COPY_FROM.register((old, now, alive) -> {
			if (!worn(old).isEmpty()) wear(now, worn(old));
		});
	}

	/** The player pressed the key that puts it on or takes it off. */
	public record Key() implements CustomPacketPayload {
		public static final Type<Key> TYPE = new Type<>(LivingSeasons.id("backpack"));
		public static final StreamCodec<ByteBuf, Key> CODEC = StreamCodec.unit(new Key());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Whether this is the inventory of somebody with a backpack on. */
	public static boolean shown(AbstractContainerMenu menu) {
		return menu instanceof InventoryMenu && menu.slots.get(BACK).getItem().is(BACKPACK);
	}

	public static ItemStack worn(Player p) {
		return p.getAttachedOrElse(WORN, ItemStack.EMPTY);
	}

	public static void wear(Player p, ItemStack pack) {
		if (pack.isEmpty()) p.removeAttached(WORN);
		else p.setAttached(WORN, pack);
	}

	/** Whatever is on the back: a backpack, or else a bag or a quiver. */
	private static ItemStack any(Player p) {
		return worn(p).isEmpty() ? Worn.get(p, Worn.BACK) : worn(p);
	}

	private static void set(Player p, ItemStack s) {
		wear(p, s.is(BACKPACK) ? s : ItemStack.EMPTY);
		Worn.put(p, Worn.BACK, s.is(BACKPACK) ? ItemStack.EMPTY : s);
	}

	static void rustle(Player p) {
		p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1, 0.9F);
	}

	/** On if there is one in the pockets, or else off if there is room for it. Sneaking, it takes off what is on the shoulders. */
	public static void key(Player p) {
		if (!p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu) return;
		if (p.isShiftKeyDown()) {
			Worn.off(p);
			return;
		}
		Inventory pockets = p.getInventory();
		ItemStack pack = any(p);
		if (!pack.isEmpty()) {
			int free = pockets.getFreeSlot();
			if (free < 0) return;
			set(p, ItemStack.EMPTY);
			pockets.setItem(free, pack);
			rustle(p);
			return;
		}
		for (int i = 0; i < pockets.getContainerSize(); i++) {
			if (!pockets.getItem(i).is(BACKPACK)) continue;
			wear(p, pockets.removeItemNoUpdate(i));
			rustle(p);
			return;
		}
	}

	/** Onto the back. One that is there already comes into the hand. */
	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		ItemStack pack = p.getItemInHand(hand), was = any(p);
		p.setItemInHand(hand, was);
		set(p, pack);
		rustle(p);
		return InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(was);
	}

	/** What did not fit in the pockets goes in here. True if some of it did. */
	public static boolean overflow(Player p, ItemStack rest) {
		if (rest.isEmpty() || !rest.getItem().canFitInsideContainerItems() || worn(p).isEmpty()) return false;
		int before = rest.getCount();
		rest.setCount(new Contents(worn(p)).addItem(rest.copy()).getCount());
		return rest.getCount() < before;
	}

	/** Not into another one, nor into a shulker box: it would have no end. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	/** If it burns, what was in it falls out. */
	@Override
	public void onDestroyed(ItemEntity e) {
		ItemContainerContents in = e.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		if (in != null) ItemUtils.onContainerDestroyed(e, in.nonEmptyItemsCopy());
	}

	/** What is in one, written back into it at every change. */
	public static class Contents extends SimpleContainer {
		private final ItemStack pack;
		private ItemContainerContents written;

		public Contents(ItemStack pack) {
			super(SLOTS);
			this.pack = pack;
			written = pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
			written.copyInto(getItems());
		}

		/** Still the same backpack, and nobody else changed what is in it. */
		boolean holds(ItemStack other) {
			return pack == other && pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY) == written;
		}

		@Override
		public void setChanged() {
			super.setChanged();
			written = ItemContainerContents.fromItems(getItems());
			pack.set(DataComponents.CONTAINER, written);
		}
	}

	/** The back of a player: first the backpack, then what is in it. */
	public static class Back implements Container {
		private final Player p;
		private Contents contents;

		public Back(Player p) {
			this.p = p;
		}

		private Contents in() {
			ItemStack pack = worn(p);
			if (pack.isEmpty()) return contents = null;
			if (contents == null || !contents.holds(pack)) contents = new Contents(pack);
			return contents;
		}

		@Override
		public int getContainerSize() {
			return 1 + SLOTS;
		}

		@Override
		public boolean isEmpty() {
			return worn(p).isEmpty();
		}

		@Override
		public ItemStack getItem(int i) {
			if (i == 0) return any(p);
			Contents in = in();
			return in == null ? ItemStack.EMPTY : in.getItem(i - 1);
		}

		@Override
		public ItemStack removeItem(int i, int n) {
			if (i == 0) return n > 0 ? removeItemNoUpdate(0) : ItemStack.EMPTY;
			Contents in = in();
			return in == null ? ItemStack.EMPTY : in.removeItem(i - 1, n);
		}

		@Override
		public ItemStack removeItemNoUpdate(int i) {
			if (i > 0) {
				Contents in = in();
				return in == null ? ItemStack.EMPTY : in.removeItemNoUpdate(i - 1);
			}
			ItemStack pack = any(p);
			set(p, ItemStack.EMPTY);
			return pack;
		}

		@Override
		public void setItem(int i, ItemStack stack) {
			if (i == 0) {
				set(p, stack);
				return;
			}
			Contents in = in();
			if (in != null) in.setItem(i - 1, stack);
		}

		@Override
		public void setChanged() {
			if (contents != null && contents.holds(worn(p))) contents.setChanged();
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}

		@Override
		public void clearContent() {
			set(p, ItemStack.EMPTY);
		}
	}

	/** The slot on the back, for a backpack or any other bag. */
	public static class BackSlot extends Slot {
		public BackSlot(Back back) {
			super(back, 0, 77, 44);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return stack.is(BACKPACK) || container instanceof Back back && Worn.fits(back.p, stack);
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public Identifier getNoItemIcon() {
			return NOTHING_WORN;
		}

		@Override
		public void setByPlayer(ItemStack now, ItemStack was) {
			if (!now.isEmpty() && container instanceof Back back && !back.p.level().isClientSide()) rustle(back.p);
			super.setByPlayer(now, was);
		}
	}

	/** One of the 27, there only while a backpack is worn. */
	public static class PackSlot extends Slot {
		public PackSlot(Back back, int i) {
			super(back, 1 + i, 8 + i % 9 * 18, 92 + i / 9 * 18);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return isActive() && stack.getItem().canFitInsideContainerItems();
		}

		@Override
		public boolean isActive() {
			return !container.isEmpty();
		}
	}
}
