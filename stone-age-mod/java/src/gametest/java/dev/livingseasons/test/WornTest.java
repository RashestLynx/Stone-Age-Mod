package dev.livingseasons.test;

import dev.flintfall.Flintfall;
import dev.livingseasons.arms.*;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Hyena;
import dev.livingseasons.item.Backpack;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;

/** The quiver, and what is worn over the shoulders and on the back. */
public class WornTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static ItemStack full(Item bag, ItemStack... in) {
		ItemStack s = new ItemStack(bag);
		s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(in)));
		return s;
	}

	private static int in(ItemStack bag) {
		return bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().mapToInt(ItemStack::getCount).sum();
	}

	private static ItemStack craft(GameTestHelper h, Item... items) {
		CraftingInput in = CraftingInput.of(2, 3, Arrays.stream(items).map(ItemStack::new).toList());
		return h.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, h.getLevel()).map(r -> r.value().assemble(in, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
	}

	@GameTest
	public void quiverIsMadeAndTakesOnlyArrows(GameTestHelper h) {
		Item f = dev.livingseasons.age.StoneAge.PLANT_FIBER, d = dev.livingseasons.age.StoneAge.HIDE, l = Items.LEATHER, s = Items.STRING;
		check(h, craft(h, f, d, d, d, d, d).is(Arms.QUIVER) && craft(h, s, l, l, l, l, l).is(Arms.QUIVER), "made of hide or leather");
		Quiver q = (Quiver) Arms.QUIVER;
		for (Item i : List.of(Items.ARROW, Items.SPECTRAL_ARROW, Items.TIPPED_ARROW, Flintfall.item("copper_arrow"), Flintfall.item("steel_arrow"))) check(h, q.takes(new ItemStack(i)), i + " goes in");
		for (Item i : List.of(Items.DIRT, Arms.QUIVER, Arms.ROCKET, Flintfall.item("loose_stone"))) check(h, !q.takes(new ItemStack(i)), i + " does not");
		h.succeed();
	}

	/** Draws the bow and lets go. What flew. */
	private static List<AbstractArrow> shoot(ServerPlayer p, Item kind, BlockPos at) {
		ServerLevel level = p.level();
		ItemStack s = ArmsTest.give(p, kind, 1);
		s.use(level, p, InteractionHand.MAIN_HAND);
		if (p.isUsingItem()) {
			s.onUseTick(level, p, s.getUseDuration(p) - 40);
			s.releaseUsing(level, p, s.getUseDuration(p) - 40);
			p.stopUsingItem();
			if (CrossbowItem.isCharged(s)) s.use(level, p, InteractionHand.MAIN_HAND);
		}
		List<AbstractArrow> shot = level.getEntitiesOfClass(AbstractArrow.class, new AABB(at).inflate(12));
		shot.forEach(Entity::discard);
		return shot;
	}

	@GameTest(maxTicks = 400)
	public void everyBowShootsOutOfAQuiver(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			BlockPos at = ArmsTest.place(h.getLevel(), h, 3500);
			bows(h, h.getLevel(), at, GearTest.player(h.getLevel(), at, 0, -20));
		}, 3500);
	}

	private static void bows(GameTestHelper h, ServerLevel level, BlockPos at, ServerPlayer p) {
		Item steel = Flintfall.item("steel_arrow");
		for (Item bow : List.of(Items.BOW, Items.CROSSBOW, Arms.COMPOUND_BOW, Arms.TACTICAL_CROSSBOW, Flintfall.item("longbow"), Flintfall.item("recurve_bow"))) {
			for (int where = -1; where < 3; where++) {
				p.getInventory().clearContent();
				for (int i = 0; i < 3; i++) Worn.put(p, i, ItemStack.EMPTY);
				check(h, shoot(p, bow, at).isEmpty(), bow + " shoots nothing without arrows");
				ItemStack quiver = full(Arms.QUIVER, new ItemStack(steel, 2));
				if (where < 0) p.getInventory().setItem(12, quiver);
				else Worn.put(p, where, quiver);
				var shot = shoot(p, bow, at);
				check(h, shot.size() == 1 && shot.getFirst().getPickupItemStackOrigin().is(steel) && in(quiver) == 1, bow + " shoots one steel arrow out of a quiver at " + where + ", not " + shot + ", " + in(quiver));
				check(h, shoot(p, bow, at).size() == 1 && in(quiver) == 0 && shoot(p, bow, at).isEmpty(), bow + " shoots the last one, and then none");
			}
		}
		// The ones in the pockets go first.
		ItemStack quiver = full(Arms.QUIVER, new ItemStack(steel, 2));
		Worn.put(p, Worn.RIGHT, quiver);
		p.getInventory().setItem(9, new ItemStack(Items.ARROW));
		shoot(p, Items.BOW, at);
		check(h, in(quiver) == 2 && p.getInventory().getItem(9).isEmpty(), "the last arrow in the pockets goes before those in the quiver, and only that one");
		// In Creative nothing is used up.
		p.setGameMode(GameType.CREATIVE);
		p.getAbilities().instabuild = true;
		check(h, p.hasInfiniteMaterials(), "it is Creative");
		var shot = shoot(p, Items.BOW, at);
		check(h, shot.size() == 1 && shot.getFirst().getPickupItemStackOrigin().is(steel) && in(quiver) == 2, "in Creative the quiver stays full, not " + shot.stream().map(AbstractArrow::getPickupItemStackOrigin).toList() + " " + in(quiver) + " " + p.hasInfiniteMaterials());
		p.setGameMode(GameType.SURVIVAL);
		p.getAbilities().instabuild = false;
		// Three at once cost one.
		ItemStack many = ArmsTest.give(p, Items.CROSSBOW, 1);
		many.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MULTISHOT), 1);
		many.use(level, p, InteractionHand.MAIN_HAND);
		many.onUseTick(level, p, many.getUseDuration(p) - 40);
		many.releaseUsing(level, p, many.getUseDuration(p) - 40);
		p.stopUsingItem();
		check(h, CrossbowItem.isCharged(many) && in(quiver) == 1, "multishot takes one arrow, not " + in(quiver));
		ItemStack box = full(Arms.AMMO_BOX, new ItemStack(Items.ARROW, 3));
		Worn.put(p, Worn.RIGHT, box);
		check(h, shoot(p, Items.BOW, at).size() == 1 && in(box) == 2, "a bow shoots out of an ammo box too");
		p.discard();
		h.succeed();
	}

	@GameTest
	public void shouldersAndBackInTheInventory(GameTestHelper h) {
		ServerPlayer p = GearTest.player(h.getLevel(), ArmsTest.place(h.getLevel(), h, 3550), 0, 0);
		var m = p.inventoryMenu;
		var pockets = p.getInventory();
		int right = Worn.SLOTS, left = Worn.SLOTS + 1;
		check(h, m.slots.size() == Worn.SLOTS + 2, "two more slots");
		for (int slot : new int[]{right, left, Backpack.BACK}) {
			m.setCarried(new ItemStack(Items.COBBLESTONE));
			m.clicked(slot, 0, ClickType.PICKUP, p);
			check(h, m.getCarried().is(Items.COBBLESTONE) && m.slots.get(slot).getItem().isEmpty(), "a stone is not worn");
		}
		m.setCarried(new ItemStack(Backpack.BACKPACK));
		m.clicked(right, 0, ClickType.PICKUP, p);
		check(h, m.getCarried().is(Backpack.BACKPACK), "the backpack only goes on the back");
		m.clicked(Backpack.BACK, 0, ClickType.PICKUP, p);
		check(h, Backpack.shown(m), "where it is worn");
		// The quiver beside the backpack.
		pockets.setItem(3, full(Arms.QUIVER, new ItemStack(Items.ARROW, 9)));
		m.clicked(36 + 3, 0, ClickType.QUICK_MOVE, p);
		check(h, pockets.getItem(3).isEmpty() && in(Worn.get(p, Worn.RIGHT)) == 9, "shift-click puts a quiver over the right shoulder");
		pockets.setItem(3, new ItemStack(Arms.QUIVER));
		m.clicked(36 + 3, 0, ClickType.QUICK_MOVE, p);
		check(h, Worn.get(p, Worn.LEFT).is(Arms.QUIVER), "the next one over the left");
		m.clicked(left, 0, ClickType.QUICK_MOVE, p);
		check(h, Worn.get(p, Worn.LEFT).isEmpty() && pockets.contains(s -> s.is(Arms.QUIVER)), "and off again");
		pockets.clearContent();
		// A book bag in the place of the backpack, and the quiver stays beside it.
		m.setCarried(full(Arms.BOOK_BAG, new ItemStack(Beasts.GAME_MEAT, 5)));
		m.clicked(Backpack.BACK, 0, ClickType.PICKUP, p);
		check(h, m.getCarried().is(Backpack.BACKPACK) && Worn.get(p, Worn.BACK).is(Arms.BOOK_BAG) && Backpack.worn(p).isEmpty() && !Backpack.shown(m) && !m.slots.get(Backpack.FIRST).isActive(), "a book bag changes places with the backpack");
		check(h, Hyena.smells(p) == Hyena.SMELLS, "hyenas smell what is in it");
		check(h, in(Worn.get(p, Worn.RIGHT)) == 9, "the quiver is still there");
		m.setCarried(ItemStack.EMPTY);
		// The key and the backpack in the hand lose nothing.
		Backpack.key(p);
		check(h, Worn.get(p, Worn.BACK).isEmpty() && pockets.getItem(0).is(Arms.BOOK_BAG) && in(pockets.getItem(0)) == 5, "the key takes a book bag off");
		Worn.put(p, Worn.BACK, pockets.removeItemNoUpdate(0));
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Backpack.BACKPACK));
		p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
		check(h, in(p.getMainHandItem()) == 5 && Backpack.worn(p).is(Backpack.BACKPACK) && Worn.get(p, Worn.BACK).isEmpty(), "a backpack put on from the hand gives the book bag back");
		// Sneaking with it in the hand.
		p.setShiftKeyDown(true);
		p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
		check(h, p.getMainHandItem().isEmpty() && in(Worn.get(p, Worn.LEFT)) == 5, "sneak and use puts it where there is room, not " + p.getMainHandItem());
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arms.AMMO_BOX));
		check(h, !Worn.on(p, p.getMainHandItem()) && p.getMainHandItem().is(Arms.AMMO_BOX), "with no room it stays in the hand");
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Backpack.key(p);
		check(h, Worn.get(p, Worn.LEFT).isEmpty() && in(pockets.getItem(0)) == 5 && Backpack.worn(p).is(Backpack.BACKPACK), "sneaking, the key takes things off the shoulders");
		p.setShiftKeyDown(false);
		// Opened where it is.
		m.clicked(right, 1, ClickType.PICKUP, p);
		ArmsTest.later(h, 10, () -> {
			check(h, p.containerMenu instanceof Bag.Menu && p.containerMenu.getSlot(0).getItem().getCount() == 9, "a right click opens the worn quiver, not " + p.containerMenu);
			p.containerMenu.setCarried(new ItemStack(Items.ARROW, 4));
			p.containerMenu.clicked(1, 0, ClickType.PICKUP, p);
			check(h, in(Worn.get(p, Worn.RIGHT)) == 13 && p.containerMenu.stillValid(p), "what is put in is in it");
			Worn.put(p, Worn.RIGHT, ItemStack.EMPTY);
			check(h, !p.containerMenu.stillValid(p), "it closes when it is no longer worn");
			p.closeContainer();
			p.discard();
			h.succeed();
		});
	}

	@GameTest
	public void wornIsKeptAndDropped(GameTestHelper h) {
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		p.teleportTo(at.getX(), at.getY(), at.getZ());
		for (int i = 0; i < 3; i++) Worn.put(p, i, full(i == Worn.BACK ? Arms.BOOK_BAG : Arms.QUIVER, new ItemStack(Items.ARROW, 20 + i)));
		// Through the save file and back.
		try (var problems = new net.minecraft.util.ProblemReporter.ScopedCollector(org.slf4j.LoggerFactory.getLogger("worn"))) {
			var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(problems, h.getLevel().registryAccess());
			p.saveWithoutId(out);
			Player again = h.makeMockPlayer(GameType.SURVIVAL);
			again.load(net.minecraft.world.level.storage.TagValueInput.create(problems, h.getLevel().registryAccess(), out.buildResult()));
			for (int i = 0; i < 3; i++) check(h, in(Worn.get(again, i)) == 20 + i, "saved with what is in it: " + i);
		}
		p.die(h.getLevel().damageSources().genericKill());
		var lying = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4));
		for (int i = 0; i < 3; i++) {
			int n = 20 + i;
			check(h, Worn.get(p, i).isEmpty() && lying.stream().filter(e -> in(e.getItem()) == n).count() == 1, "dropped once where its owner died: " + i);
		}
		h.getLevel().getServer().getPlayerList().remove(p);
		h.succeed();
	}
}
