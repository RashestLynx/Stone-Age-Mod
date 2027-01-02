package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.age.Locks;
import dev.livingseasons.item.Backpack;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** A quiver, a bag or an ammo box over each shoulder, and one on the back where no backpack is. What shoots finds its ammo in there as well. */
public final class Worn {
	public static final int RIGHT = 0, LEFT = 1, BACK = 2;
	/** Where the slots of the shoulders are in the inventory: after those of the backpack. */
	public static final int SLOTS = Backpack.END;
	private static final Identifier NOTHING = LivingSeasons.id("container/slot/shoulder");
	private static final List<AttachmentType<ItemStack>> ON = Stream.of("right_shoulder", "left_shoulder", "bag_on_back").map(n -> AttachmentRegistry.<ItemStack>create(LivingSeasons.id(n),
		b -> b.persistent(ItemStack.OPTIONAL_CODEC).syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()))).toList();

	private Worn() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
			if (!(dead instanceof ServerPlayer p) || p.isSpectator() || p.level().getGameRules().get(GameRules.KEEP_INVENTORY)) return;
			for (int i = 0; i < 3; i++) {
				ItemStack s = get(p, i);
				put(p, i, ItemStack.EMPTY);
				if (!s.isEmpty()) p.drop(s, true, false);
			}
		});
		// Whoever kept their things keeps these too.
		ServerPlayerEvents.COPY_FROM.register((old, now, alive) -> {
			for (int i = 0; i < 3; i++) if (!get(old, i).isEmpty()) put(now, i, get(old, i));
		});
	}

	public static ItemStack get(Player p, int where) {
		return p.getAttachedOrElse(ON.get(where), ItemStack.EMPTY);
	}

	public static void put(Player p, int where, ItemStack s) {
		if (s.isEmpty()) p.removeAttached(ON.get(where));
		else p.setAttached(ON.get(where), s);
	}

	public static boolean fits(Player p, ItemStack s) {
		return s.getItem() instanceof Bag && !Locks.locked(p, s);
	}

	public static List<ItemStack> all(Player p) {
		return Stream.of(RIGHT, LEFT, BACK).map(i -> get(p, i)).filter(s -> !s.isEmpty()).toList();
	}

	/** What is in the pockets, and then what is worn. */
	public static List<ItemStack> carried(Player p) {
		List<ItemStack> l = new ArrayList<>();
		for (ItemStack s : p.getInventory()) l.add(s);
		l.addAll(all(p));
		return l;
	}

	public static void rustle(Player p) {
		p.level().playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1, 0.9F);
	}

	/** Puts it on where there is room: a bag on the back first, a quiver or an ammo box over the right shoulder. */
	public static boolean on(Player p, ItemStack s) {
		if (!fits(p, s)) return false;
		boolean bag = !(s.getItem() instanceof Quiver || s.getItem() instanceof AmmoBox);
		for (int i : bag ? new int[]{BACK, RIGHT, LEFT} : new int[]{RIGHT, LEFT, BACK}) {
			if (!get(p, i).isEmpty() || i == BACK && !Backpack.worn(p).isEmpty()) continue;
			put(p, i, s.copyAndClear());
			rustle(p);
			return true;
		}
		return false;
	}

	/** Takes the last of them off the shoulders, into the pockets. */
	public static boolean off(Player p) {
		int free = p.getInventory().getFreeSlot();
		for (int i : new int[]{LEFT, RIGHT}) {
			ItemStack s = get(p, i);
			if (s.isEmpty() || free < 0) continue;
			put(p, i, ItemStack.EMPTY);
			p.getInventory().setItem(free, s);
			rustle(p);
			return true;
		}
		return false;
	}

	/** Opens one that is worn, for as long as it is. */
	public static void open(ServerPlayer p, ItemStack s) {
		if (s.getItem() instanceof Bag b) b.open(p, s, () -> all(p).stream().anyMatch(o -> o == s));
	}

	/** Reads and writes what is on the shoulder itself. */
	private static class Shoulder extends SimpleContainer {
		private final Player p;
		private final int where;

		Shoulder(Player p, int where) {
			super(1);
			this.p = p;
			this.where = where;
		}

		@Override
		public boolean isEmpty() {
			return get(p, where).isEmpty();
		}

		@Override
		public ItemStack getItem(int i) {
			return get(p, where);
		}

		@Override
		public ItemStack removeItem(int i, int n) {
			return n > 0 ? removeItemNoUpdate(i) : ItemStack.EMPTY;
		}

		@Override
		public ItemStack removeItemNoUpdate(int i) {
			ItemStack s = get(p, where);
			put(p, where, ItemStack.EMPTY);
			return s;
		}

		@Override
		public void setItem(int i, ItemStack s) {
			put(p, where, s);
		}

		@Override
		public void clearContent() {
			put(p, where, ItemStack.EMPTY);
		}
	}

	/** One over each shoulder, in the same column as the one for the back. */
	public static class ShoulderSlot extends Slot {
		private final Player p;

		public ShoulderSlot(Player p, int where) {
			super(new Shoulder(p, where), 0, 77, where == RIGHT ? 8 : 26);
			this.p = p;
		}

		@Override
		public boolean mayPlace(ItemStack s) {
			return fits(p, s);
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}

		@Override
		public Identifier getNoItemIcon() {
			return NOTHING;
		}

		@Override
		public void setByPlayer(ItemStack now, ItemStack was) {
			if (!now.isEmpty() && !p.level().isClientSide()) rustle(p);
			super.setByPlayer(now, was);
		}
	}
}
