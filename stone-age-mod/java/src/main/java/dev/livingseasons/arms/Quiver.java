package dev.livingseasons.arms;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.function.Predicate;

/** Holds arrows of every kind. Bows and crossbows shoot straight out of it, in the pockets or over a shoulder. */
public class Quiver extends Bag {
	public Quiver(Properties props) {
		super(props, 1);
	}

	@Override
	public boolean takes(ItemStack s) {
		return s.is(ItemTags.ARROWS);
	}

	/** Those that somebody carries with arrows for a bow in them. */
	private static List<ItemStack> with(Player p) {
		return Worn.carried(p).stream().filter(s -> (s.getItem() instanceof Quiver || s.getItem() instanceof AmmoBox) && !AmmoBox.open(p, s)).toList();
	}

	/** A copy of the first arrows that the bow can shoot. They stay in there until they are shot. */
	public static ItemStack find(Player p, Predicate<ItemStack> shoots) {
		for (ItemStack q : with(p)) for (ItemStack s : q.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemsCopy()) if (s.is(ItemTags.ARROWS) && shoots.test(s)) return s;
		return ItemStack.EMPTY;
	}

	public static boolean inPockets(Player p, ItemStack arrows) {
		for (ItemStack s : p.getInventory()) if (s == arrows) return true;
		return false;
	}

	/** So many of these were shot. */
	public static void shot(Player p, ItemStack arrows) {
		int left = arrows.getCount();
		for (ItemStack q : with(p)) {
			Contents in = new Contents(q, ((Bag) q.getItem()).rows);
			for (ItemStack s : List.copyOf(in.getItems())) if (left > 0 && ItemStack.isSameItemSameComponents(s, arrows)) {
				int n = Math.min(left, s.getCount());
				s.shrink(n);
				left -= n;
				in.setChanged();
			}
			if (left == 0) return;
		}
	}
}
