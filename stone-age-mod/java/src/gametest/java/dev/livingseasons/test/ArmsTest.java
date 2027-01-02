package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.arms.*;
import dev.livingseasons.lab.Chemistry;
import dev.livingseasons.lab.NukeBlock;
import dev.livingseasons.lab.Nukes;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Weapons hit as hard as they say, bombs go off when and how they should, and bags keep what is in them. */
public class ArmsTest {
	/** Tests run side by side, so each has its own. */
	static final class Claims {
		final List<String> wrong = new ArrayList<>();

		void check(boolean ok, String claim, Object seen) {
			System.out.println((ok ? "[claim ok]   " : "[claim FAIL] ") + claim + "  (" + seen + ")");
			if (!ok) wrong.add(claim);
		}

		void done(GameTestHelper h) {
			if (wrong.isEmpty()) h.succeed();
			else h.fail(Component.literal(wrong.toString()));
		}
	}

	static ItemStack give(ServerPlayer p, Item i, int n) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i, n));
		p.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(i));
		return p.getMainHandItem();
	}

	/** A stone floor far from the other tests, high up where nothing is in the way. */
	static BlockPos place(ServerLevel level, GameTestHelper h, int away) {
		BlockPos at = h.absolutePos(BlockPos.ZERO).offset(-400, 0, away).atY(150);
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-9, -3, -9), at.offset(9, -1, 9))) level.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-9, 0, -9), at.offset(9, 9, 9))) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
		return at;
	}

	private record Step(long when, Runnable run) {
	}

	private static final Map<GameTestHelper, List<Step>> STEPS = new java.util.IdentityHashMap<>();

	/** A list of our own, looked at every tick: the game's falls over when one step plans another one. */
	static void later(GameTestHelper h, int ticks, Runnable run) {
		steps(h).add(new Step(h.getTick() + ticks, run));
	}

	private static List<Step> steps(GameTestHelper h) {
		return STEPS.computeIfAbsent(h, k -> {
			List<Step> all = new ArrayList<>();
			h.onEachTick(() -> {
				List<Step> due = all.stream().filter(s -> s.when <= h.getTick()).toList();
				all.removeAll(due);
				due.forEach(s -> s.run.run());
			});
			return all;
		});
	}

	/** Wakes the land there first and waits until it is: whatever lives in land that is still loading cannot be found. */
	static void awake(GameTestHelper h, Runnable then, int... places) {
		for (int away : places) {
			BlockPos at = h.absolutePos(BlockPos.ZERO).offset(-400, 0, away);
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) h.getLevel().setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
		}
		look(h, then, places);
	}

	private static void look(GameTestHelper h, Runnable then, int... places) {
		later(h, 20, () -> {
			for (int away : places) {
				BlockPos at = h.absolutePos(BlockPos.ZERO).offset(-400, 0, away);
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (!h.getLevel().isPositionEntityTicking(at.offset(x * 16, 0, z * 16)) || !h.getLevel().areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.offset(x * 16, 0, z * 16)))) {
					look(h, then, places);
					return;
				}
			}
			then.run();
		});
	}

	static <T extends LivingEntity> T mob(ServerLevel level, EntityType<T> type, Vec3 at) {
		T e = type.create(level, EntitySpawnReason.COMMAND);
		e.snapTo(at.x, at.y, at.z, 0, 0);
		if (e instanceof Mob m) m.setNoAi(true);
		level.addFreshEntity(e);
		return e;
	}

	static ServerPlayer player(ServerLevel level, BlockPos at, float yaw, float pitch) {
		ServerPlayer p = ChemistryTest.somebody(level);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, pitch);
		p.setYHeadRot(yaw);
		return p;
	}

	/** A bomb is ticked by hand, so that it does not matter whether its chunk is awake. */
	static int fly(ServerLevel level, Entity e, int most) {
		int n = 0;
		while (!e.isRemoved() && n < most) {
			e.tickCount++;
			e.tick();
			n++;
		}
		return n;
	}

	private static ThrownBomb thrown(ServerLevel level, ServerPlayer p, Item what, float power, boolean shot) {
		ThrownBomb b = new ThrownBomb(level, p, new ItemStack(what), shot);
		b.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, power, 0);
		return b;
	}

	static int holes(ServerLevel level, BlockPos at) {
		int n = 0;
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-9, -3, -9), at.offset(9, -1, 9))) if (level.getBlockState(q).isAir()) n++;
		return n;
	}

	@GameTest
	public void allCanBeMade(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		Map<String, Integer> many = Map.ofEntries(Map.entry("throwing_knife", 4), Map.entry("launcher_rocket", 4), Map.entry("hand_grenade", 2), Map.entry("smoke_grenade", 2), Map.entry("flashbang", 2), Map.entry("land_mine", 2), Map.entry("dynamite", 2),
			Map.entry("tranquilizer_dart", 4), Map.entry("claymore", 2), Map.entry("c4_door_charge", 2));
		Set<String> made = new HashSet<>();
		for (var h : level.recipeAccess().getRecipes()) {
			if (!h.id().identifier().getNamespace().equals(LivingSeasons.ID) || !Arms.ITEMS.containsKey(h.id().identifier().getPath())) continue;
			String name = h.id().identifier().getPath();
			CraftingInput input;
			ItemStack out;
			if (h.value() instanceof net.minecraft.world.item.crafting.ShapedRecipe r) {
				List<ItemStack> in = new ArrayList<>();
				r.getIngredients().forEach(i -> in.add(i.map(x -> new ItemStack(x.items().findFirst().orElseThrow())).orElse(ItemStack.EMPTY)));
				input = CraftingInput.of(r.getWidth(), r.getHeight(), in);
				out = r.assemble(input, level.registryAccess());
			} else {
				var r = (CraftingRecipe) h.value();
				List<ItemStack> in = new ArrayList<>(r.placementInfo().ingredients().stream().map(x -> new ItemStack(x.items().findFirst().orElseThrow())).toList());
				while (in.size() < 9) in.add(ItemStack.EMPTY);
				input = CraftingInput.of(3, 3, in);
				out = r.assemble(input, level.registryAccess());
			}
			long hits = level.recipeAccess().getRecipes().stream().filter(o -> o.value().getType() == h.value().getType() && ((CraftingRecipe) o.value()).matches(input, level)).count();
			if (hits != 1 || out.getCount() != many.getOrDefault(name, 1) || out.getItem() != Arms.ITEMS.get(name)) c.check(false, name + " is made", hits + " " + out);
			made.add(name);
		}
		c.check(made.equals(Arms.ITEMS.keySet()) && made.size() == 49, "all 49 can be made, each in one way only", made.size());
		c.done(helper);
	}

	@GameTest(maxTicks = 20000)
	public void hitting(GameTestHelper helper) {
		awake(helper, () -> hittingNow(helper), 0);
	}

	private void hittingNow(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		BlockPos at = place(level, helper, 0);
		ServerPlayer p = player(level, at, 0, 0);
		Map<Item, double[]> say = new LinkedHashMap<>();
		say.put(Arms.COMBAT_KNIFE, new double[]{5, 3, 3});
		say.put(Arms.MACHETE, new double[]{6, 2, 3});
		say.put(Arms.KATANA, new double[]{9, 1.7, 4.5});
		say.put(Arms.BATTLE_AXE, new double[]{12, 0.8, 3});
		say.put(Arms.WAR_HAMMER, new double[]{11, 0.8, 3});
		say.put(Arms.SPIKED_BAT, new double[]{7, 1.4, 3});
		say.put(Arms.CHAINSAW, new double[]{8, 1.6, 3});
		say.forEach((i, v) -> {
			ItemStack s = new ItemStack(i);
			double damage = s.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND), speed = s.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ATTACK_SPEED, 4, EquipmentSlot.MAINHAND), reach = s.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ENTITY_INTERACTION_RANGE, 3, EquipmentSlot.MAINHAND);
			c.check(Math.abs(damage - v[0]) < 0.01 && Math.abs(speed - v[1]) < 0.01 && Math.abs(reach - v[2]) < 0.01, BuiltInRegistries.ITEM.getKey(i).getPath() + " hits as it says", damage + " " + speed + " " + reach);
		});
		ItemStack machete = new ItemStack(Arms.MACHETE);
		c.check(machete.getDestroySpeed(Blocks.OAK_LEAVES.defaultBlockState()) >= 30 && machete.getDestroySpeed(Blocks.VINE.defaultBlockState()) >= 30 && machete.getDestroySpeed(Blocks.COBWEB.defaultBlockState()) > 100 && machete.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 1, "a machete cuts leaves, vines and webs at once, not stone", "");
		c.check(new ItemStack(Arms.BATTLE_AXE).get(DataComponents.WEAPON).disableBlockingForSeconds() == 5 && new ItemStack(Arms.KATANA).get(DataComponents.WEAPON).disableBlockingForSeconds() == 0, "only the axe breaks shields", "");
		// The hammer
		LivingEntity hit = mob(level, EntityType.COW, at.getBottomCenter().add(0, 0, 2)), beside = mob(level, EntityType.COW, at.getBottomCenter().add(2, 0, 2.5)), far = mob(level, EntityType.COW, at.getBottomCenter().add(0, 0, -7));
		ItemStack hammer = give(p, Arms.WAR_HAMMER, 1);
		hammer.getItem().hurtEnemy(hammer, hit, p);
		c.check(hit.getDeltaMovement().z > 0.4 && beside.getDeltaMovement().horizontalDistance() > 0.4 && far.getDeltaMovement().horizontalDistance() < 0.01, "the hammer throws back what stands around", hit.getDeltaMovement() + " " + beside.getDeltaMovement());
		beside.setDeltaMovement(Vec3.ZERO);
		hammer.getItem().hurtEnemy(hammer, hit, p);
		c.check(beside.getDeltaMovement().horizontalDistance() < 0.01, "but not on every quick tap", beside.getDeltaMovement());
		for (LivingEntity e : List.of(hit, beside, far)) e.discard();
		// The chainsaw
		for (int y = 0; y < 6; y++) level.setBlockAndUpdate(at.offset(3, y, 0), Blocks.OAK_LOG.defaultBlockState());
		level.setBlockAndUpdate(at.offset(4, 5, 1), Blocks.OAK_LOG.defaultBlockState());
		level.setBlockAndUpdate(at.offset(3, 6, 0), Blocks.OAK_LEAVES.defaultBlockState());
		for (int y = 0; y < 5; y++) level.setBlockAndUpdate(at.offset(-4, y, 0), Blocks.OAK_LOG.defaultBlockState());
		ItemStack saw = give(p, Arms.CHAINSAW, 1);
		BlockState log = Blocks.OAK_LOG.defaultBlockState();
		p.setShiftKeyDown(true);
		saw.getItem().mineBlock(saw, level, log, at.offset(3, 0, 0), p);
		c.check(level.getBlockState(at.offset(3, 1, 0)).is(Blocks.OAK_LOG), "sneaking it cuts only one log", "");
		p.setShiftKeyDown(false);
		level.setBlockAndUpdate(at.offset(3, 0, 0), Blocks.AIR.defaultBlockState());
		saw.getItem().mineBlock(saw, level, log, at.offset(3, 0, 0), p);
		c.check(level.getBlockState(at.offset(3, 1, 0)).is(Blocks.OAK_LOG), "cut at the foot, it leaves the tree to fall over by itself", "");
		// Where trees do not fall, it takes them apart itself.
		dev.livingseasons.SeasonConfig.INSTANCE.treesFall = false;
		level.setBlockAndUpdate(at.offset(3, 0, 0), log);
		level.setBlockAndUpdate(at.offset(3, 1, 0), Blocks.AIR.defaultBlockState());
		saw.getItem().mineBlock(saw, level, log, at.offset(3, 1, 0), p);
		c.check(level.getBlockState(at.offset(3, 2, 0)).isAir() && level.getBlockState(at.offset(3, 5, 0)).isAir() && level.getBlockState(at.offset(4, 5, 1)).isAir() && saw.getDamageValue() >= 5, "cut higher up, it takes all of the tree above", saw.getDamageValue());
		saw.getItem().mineBlock(saw, level, log, at.offset(-4, 0, 0), p);
		c.check(level.getBlockState(at.offset(-4, 1, 0)).is(Blocks.OAK_LOG), "but not a pillar somebody built", "");
		for (int y = 0; y < 5; y++) for (int k = 0; k < 4; k++) if (y + k > 0) level.setBlockAndUpdate(at.offset(3 + k % 2, y, 5 + k / 2), log);
		for (int x = 2; x < 6; x++) for (int z = 4; z < 8; z++) level.setBlockAndUpdate(at.offset(x, 5, z), Blocks.OAK_LEAVES.defaultBlockState());
		saw = give(p, Arms.CHAINSAW, 1);
		dev.livingseasons.SeasonConfig.INSTANCE.treesFall = true;
		level.setBlockAndUpdate(at.offset(3, 0, 5), log);
		p.gameMode.destroyBlock(at.offset(3, 0, 5));
		c.check(level.getBlockState(at.offset(4, 0, 6)).isAir() && level.getBlockState(at.offset(4, 4, 6)).isAir() && level.getBlockState(at.offset(3, 5, 5)).isAir(), "a trunk of four falls at once, and its leaves with it", saw.getDamageValue());
		p.discard();
		c.done(helper);
	}

	@GameTest(maxTicks = 20000)
	public void shooting(GameTestHelper helper) {
		awake(helper, () -> shootingNow(helper), 200);
	}

	private void shootingNow(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		BlockPos at = place(level, helper, 200);
		ServerPlayer p = player(level, at.offset(0, 0, -8), 0, 0);
		// Throwing knife
		LivingEntity pig = mob(level, EntityType.IRON_GOLEM, at.getBottomCenter());
		ItemStack knives = give(p, Arms.THROWING_KNIFE, 3);
		knives.use(level, p, InteractionHand.MAIN_HAND);
		var flying = level.getEntitiesOfClass(ThrownKnife.class, new AABB(at).inflate(12));
		c.check(flying.size() == 1 && knives.getCount() == 2, "a knife leaves the hand", flying.size() + " " + knives);
		if (!flying.isEmpty()) {
			ThrownKnife k = flying.getFirst();
			float was = pig.getHealth();
			for (int i = 0; i < 60 && !k.stuck(); i++) k.tick();
			c.check(was - pig.getHealth() == ThrownKnife.DAMAGE && k.stuck() && !k.isRemoved(), "it hits for 5 and lies on the ground", was - pig.getHealth());
			for (int i = 0; i < 10; i++) k.tick();
			k.playerTouch(p);
			c.check(k.isRemoved() && p.getInventory().countItem(Arms.THROWING_KNIFE) == 3, "and can be picked up again", p.getInventory().countItem(Arms.THROWING_KNIFE));
		}
		pig.discard();
		// Bow against bow
		double[] speed = new double[2];
		for (int i = 0; i < 2; i++) {
			ItemStack bow = give(p, i == 0 ? Items.BOW : Arms.COMPOUND_BOW, 1);
			p.getInventory().add(new ItemStack(Items.ARROW));
			p.startUsingItem(InteractionHand.MAIN_HAND);
			bow.getItem().releaseUsing(bow, level, p, bow.getUseDuration(p) - 30);
			p.stopUsingItem();
			for (var a : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.Arrow.class, new AABB(at).inflate(12))) {
				speed[i] = a.getDeltaMovement().length();
				a.discard();
			}
		}
		c.check(speed[0] > 2.5 && speed[1] > speed[0] * 1.4, "the compound bow shoots half as fast again", Arrays.toString(speed));
		// Launchers
		p.getInventory().clearContent();
		ItemStack tube = give(p, Arms.ROCKET_LAUNCHER, 1);
		tube.use(level, p, InteractionHand.MAIN_HAND);
		c.check(level.getEntitiesOfClass(ThrownBomb.class, new AABB(at).inflate(12)).isEmpty(), "no rocket, no shot", "");
		tube.getItem().inventoryTick(tube, level, p, EquipmentSlot.MAINHAND);
		c.check(tube.has(Arms.EMPTY), "and it looks empty", "");
		p.getInventory().add(new ItemStack(Arms.ROCKET, 2));
		tube.getItem().inventoryTick(tube, level, p, EquipmentSlot.MAINHAND);
		c.check(!tube.has(Arms.EMPTY), "with rockets it looks loaded", "");
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-3, 0, 4), at.offset(3, 5, 4))) level.setBlockAndUpdate(q, Blocks.OAK_PLANKS.defaultBlockState());
		tube.use(level, p, InteractionHand.MAIN_HAND);
		var rockets = level.getEntitiesOfClass(ThrownBomb.class, new AABB(at).inflate(12));
		c.check(rockets.size() == 1 && p.getInventory().countItem(Arms.ROCKET) == 1 && tube.getDamageValue() == 1, "with one it shoots", rockets.size());
		if (!rockets.isEmpty()) {
			int t = fly(level, rockets.getFirst(), 100);
			c.check(t < 12 && level.getBlockState(at.offset(0, 1, 4)).isAir() && p.getHealth() == p.getMaxHealth(), "the rocket flies straight and blows a hole into the wall", t);
		}
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-9, 0, -9), at.offset(9, 9, 9))) if (!level.getBlockState(q).isAir()) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
		p.getInventory().clearContent();
		ItemStack lobs = give(p, Arms.GRENADE_LAUNCHER, 1);
		p.getInventory().add(new ItemStack(Arms.HAND_GRENADE, 1));
		p.setXRot(-10);
		lobs.use(level, p, InteractionHand.MAIN_HAND);
		var shot = level.getEntitiesOfClass(ThrownBomb.class, new AABB(at).inflate(12));
		c.check(shot.size() == 1 && p.getInventory().countItem(Arms.HAND_GRENADE) == 0, "the grenade launcher uses up grenades", shot.size());
		shot.forEach(Entity::discard);
		// Flamethrower
		LivingEntity ahead = mob(level, EntityType.COW, at.getBottomCenter().add(0, 0, -3)), behind = mob(level, EntityType.COW, at.getBottomCenter().add(5, 0, -8));
		p.setXRot(8);
		ItemStack fire = give(p, Arms.FLAMETHROWER, 1);
		fire.use(level, p, InteractionHand.MAIN_HAND);
		c.check(!p.isUsingItem(), "without blaze powder it does nothing", "");
		p.getInventory().add(new ItemStack(Items.BLAZE_POWDER, 3));
		fire.use(level, p, InteractionHand.MAIN_HAND);
		c.check(p.isUsingItem(), "with some it sprays", "");
		for (int i = 0; i < 60; i++) fire.getItem().onUseTick(level, p, fire, 72000 - i);
		c.check(ahead.getRemainingFireTicks() > 0 && behind.getRemainingFireTicks() <= 0 && p.getInventory().countItem(Items.BLAZE_POWDER) == 1, "what is ahead burns, what is beside does not, two powders for three seconds", ahead.getRemainingFireTicks() + " " + p.getInventory().countItem(Items.BLAZE_POWDER));
		p.stopUsingItem();
		ahead.discard();
		behind.discard();
		p.discard();
		c.done(helper);
	}

	@GameTest(maxTicks = 20000)
	public void throwing(GameTestHelper helper) {
		awake(helper, () -> throwingNow(helper), 400);
	}

	private void throwingNow(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		BlockPos at = place(level, helper, 400);
		ServerPlayer p = player(level, at.offset(0, 0, -8), 0, 10);
		c.check(thrown(level, p, Arms.HAND_GRENADE, 1, false).getOwner() == p, "a bomb knows who threw it", "");
		ItemStack held = give(p, Arms.HAND_GRENADE, 2);
		held.use(level, p, InteractionHand.MAIN_HAND);
		c.check(held.getCount() == 1 && level.getEntitiesOfClass(ThrownBomb.class, new AABB(at).inflate(12)).size() == 1, "throwing uses one up", held);
		level.getEntitiesOfClass(ThrownBomb.class, new AABB(at).inflate(12)).forEach(Entity::discard);
		// Hand grenade: rolls, waits, bursts, digs nothing
		ThrownBomb g = thrown(level, p, Arms.HAND_GRENADE, 0.7F, false);
		int t = fly(level, g, 200);
		LivingEntity near = mob(level, EntityType.COW, g.position().add(1.5, 0.2, 0));
		c.check(t == ThrownBomb.FUSE && holes(level, at) == 0 && g.getY() >= at.getY() - 0.1, "a grenade goes off after 4 seconds, and leaves the ground whole", t + " at " + g.position());
		g = thrown(level, p, Arms.HAND_GRENADE, 0.7F, false);
		fly(level, g, 200);
		c.check(!near.isAlive() || near.getHealth() < near.getMaxHealth(), "who stands beside it is hurt", near.getHealth());
		near.discard();
		p.setXRot(-8);
		// Sticky: stays on the wall, and on a mob
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, 0, 0), at.offset(2, 4, 0))) level.setBlockAndUpdate(q, Blocks.OBSIDIAN.defaultBlockState());
		ThrownBomb s = thrown(level, p, Arms.STICKY_BOMB, 1.1F, false);
		for (int i = 0; i < 40; i++) {
			s.tickCount++;
			s.tick();
		}
		Vec3 there = s.position();
		c.check(!s.isRemoved() && Math.abs(there.z - at.getZ()) < 0.2 && there.y > at.getY() + 0.1, "a sticky bomb stays on the wall", there);
		s.discard();
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-2, 0, 0), at.offset(2, 4, 0))) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
		LivingEntity golem = mob(level, EntityType.IRON_GOLEM, at.getBottomCenter());
		s = thrown(level, p, Arms.STICKY_BOMB, 1.1F, false);
		for (int i = 0; i < 20; i++) {
			s.tickCount++;
			s.tick();
		}
		golem.setPos(golem.position().add(3, 0, 3));
		s.tickCount++;
		s.tick();
		c.check(s.distanceTo(golem) < 2.5, "and goes along with whom it sticks to", s.distanceTo(golem));
		s.discard();
		golem.discard();
		p.setXRot(10);
		// Dynamite digs
		t = fly(level, thrown(level, p, Arms.DYNAMITE, 0.8F, false), 200);
		c.check(t < 60 && holes(level, at) > 0, "dynamite goes off where it lands, and digs", t + " " + holes(level, at));
		at = place(level, helper, 400);
		// Fire bottle
		fly(level, thrown(level, p, Arms.FIRE_BOTTLE, 0.8F, false), 200);
		int fires = 0;
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-9, 0, -9), at.offset(9, 2, 9))) if (level.getBlockState(q).is(Blocks.FIRE)) fires++;
		c.check(fires >= 8 && holes(level, at) == 0, "a fire bottle burns where it breaks", fires);
		at = place(level, helper, 400);
		// Smoke
		Mob zombie = (Mob) mob(level, EntityType.ZOMBIE, at.getBottomCenter().add(0, 0, 8));
		zombie.setTarget(p);
		Senses.tick(level);
		c.check(zombie.getTarget() == p, "a zombie sees who is there", "");
		Senses.smoke(level, p.position());
		Senses.tick(level);
		c.check(zombie.getTarget() == null, "but not through smoke", "");
		// Flash, with somebody behind a wall
		for (BlockPos q : BlockPos.betweenClosed(at.offset(4, 0, -2), at.offset(4, 4, 2))) level.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
		LivingEntity hidden = mob(level, EntityType.ZOMBIE, at.getBottomCenter().add(6, 0, 0));
		Senses.flash(level, at.getBottomCenter().add(0, 0.3, 0));
		c.check(zombie.hasEffect(MobEffects.SLOWNESS) && zombie.hasEffect(MobEffects.BLINDNESS) && !hidden.hasEffect(MobEffects.SLOWNESS), "a flash blinds and slows who sees it", "");
		zombie.discard();
		hidden.discard();
		p.discard();
		c.done(helper);
	}

	@GameTest(maxTicks = 20000)
	public void lying(GameTestHelper helper) {
		awake(helper, () -> lyingNow(helper), 600);
	}

	private void lyingNow(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		BlockPos at = place(level, helper, 600);
		ServerPlayer p = player(level, at.offset(0, 0, -8), 0, 10);
		// Mine
		BlockState mine = Arms.LAND_MINE.defaultBlockState();
		level.setBlockAndUpdate(at, mine);
		LivingEntity cow = mob(level, EntityType.IRON_GOLEM, at.getBottomCenter());
		step(level, at, cow);
		c.check(level.getBlockState(at).is(Arms.LAND_MINE), "a mine that was just laid is not ready", "");
		level.setBlockAndUpdate(at, mine.setValue(LandMine.READY, true));
		cow.setShiftKeyDown(true);
		step(level, at, cow);
		c.check(level.getBlockState(at).is(Arms.LAND_MINE), "sneaking is safe", "");
		cow.setShiftKeyDown(false);
		step(level, at, cow);
		c.check(!level.getBlockState(at).is(Arms.LAND_MINE) && cow.getHealth() < cow.getMaxHealth() && holes(level, at) > 0, "stepping on it is not", cow.getHealth());
		cow.discard();
		at = place(level, helper, 600);
		level.setBlockAndUpdate(at, mine);
		level.setBlockAndUpdate(at.below(), Blocks.AIR.defaultBlockState());
		c.check(level.getBlockState(at).isAir(), "and does not hang in the air", "");
		// Remote bomb
		at = place(level, helper, 600);
		ServerPlayer other = player(level, at.offset(8, 0, 8), 0, 0);
		level.setBlockAndUpdate(at, Arms.REMOTE_BOMB.defaultBlockState());
		Arms.REMOTE_BOMB.setPlacedBy(level, at, level.getBlockState(at), p, new ItemStack(Arms.REMOTE_BOMB));
		int theirs = RemoteBomb.press(level, other), mine2 = RemoteBomb.press(level, p);
		c.check(theirs == 0 && mine2 == 1, "a button only sets off one's own", theirs + " " + mine2);
		BlockPos bomb = at;
		helper.runAfterDelay(6, () -> {
			c.check(level.getBlockState(bomb).isAir() && holes(level, bomb) > 0, "and it goes off", holes(level, bomb));
			c.check(RemoteBomb.press(level, p) == 0, "once", "");
			p.discard();
			other.discard();
			c.done(helper);
		});
	}

	private static void step(ServerLevel level, BlockPos at, Entity e) {
		e.setPos(at.getBottomCenter());
		try {
			var m = net.minecraft.world.level.block.state.BlockBehaviour.class.getDeclaredMethod("entityInside", BlockState.class, net.minecraft.world.level.Level.class, BlockPos.class, Entity.class, net.minecraft.world.entity.InsideBlockEffectApplier.class, boolean.class);
			m.setAccessible(true);
			m.invoke(level.getBlockState(at).getBlock(), level.getBlockState(at), level, at, e, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, true);
		} catch (ReflectiveOperationException x) {
			throw new RuntimeException(x);
		}
	}

	@GameTest(maxTicks = 20000)
	public void bigOnes(GameTestHelper helper) {
		awake(helper, () -> bigOnesNow(helper), 1000, 1280, 1400);
	}

	private void bigOnesNow(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		NukeBlock mini = (NukeBlock) Chemistry.MINI_NUKE, neutron = (NukeBlock) Chemistry.NEUTRON_BOMB, giant = (NukeBlock) Chemistry.GIANT_NUKE;
		c.check(mini.radius * 2 == Nukes.NUKE && giant.radius == Nukes.HYDROGEN * 2 && !neutron.breaks && mini.breaks && giant.breaks, "how wide each is", mini.radius + " " + neutron.radius + " " + giant.radius);
		c.check(java.util.stream.Stream.of(mini, neutron, giant).allMatch(b -> Chemistry.BOMB.isValid(b.defaultBlockState())), "each can be armed", "");
		BlockPos at = place(level, helper, 1000);
		LivingEntity cow = mob(level, EntityType.COW, at.getBottomCenter().add(6, 0, 0));
		var lies = new ItemEntity(level, at.getX() + 3, at.getY() + 0.2, at.getZ(), new ItemStack(Items.DIAMOND));
		level.addFreshEntity(lies);
		Nukes.detonate(level, at, neutron.radius, neutron.breaks);
		for (int i = 0; i < 20; i++) Nukes.tick(level);
		c.check(!cow.isAlive() && lies.isAlive() && holes(level, at) == 0, "a neutron bomb kills and breaks nothing", cow.getHealth() + " " + holes(level, at));
		c.check(Nukes.fallout(level, at.getX(), at.getY(), at.getZ()) > 0.9, "and leaves radiation", Nukes.fallout(level, at.getX(), at.getY(), at.getZ()));
		lies.discard();
		// Missile
		BlockPos goal = place(level, helper, 1400);
		ServerPlayer p = player(level, goal.offset(0, 0, -8), 0, 30);
		ItemStack m = give(p, Arms.NUCLEAR_MISSILE, 1);
		m.use(level, p, InteractionHand.MAIN_HAND);
		c.check(!m.isEmpty() && Missile.flying(level) == 0, "a missile does not go off in one's own face", m);
		p.discard();
		BlockPos from = place(level, helper, 1280);
		Missile.send(level, from.getCenter(), goal.getCenter());
		c.check(Missile.flying(level) == 1, "sent off it flies", Missile.flying(level));
		helper.succeedWhen(() -> {
			if (Nukes.blasts(level).stream().noneMatch(b -> b.at().equals(goal) && b.radius() == Nukes.NUKE)) helper.fail(Component.literal("still flying"));
			c.check(Missile.flying(level) == 0, "and lands where it was sent", "");
			if (!c.wrong.isEmpty()) helper.fail(Component.literal(c.wrong.toString()));
		});
	}

	@GameTest
	public void bags(GameTestHelper helper) {
		Claims c = new Claims();
		ServerLevel level = helper.getLevel();
		ServerPlayer p = ChemistryTest.somebody(level);
		int[] slots = {9, 18, 27, 54};
		Item[] bags = {Arms.BOOK_BAG, Arms.BIG_BOOK_BAG, Arms.HIKING_BACKPACK, Arms.ARMY_BACKPACK};
		for (int i = 0; i < 4; i++) c.check(((Bag) bags[i]).rows * 9 == slots[i], slots[i] + " slots", ((Bag) bags[i]).rows);
		ItemStack bag = give(p, Arms.BOOK_BAG, 1);
		bag.use(level, p, InteractionHand.MAIN_HAND);
		c.check(p.containerMenu instanceof Bag.Menu && p.containerMenu.slots.size() == 9 + 36, "using it opens it", p.containerMenu);
		if (p.containerMenu instanceof Bag.Menu menu) {
			menu.getSlot(4).set(new ItemStack(Items.DIAMOND, 7));
			c.check(contents(bag) == 7, "what is put in is in it at once", contents(bag));
			// Its own place in the hotbar, slot 0
			int own = 9 + 27 + p.getInventory().getSelectedSlot();
			c.check(menu.getSlot(own).getItem() == bag, "that is where the bag is", menu.getSlot(own).getItem());
			menu.clicked(own, 0, ClickType.PICKUP, p);
			menu.clicked(own, 0, ClickType.QUICK_MOVE, p);
			menu.clicked(own, 1, ClickType.THROW, p);
			menu.clicked(0, p.getInventory().getSelectedSlot(), ClickType.SWAP, p);
			c.check(p.getMainHandItem() == bag && menu.getCarried().isEmpty() && contents(bag) == 7, "the open bag cannot be taken away", p.getMainHandItem());
			menu.getSlot(9).set(new ItemStack(Arms.BIG_BOOK_BAG));
			menu.clicked(9, 0, ClickType.QUICK_MOVE, p);
			c.check(menu.getSlot(9).getItem().is(Arms.BIG_BOOK_BAG), "no bag in a bag by shift-click", "");
			menu.clicked(9, 0, ClickType.PICKUP, p);
			menu.clicked(0, 0, ClickType.PICKUP, p);
			c.check(menu.getCarried().is(Arms.BIG_BOOK_BAG) && menu.getSlot(0).getItem().isEmpty(), "nor by hand", menu.getSlot(0).getItem());
			menu.clicked(9, 0, ClickType.PICKUP, p);
			menu.clicked(4, 0, ClickType.QUICK_MOVE, p);
			c.check(p.getInventory().countItem(Items.DIAMOND) == 7 && contents(bag) == 0, "taking out empties it", contents(bag));
			menu.getSlot(0).set(new ItemStack(Items.DIAMOND, 5));
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			c.check(!menu.stillValid(p), "without the bag in the hand it closes", "");
			p.closeContainer();
		}
		// A bigger one keeps what was in the smaller
		ItemStack l = new ItemStack(Items.LEATHER), w = new ItemStack(Items.RED_WOOL);
		var input = CraftingInput.of(3, 3, List.of(l, w, l, l, bag, l, l, l, l));
		ItemStack out = level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level).map(r -> r.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
		c.check(out.is(Arms.BIG_BOOK_BAG) && contents(out) == 5, "making it bigger keeps what is in it", out + " " + contents(out));
		p.discard();
		c.done(helper);
	}

	private static int contents(ItemStack bag) {
		return bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().mapToInt(ItemStack::getCount).sum();
	}
}
