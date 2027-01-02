package dev.livingseasons.arms;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Use it to open it, sneak and use it to put it on. What is in it stays in it, wherever it goes. */
public class Bag extends Item {
	private static final List<MenuType<ChestMenu>> TYPES = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);
	public final int rows;

	public Bag(Properties props, int rows) {
		super(props);
		this.rows = rows;
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		ItemStack bag = p.getItemInHand(hand);
		if (p.isSecondaryUseActive() && Worn.on(p, bag)) return InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(ItemStack.EMPTY);
		open(p, bag, () -> p.getItemInHand(hand) == bag);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Stays open only while it is still where it was. */
	void open(Player p, ItemStack bag, BooleanSupplier there) {
		Worn.rustle(p);
		p.openMenu(new SimpleMenuProvider((id, pockets, who) -> new Menu(id, pockets, new Contents(bag, rows), there), bag.getHoverName()));
	}

	/** What may be put into it. */
	public boolean takes(ItemStack s) {
		return s.getItem().canFitInsideContainerItems();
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
		private final ItemStack bag;

		public Contents(ItemStack bag, int rows) {
			super(rows * 9);
			this.bag = bag;
			bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(getItems());
		}

		@Override
		public void setChanged() {
			super.setChanged();
			bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
		}
	}

	public static class Menu extends ChestMenu {
		private final Contents in;
		private final BooleanSupplier there;

		public Menu(int id, Inventory pockets, Contents in, BooleanSupplier there) {
			super(TYPES.get(in.getContainerSize() / 9 - 1), id, pockets, in, in.getContainerSize() / 9);
			this.in = in;
			this.there = there;
		}

		/** Open for as long as it is in the hand or worn. */
		@Override
		public boolean stillValid(Player p) {
			return there.getAsBoolean() && !in.bag.isEmpty();
		}

		boolean of(ItemStack bag) {
			return in.bag == bag;
		}

		private boolean fits(ItemStack s) {
			return s.isEmpty() || ((Bag) in.bag.getItem()).takes(s);
		}

		/** The open bag stays where it is, and what may not go into a bag does not. */
		@Override
		public void clicked(int slot, int button, ClickType type, Player p) {
			boolean ours = slot >= 0 && slot < in.getContainerSize();
			ItemStack there = slot >= 0 && slot < slots.size() ? slots.get(slot).getItem() : ItemStack.EMPTY;
			ItemStack swapped = type == ClickType.SWAP ? p.getInventory().getItem(button) : ItemStack.EMPTY;
			if (there == in.bag || swapped == in.bag) return;
			if ((ours || type == ClickType.QUICK_CRAFT) && !fits(getCarried())) return;
			if (ours && !fits(swapped) || type == ClickType.QUICK_MOVE && !ours && !fits(there)) return;
			super.clicked(slot, button, type, p);
		}
	}
}
