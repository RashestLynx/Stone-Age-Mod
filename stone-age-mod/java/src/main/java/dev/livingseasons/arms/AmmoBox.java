package dev.livingseasons.arms;

import dev.flintfall.Flintfall;
import dev.livingseasons.gun.Guns;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.stream.Stream;

/** Only what can be shot fits in. Everything that shoots looks into the pockets first, and then in here. */
public class AmmoBox extends Bag {
	public AmmoBox(Properties props) {
		super(props, 3);
	}

	@Override
	public boolean takes(ItemStack s) {
		return Stream.of("pistol_round", "rifle_round", "heavy_round", "shotgun_shell", "musket_ball").anyMatch(a -> s.is(Guns.ITEMS.get(a)))
			|| s.is(Arms.ROCKET) || s.is(Arms.HAND_GRENADE) || s.is(Arms.TRANQUILIZER_DART) || s.is(ItemTags.ARROWS) || s.is(Flintfall.item("loose_stone")) || s.is(Power.battery());
	}

	/** A box that is open just now is left alone: what is on the screen would overwrite it. */
	private static boolean open(Player p, ItemStack box) {
		return p.containerMenu instanceof Menu m && m.of(box);
	}

	public static boolean has(Player p, Item what) {
		if (p.hasInfiniteMaterials()) return true;
		for (ItemStack s : p.getInventory()) if (s.is(what) || s.getItem() instanceof AmmoBox && !open(p, s) && s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().anyMatch(a -> a.is(what))) return true;
		return false;
	}

	/** Takes up to that many and says how many it got. In Creative nothing is used up. */
	public static int take(Player p, Item what, int most) {
		if (p.hasInfiniteMaterials()) return most;
		int got = 0;
		for (ItemStack s : p.getInventory()) if (got < most && s.is(what)) {
			int n = Math.min(most - got, s.getCount());
			s.shrink(n);
			got += n;
		}
		for (ItemStack s : p.getInventory()) if (got < most && s.getItem() instanceof AmmoBox && !open(p, s)) got += from(s, what, most - got);
		return got;
	}

	/** The same, out of one box. */
	static int from(ItemStack box, Item what, int most) {
		Contents in = new Contents(box, 3);
		int got = 0;
		for (ItemStack s : List.copyOf(in.getItems())) if (got < most && s.is(what)) {
			int n = Math.min(most - got, s.getCount());
			s.shrink(n);
			got += n;
		}
		if (got > 0) in.setChanged();
		return got;
	}
}
