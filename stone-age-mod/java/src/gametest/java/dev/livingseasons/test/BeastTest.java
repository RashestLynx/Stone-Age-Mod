package dev.livingseasons.test;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.beast.*;
import dev.livingseasons.item.Backpack;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The animals that hunt people, what keeps them away, and the backpack. */
public class BeastTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static <T extends Beast> T put(GameTestHelper h, EntityType<T> type, int x, int z) {
		T b = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos at = h.absolutePos(new BlockPos(x, 2, z));
		b.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		// Players of other tests are far away; it must not vanish for that.
		b.setPersistenceRequired();
		h.getLevel().addFreshEntity(b);
		return b;
	}

	private static void floor(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
	}

	private static Player person(GameTestHelper h, int x, int z) {
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(x, 2, z));
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	@GameTest
	public void fireKeepsWolvesAwayButNotTheBrave(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		DireWolf wolf = put(h, Beasts.DIRE_WOLF, 5, 5);
		Sabertooth cat = put(h, Beasts.SABERTOOTH, 6, 2);
		CaveBear bear = put(h, Beasts.CAVE_BEAR, 2, 6);
		check(h, wolf.dares(p, l), "a wolf goes for somebody without fire");
		p.getInventory().setItem(0, new ItemStack(Items.TORCH));
		p.getInventory().setSelectedSlot(0);
		check(h, !wolf.dares(p, l), "but not with a torch in the hand");
		check(h, cat.dares(p, l) && bear.dares(p, l), "sabertooth and bear do not mind the torch");
		p.getInventory().clearContent();
		h.setBlock(3, 2, 3, Blocks.CAMPFIRE);
		check(h, !wolf.dares(p, l), "nor next to a campfire");
		check(h, cat.dares(p, l) && bear.dares(p, l), "the others do not mind the campfire");
		h.setBlock(3, 2, 3, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
		check(h, wolf.dares(p, l), "a cold campfire scares nobody");
		check(h, !wolf.furious(), "calm so far");
		wolf.hurtServer(l, l.damageSources().playerAttack(p), 1);
		check(h, wolf.furious(), "a hurt wolf minds nothing");
		h.succeed();
	}

	@GameTest
	public void bearsLeavePeopleAloneFromAfar(GameTestHelper h) {
		CaveBear bear = put(h, Beasts.CAVE_BEAR, 1, 1);
		bear.setNoGravity(true);
		Player p = person(h, 1, 1);
		p.setPos(bear.getX() + 14, bear.getY(), bear.getZ());
		check(h, !bear.dares(p, h.getLevel()), "14 blocks are far enough");
		p.setPos(bear.getX() + 5, bear.getY(), bear.getZ());
		check(h, bear.dares(p, h.getLevel()), "5 are not");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void aPackBitesHarderAndItsLeaderHowls(GameTestHelper h) {
		floor(h);
		DireWolf leader = put(h, Beasts.DIRE_WOLF, 2, 2), a = put(h, Beasts.DIRE_WOLF, 5, 2), b = put(h, Beasts.DIRE_WOLF, 2, 5);
		leader.lead();
		check(h, leader.getMaxHealth() == 36 && a.getMaxHealth() == 20, "the leader is tougher");
		LivingEntity prey = EntityType.PIG.create(h.getLevel(), EntitySpawnReason.COMMAND);
		prey.snapTo(leader.getX() + 3, leader.getY(), leader.getZ() + 3, 0, 0);
		leader.setTarget(prey);
		leader.howl();
		check(h, a.hasEffect(MobEffects.SPEED) && b.hasEffect(MobEffects.SPEED) && a.getTarget() == prey, "the howl drives the pack at the prey");
		h.runAfterDelay(45, () -> {
			check(h, a.getAttributeValue(Attributes.ATTACK_DAMAGE) >= DireWolf.DAMAGE + 2, "two others next to it make it bite harder, not " + a.getAttributeValue(Attributes.ATTACK_DAMAGE) + " alive " + a.isAlive() + " others " + a.pack().size());
			h.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aSabertoothLeaps(GameTestHelper h) {
		floor(h);
		Sabertooth cat = put(h, Beasts.SABERTOOTH, 1, 1);
		LivingEntity prey = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(5, 2, 5));
		cat.leapAt(prey);
		check(h, cat.getDeltaMovement().y > 0.3 && cat.getDeltaMovement().x > 0 && cat.getAttributeValue(Attributes.ATTACK_DAMAGE) == Sabertooth.LEAP, "it leaps at its prey, and that hurts more");
		h.runAfterDelay(40, () -> {
			check(h, cat.getAttributeValue(Attributes.ATTACK_DAMAGE) == Sabertooth.DAMAGE, "afterwards it bites as usual");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 2000)
	public void stalkersStayOutOfTheLight(GameTestHelper h) {
		floor(h);
		Player p = person(h, 1, 1);
		NightStalker s = put(h, Beasts.NIGHT_STALKER, 6, 6);
		s.setNoAi(true);
		check(h, s.dares(p, h.getLevel()), "it goes for somebody in the dark");
		h.setBlock(1, 2, 2, Blocks.TORCH);
		// On a slow computer light takes a while.
		h.succeedWhen(() -> {
			check(h, NightStalker.lit(h.getLevel(), p.blockPosition()), "a torch gives light");
			check(h, !s.dares(p, h.getLevel()), "but not for somebody in the light");
		});
	}

	@GameTest
	public void whoLivesWhere(GameTestHelper h) {
		SeasonConfig c = new SeasonConfig();
		check(h, seen(h, Biomes.TAIGA, false, false, c).equals(Set.of(Beasts.DIRE_WOLF, Beasts.CAVE_BEAR)), "wolves and bears in the woods by day");
		check(h, seen(h, Biomes.PLAINS, false, false, c).equals(Set.of(Beasts.SABERTOOTH)), "sabertooths on the plains by day");
		check(h, seen(h, Biomes.PLAINS, false, true, c).equals(Set.of(Beasts.SABERTOOTH, Beasts.DIRE_WOLF, Beasts.NIGHT_STALKER)), "all kinds on the plains at night");
		check(h, seen(h, Biomes.MUSHROOM_FIELDS, false, true, c).isEmpty(), "nothing on mushroom islands");
		c.predators = false;
		check(h, seen(h, Biomes.TAIGA, true, false, c).isEmpty(), "none with the setting off");
		h.succeed();
	}

	private static Set<EntityType<?>> seen(GameTestHelper h, ResourceKey<net.minecraft.world.level.biome.Biome> biome, boolean hungry, boolean night, SeasonConfig c) {
		var b = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
		RandomSource r = RandomSource.create(5);
		Set<EntityType<?>> all = new HashSet<>();
		for (int i = 0; i < 200; i++) {
			var t = Beasts.pick(b, hungry, night, c, r);
			if (t != null) all.add(t);
		}
		return all;
	}

	@GameTest
	public void theyComeInPacksAndNotNextToFires(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		check(h, Beasts.fits(h.getLevel(), at, 1), "there is room on grass");
		List<Beast> pack = Beasts.bring(h.getLevel(), Beasts.DIRE_WOLF, at, 3);
		check(h, pack.size() == 3 && ((DireWolf) pack.getFirst()).leads() && !((DireWolf) pack.get(1)).leads() && pack.get(1).wild(), "three wild wolves, one leads");
		pack.forEach(Beast::discard);
		h.setBlock(5, 2, 5, Blocks.CAMPFIRE);
		check(h, !Beasts.fits(h.getLevel(), at, 1), "not next to a campfire");
		h.succeed();
	}

	@GameTest
	public void hyenasSmellFood(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		Hyena y = put(h, Beasts.HYENA, 1, 1);
		y.setNoAi(true);
		p.setPos(y.getX() + 10, y.getY(), y.getZ());
		check(h, y.dares(p, l), "10 blocks are near enough");
		p.setPos(y.getX() + 30, y.getY(), y.getZ());
		p.getInventory().setItem(19, new ItemStack(Items.STONE));
		check(h, !y.dares(p, l), "30 are too far");
		p.getInventory().setItem(20, new ItemStack(Items.COOKED_BEEF));
		check(h, y.dares(p, l), "but it smells cooked food from there");
		p.setPos(y.getX() + 36, y.getY(), y.getZ());
		check(h, !y.dares(p, l), "not from 36 blocks away");
		p.getInventory().setItem(21, new ItemStack(Beasts.GAME_MEAT));
		check(h, y.dares(p, l), "raw meat it does smell from there");
		p.getInventory().clearContent();
		check(h, !y.dares(p, l), "and nothing in empty pockets");
		p.getInventory().setItem(21, new ItemStack(Items.SALMON));
		check(h, y.dares(p, l), "raw fish smells as strong");
		p.getInventory().clearContent();
		ItemStack pack = new ItemStack(Backpack.BACKPACK);
		Backpack.wear(p, pack);
		check(h, !y.dares(p, l), "an empty backpack does not smell");
		pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE), new ItemStack(Items.BEEF))));
		check(h, y.dares(p, l), "raw meat in the backpack on the back does");
		Backpack.wear(p, ItemStack.EMPTY);
		check(h, !y.dares(p, l), "not once it is off");
		p.getInventory().setItem(22, pack);
		check(h, y.dares(p, l), "it does in a backpack that is carried");
		pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.BREAD))));
		check(h, Hyena.smells(p) == Hyena.SMELLS_FOOD, "bread in there smells less");
		pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.BEEF))));
		p.getInventory().setItem(0, new ItemStack(Items.TORCH));
		p.getInventory().setSelectedSlot(0);
		check(h, !y.dares(p, l), "a torch keeps it away all the same");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void aHerdOfMammothsChargesTogether(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Mammoth a = put(h, Beasts.MAMMOTH, 2, 2), b = put(h, Beasts.MAMMOTH, 6, 6), calf = put(h, Beasts.MAMMOTH, 6, 2);
		calf.young();
		check(h, calf.getMaxHealth() == 30, "a calf is weaker");
		LivingEntity golem = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(4, 2, 4));
		h.runAfterDelay(30, () -> {
			check(h, calf.getBbHeight() < a.getBbHeight() * 0.6, "a calf is small");
			check(h, a.getTarget() == null && b.getTarget() == null && !a.dares(golem, l), "they mind nobody at first");
			// Even one that dies at once has the others after its killer.
			calf.hurtServer(l, l.damageSources().mobAttack(golem), 1000);
			check(h, !calf.isAlive() && a.getTarget() == golem && b.getTarget() == golem, "who hurts one has the whole herd after them");
			float before = golem.getHealth();
			h.runAfterDelay(50, () -> {
				check(h, golem.getHealth() < before, "and they do hit");
				h.succeed();
			});
		});
	}

	@GameTest
	public void hyenasAndMammothsLiveApart(GameTestHelper h) {
		SeasonConfig c = new SeasonConfig();
		check(h, seen(h, Biomes.DESERT, false, true, c).equals(Set.of(Beasts.HYENA, Beasts.NIGHT_STALKER)), "hyenas in the desert at night");
		check(h, !seen(h, Biomes.SAVANNA, false, false, c).contains(Beasts.HYENA) && seen(h, Biomes.SAVANNA, false, true, c).contains(Beasts.HYENA), "and on the savanna, but not by day");
		check(h, seen(h, Biomes.SNOWY_PLAINS, true, false, c).contains(Beasts.MAMMOTH), "mammoths in the snow");
		check(h, !seen(h, Biomes.PLAINS, true, false, c).contains(Beasts.MAMMOTH), "and not on the plains, even in winter");
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.SNOW_BLOCK);
		List<Beast> herd = Beasts.bring(h.getLevel(), Beasts.MAMMOTH, h.absolutePos(new BlockPos(3, 2, 3)), 3);
		check(h, herd.size() == 3 && herd.get(0).getScale() == 1 && herd.get(2).getScale() == 0.5F, "a herd with a calf");
		herd.forEach(Beast::discard);
		h.succeed();
	}

	@GameTest
	public void settings(GameTestHelper h) throws IOException {
		Path file = Files.createTempFile("living_seasons", ".json");
		Files.writeString(file, "{\"daysPerYear\": 40}");
		SeasonConfig old = SeasonConfig.read(file);
		check(h, old != null && !old.predators && !old.darkNights, "a world from before stays without them");
		Files.writeString(file, "{\"daysPerYear\": 40, \"predators\": true, \"darkNights\": true}");
		SeasonConfig now = SeasonConfig.read(file);
		check(h, now != null && now.predators && now.darkNights, "chosen ones stay chosen");
		Files.delete(file);
		h.succeed();
	}

	@GameTest
	public void theyLeaveSomethingBehind(GameTestHelper h) {
		floor(h);
		for (int i = 0; i < 6; i++) {
			CaveBear bear = put(h, Beasts.CAVE_BEAR, 3, 3);
			bear.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(person(h, 1, 1)), 1000);
		}
		Set<Item> left = new HashSet<>();
		for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(3, 2, 3))).inflate(6))) left.add(e.getItem().getItem());
		check(h, left.contains(Beasts.GAME_MEAT) && left.contains(dev.livingseasons.age.StoneAge.HIDE), "bears leave meat and hides, not " + left);
		// High up, or the herds of the other tests would come to its help.
		Mammoth m = put(h, Beasts.MAMMOTH, 3, 3);
		m.snapTo(m.getX(), m.getY() + 60, m.getZ(), 0, 0);
		m.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(person(h, 1, 1)), 1000);
		check(h, h.getLevel().getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(6)).stream().anyMatch(e -> e.getItem().is(Beasts.TUSK)), "a mammoth leaves a tusk");
		h.succeed();
	}

	private static ItemStack craft(GameTestHelper h, int w, int tall, Item... items) {
		CraftingInput in = CraftingInput.of(w, tall, java.util.Arrays.stream(items).map(i -> i == null ? ItemStack.EMPTY : new ItemStack(i)).toList());
		return h.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, h.getLevel()).map(r -> r.value().assemble(in, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
	}

	@GameTest
	public void recipes(GameTestHelper h) {
		Item f = dev.livingseasons.age.StoneAge.PLANT_FIBER, d = dev.livingseasons.age.StoneAge.HIDE, l = Items.LEATHER, s = Items.STRING;
		check(h, craft(h, 3, 3, f, d, f, d, null, d, d, d, d).is(Backpack.BACKPACK), "a backpack of hides and plant fiber");
		check(h, craft(h, 3, 3, s, l, s, l, null, l, l, l, l).is(Backpack.BACKPACK), "a backpack of leather and string");
		check(h, craft(h, 1, 3, Beasts.FANG, f, Items.STICK).is(Beasts.FANG_DAGGER), "a dagger of a fang");
		check(h, craft(h, 1, 3, Beasts.TUSK, s, Items.STICK).is(Beasts.TUSK_CLUB), "a club of a tusk");
		ItemStack bolas = craft(h, 3, 3, Items.COBBLESTONE, null, Items.COBBLESTONE, f, f, f, null, Items.COBBLESTONE, null);
		check(h, bolas.is(Bola.ITEM) && bolas.getCount() == 2, "two bolas of stones and plant fiber, not " + bolas);
		check(h, craft(h, 3, 2, d, d, d, f, null, f).is(Items.SADDLE), "a saddle of hides");
		h.succeed();
	}

	private static int count(ItemStack pack, Item item) {
		return pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().filter(i -> i.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	@GameTest
	public void theBackpackKeepsWhatIsInIt(GameTestHelper h) {
		Player p = person(h, 1, 1);
		var m = p.inventoryMenu;
		var pockets = p.getInventory();
		check(h, m.slots.size() == Backpack.END + 2 && !m.slots.get(Backpack.FIRST).isActive(), "there is a slot for the back and two for the shoulders, and no others without a backpack");
		pockets.setItem(3, new ItemStack(Items.COBBLESTONE));
		m.clicked(36 + 3, 0, ClickType.PICKUP, p);
		m.clicked(Backpack.BACK, 0, ClickType.PICKUP, p);
		check(h, m.getCarried().is(Items.COBBLESTONE) && Backpack.worn(p).isEmpty(), "nothing else goes on the back");
		m.setCarried(ItemStack.EMPTY);
		// On, by hand.
		pockets.setItem(3, new ItemStack(Backpack.BACKPACK));
		m.clicked(36 + 3, 0, ClickType.PICKUP, p);
		m.clicked(Backpack.BACK, 0, ClickType.PICKUP, p);
		check(h, Backpack.worn(p).is(Backpack.BACKPACK) && m.getCarried().isEmpty() && m.slots.get(Backpack.FIRST).isActive() && m.slots.get(Backpack.END - 1).isActive(), "worn, it gives 27 more slots");
		pockets.setItem(4, new ItemStack(Items.FLINT, 40));
		m.clicked(36 + 4, 0, ClickType.PICKUP, p);
		m.clicked(Backpack.FIRST + 5, 0, ClickType.PICKUP, p);
		check(h, count(Backpack.worn(p), Items.FLINT) == 40 && pockets.getItem(4).isEmpty(), "what is put in is in it at once");
		pockets.setItem(5, new ItemStack(Backpack.BACKPACK));
		m.clicked(36 + 5, 0, ClickType.PICKUP, p);
		m.clicked(Backpack.FIRST, 0, ClickType.PICKUP, p);
		check(h, m.getCarried().is(Backpack.BACKPACK) && count(Backpack.worn(p), Backpack.BACKPACK) == 0, "no backpack in a backpack");
		m.setCarried(ItemStack.EMPTY);
		// Off: its slots go, its things stay in it. On again: they are back.
		m.clicked(Backpack.BACK, 0, ClickType.PICKUP, p);
		check(h, count(m.getCarried(), Items.FLINT) == 40 && !m.slots.get(Backpack.FIRST).isActive() && m.slots.get(Backpack.FIRST + 5).getItem().isEmpty(), "taken off, it keeps what is in it");
		m.clicked(36 + 3, 0, ClickType.PICKUP, p);
		check(h, count(pockets.getItem(3), Items.FLINT) == 40, "also in the pockets");
		m.clicked(36 + 3, 0, ClickType.QUICK_MOVE, p);
		check(h, pockets.getItem(3).isEmpty() && m.slots.get(Backpack.FIRST + 5).getItem().getCount() == 40, "put on again, it is all there");
		Backpack.key(p);
		check(h, Backpack.worn(p).isEmpty() && pockets.getItem(0).is(Backpack.BACKPACK), "the key takes it off");
		Backpack.key(p);
		check(h, count(Backpack.worn(p), Items.FLINT) == 40 && pockets.getItem(0).isEmpty(), "and on");
		// Through the save file and back.
		var ops = h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		ItemStack read = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, Backpack.worn(p)).getOrThrow()).getOrThrow();
		check(h, count(read, Items.FLINT) == 40, "it is saved with what is in it");
		// Pick up more than fits.
		for (int i = 0; i < 36; i++) pockets.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
		ItemStack found = new ItemStack(Items.FLINT, 30);
		check(h, pockets.add(found) && found.isEmpty() && count(Backpack.worn(p), Items.FLINT) == 70, "with full pockets things go into the backpack");
		check(h, m.slots.get(Backpack.FIRST + 5).getItem().getCount() == 64, "and are seen there");
		m.clicked(36, 0, ClickType.QUICK_MOVE, p);
		check(h, pockets.getItem(0).isEmpty() && count(Backpack.worn(p), Items.COBBLESTONE) == 64, "shift-click moves things there when the pockets are full");
		m.clicked(Backpack.FIRST + 5, 0, ClickType.QUICK_MOVE, p);
		check(h, pockets.getItem(0).is(Items.FLINT) && count(Backpack.worn(p), Items.FLINT) == 6, "and back again");
		SimpleContainer full = new Backpack.Contents(Backpack.worn(p));
		for (int i = 0; i < 27; i++) full.setItem(i, new ItemStack(Items.DIRT, 64));
		found = new ItemStack(Items.DIAMOND, 5);
		check(h, !pockets.add(found) && found.getCount() == 5, "a full one takes nothing, and nothing is lost");
		// Burnt.
		ItemStack pack = Backpack.worn(p);
		BlockPos at = h.absolutePos(new BlockPos(2, 2, 2));
		ItemEntity lying = new ItemEntity(h.getLevel(), at.getX(), at.getY(), at.getZ(), pack);
		h.getLevel().addFreshEntity(lying);
		lying.hurtServer(h.getLevel(), h.getLevel().damageSources().lava(), 100);
		int dirt = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)).stream().filter(e -> e.getItem().is(Items.DIRT)).mapToInt(e -> e.getItem().getCount()).sum();
		check(h, dirt == 27 * 64, "a burnt one spills everything, not " + dirt);
		h.succeed();
	}

	@GameTest
	public void theBackpackIsDroppedAtDeath(GameTestHelper h) {
		var p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
		p.teleportTo(at.getX(), at.getY(), at.getZ());
		ItemStack pack = new ItemStack(Backpack.BACKPACK);
		new Backpack.Contents(pack).addItem(new ItemStack(Items.FLINT, 9));
		Backpack.wear(p, pack);
		p.die(h.getLevel().damageSources().genericKill());
		boolean there = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).stream().anyMatch(e -> count(e.getItem(), Items.FLINT) == 9);
		check(h, Backpack.worn(p).isEmpty() && there, "it lies where its owner died, with everything in it");
		h.getLevel().getServer().getPlayerList().remove(p);
		h.succeed();
	}
}
