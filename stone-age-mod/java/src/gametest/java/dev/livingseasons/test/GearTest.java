package dev.livingseasons.test;

import dev.flintfall.Flintfall;
import dev.livingseasons.arms.*;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What 1.2.0 brought: falling over, traps, armor, turrets and the rest. */
public class GearTest {
	private static ArmsTest.Claims claims() {
		return new ArmsTest.Claims();
	}

	private static ItemStack give(ServerPlayer p, Item i, int n) {
		return ArmsTest.give(p, i, n);
	}

	static ServerPlayer player(ServerLevel level, BlockPos at, float yaw, float pitch) {
		ServerPlayer p = ArmsTest.player(level, at, yaw, pitch);
		p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		return p;
	}

	private static <T extends Mob> T awakeMob(ServerLevel level, EntityType<T> type, Vec3 at) {
		T m = ArmsTest.mob(level, type, at);
		m.setNoAi(false);
		m.setPersistenceRequired();
		return m;
	}

	private static Vec3 at(BlockPos p, double x, double z) {
		return p.getBottomCenter().add(x, 0, z);
	}

	private static InteractionResult use(ServerPlayer p, BlockPos pos, Item with, boolean sneak) {
		p.setShiftKeyDown(sneak);
		ServerLevel level = p.level();
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		InteractionResult r = with == null ? level.getBlockState(pos).useWithoutItem(level, p, hit) : level.getBlockState(pos).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit);
		p.setShiftKeyDown(false);
		return r;
	}

	private static ItemStack box(ItemStack... in) {
		ItemStack s = new ItemStack(Arms.AMMO_BOX);
		s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(in)));
		return s;
	}

	private static int in(ItemStack box) {
		return box.get(DataComponents.CONTAINER).nonEmptyStream().mapToInt(ItemStack::getCount).sum();
	}

	private static void clear(ServerLevel level, BlockPos at) {
		for (Entity e : level.getEntities((Entity) null, new AABB(at).inflate(20), e -> !(e instanceof ServerPlayer))) e.discard();
	}

	@GameTest(maxTicks = 600)
	public void taser(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 2600);
			ServerPlayer p = player(level, at, 0, 0), other = player(level, at.offset(6, 0, 0), 90, 0);
			ItemStack s = give(p, Arms.TASER, 1);
			Mob husk = awakeMob(level, EntityType.HUSK, at(at, 0, 4));
			husk.setTarget(p);
			s.use(level, p, InteractionHand.MAIN_HAND);
			c.check(Down.is(husk) && husk.getHealth() >= 18, "a taser drops a monster and hardly hurts it", husk.getHealth());
			c.check(!Taser.shock(level, p, husk), "one that lies there is not tased again", "");
			float before = p.getHealth();
			husk.doHurtTarget(level, p);
			c.check(p.getHealth() == before, "it cannot hit anybody while it lies there", p.getHealth());
			// The other player
			c.check(Taser.shock(level, p, other) && Down.is(other), "a taser drops another player", "");
			give(other, Items.SNOWBALL, 1);
			c.check(AttackEntityCallback.EVENT.invoker().interact(other, level, InteractionHand.MAIN_HAND, husk, null) == InteractionResult.FAIL && UseItemCallback.EVENT.invoker().interact(other, level, InteractionHand.MAIN_HAND) == InteractionResult.FAIL
				&& AttackEntityCallback.EVENT.invoker().interact(p, level, InteractionHand.MAIN_HAND, husk, null) == InteractionResult.PASS, "who lies there can neither hit nor use anything", "");
			LivingEntity warden = ArmsTest.mob(level, EntityType.WARDEN, at(at, -6, 6));
			c.check(!Taser.shock(level, p, warden) && !Down.is(warden), "a Warden is too big", "");
			warden.discard();
			Vec3 lay = husk.position();
			ArmsTest.later(h, 60, () -> c.check(Down.is(husk) && husk.position().distanceTo(lay) < 0.2, "it stays where it fell for 3 seconds", husk.position().distanceTo(lay)));
			ArmsTest.later(h, 90, () -> c.check(!Down.is(husk) && !Down.is(other) && !Down.can(husk) && !Taser.shock(level, p, husk), "after 4 seconds they are up, and it does not work again right away", ""));
			ArmsTest.later(h, 150, () -> {
				c.check(husk.position().distanceTo(lay) > 1, "then it comes after you again", husk.position().distanceTo(lay));
				husk.discard();
			});
			ArmsTest.later(h, 190, () -> {
				c.check(Down.can(other), "5 seconds after getting up it works again", "");
				s.setDamageValue(s.getMaxDamage());
				p.getInventory().clearContent();
				p.setItemInHand(InteractionHand.MAIN_HAND, s);
				c.check(s.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "an empty one does nothing", "");
				ItemStack battery = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.livingseasons.LivingSeasons.id("battery")), 2);
				p.getInventory().setItem(9, battery);
				p.getCooldowns().removeCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Arms.TASER));
				s.use(level, p, InteractionHand.MAIN_HAND);
				c.check(battery.getCount() == 1 && s.getDamageValue() == 1, "a new battery goes in by itself and gives 10 shots", battery.getCount() + " " + s.getDamageValue());
				p.discard();
				other.discard();
				c.done(h);
			});
		}, 2600);
	}

	@GameTest(maxTicks = 400)
	public void sleep(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 2700);
			ServerPlayer p = player(level, at, 0, 5);
			Mob cow = awakeMob(level, EntityType.COW, at(at, 0, 6));
			ItemStack gun = give(p, Arms.TRANQUILIZER_GUN, 1);
			c.check(gun.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "without darts it does not shoot", "");
			p.getInventory().setItem(9, new ItemStack(Arms.TRANQUILIZER_DART, 3));
			gun.use(level, p, InteractionHand.MAIN_HAND);
			ArmsTest.later(h, 20, () -> {
				c.check(Down.is(cow) && cow.getHealth() == cow.getMaxHealth() && p.getInventory().getItem(9).getCount() == 2, "a dart puts a cow to sleep and does not hurt it", cow.getHealth());
				Vec3 lay = cow.position();
				ArmsTest.later(h, 100, () -> {
					c.check(Down.is(cow) && cow.position().distanceTo(lay) < 0.2, "it goes on sleeping", "");
					cow.hurtServer(level, level.damageSources().playerAttack(p), 1);
					ArmsTest.later(h, 20, () -> {
						c.check(!Down.is(cow), "it wakes up when it is hurt", "");
						cow.discard();
						clear(level, at);
						p.discard();
						c.done(h);
					});
				});
			});
		}, 2700);
	}

	@GameTest(maxTicks = 300)
	public void crossbow(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 2800);
			ServerPlayer p = player(level, at, 0, 0);
			ItemStack ours = new ItemStack(Arms.TACTICAL_CROSSBOW), theirs = new ItemStack(Items.CROSSBOW);
			int a = CrossbowItem.getChargeDuration(ours, p), b = CrossbowItem.getChargeDuration(theirs, p);
			c.check(b == 25 && a <= 13, "it loads in half the time", a + " " + b);
			double[] fast = new double[2];
			int i = 0;
			for (Item kind : List.of(Items.CROSSBOW, Arms.TACTICAL_CROSSBOW)) {
				ItemStack s = give(p, kind, 1);
				p.getInventory().setItem(9, new ItemStack(Items.ARROW, 4));
				s.use(level, p, InteractionHand.MAIN_HAND);
				s.onUseTick(level, p, s.getUseDuration(p) - 40);
				s.releaseUsing(level, p, s.getUseDuration(p) - 40);
				p.stopUsingItem();
				c.check(CrossbowItem.isCharged(s), "loaded with an arrow", kind);
				s.use(level, p, InteractionHand.MAIN_HAND);
				var arrows = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(at).inflate(6));
				fast[i++] = arrows.isEmpty() ? 0 : arrows.getFirst().getDeltaMovement().length();
				arrows.forEach(Entity::discard);
			}
			c.check(fast[0] > 2.9 && fast[1] > fast[0] * 1.4, "and shoots harder", fast[0] + " " + fast[1]);
			ItemStack scoped = Guns.join(List.of(ours, new ItemStack(Guns.ITEMS.get("scope"))));
			c.check(Guns.on(scoped, "sight").equals("scope") && Guns.join(List.of(ours, new ItemStack(Guns.ITEMS.get("suppressor")))).isEmpty(), "takes a scope at the Gunsmith Table, and no suppressor", scoped);
			p.setItemInHand(InteractionHand.MAIN_HAND, scoped);
			p.setPose(Pose.CROUCHING);
			c.check(Gun.zoom(p) == 3, "sneaking looks through it", Gun.zoom(p));
			c.check(Guns.join(List.of(scoped)).is(Arms.TACTICAL_CROSSBOW) && Guns.leftover(List.of(scoped)).size() == 1, "and it comes off again", "");
			p.discard();
			c.done(h);
		}, 2800);
	}

	@GameTest(maxTicks = 500)
	public void blasts(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 3000);
			ServerPlayer p = player(level, at.offset(0, 0, -8), 0, 0);
			BlockPos clay = at.offset(-5, 0, 0);
			level.setBlockAndUpdate(clay, Arms.CLAYMORE.defaultBlockState().setValue(Claymore.FACING, Direction.SOUTH));
			LivingEntity behind = ArmsTest.mob(level, EntityType.HUSK, at(clay, 0, -2));
			ArmsTest.later(h, 60, () -> {
				c.check(level.getBlockState(clay).is(Arms.CLAYMORE) && level.getBlockState(clay).getValue(Claymore.READY), "a claymore does not mind who stands behind it", "");
				LivingEntity front = ArmsTest.mob(level, EntityType.HUSK, at(clay, 0.5, 3));
				ArmsTest.later(h, 8, () -> {
					c.check(level.getBlockState(clay).isAir() && front.getHealth() <= 5 && behind.getHealth() == 20, "it blasts who walks in front, and only them", front.getHealth() + " " + behind.getHealth());
					c.check(ArmsTest.holes(level, at) == 0, "and breaks nothing", ArmsTest.holes(level, at));
					clear(level, at);
				});
			});
			// A wall two thick with an iron door beside it
			for (int x = 0; x <= 6; x++) for (int y = 0; y < 4; y++) for (int z = 3; z <= 4; z++) level.setBlockAndUpdate(at.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
			level.setBlockAndUpdate(at.offset(2, 1, 6), Blocks.GLASS.defaultBlockState());
			BlockPos charge = at.offset(2, 1, 2);
			level.setBlockAndUpdate(charge, Arms.C4_DOOR_CHARGE.defaultBlockState().setValue(DoorCharge.FACING, Direction.NORTH));
			for (int y = 0; y < 2; y++) for (int z = 3; z <= 4; z++) level.setBlockAndUpdate(at.offset(6, y, z), Blocks.AIR.defaultBlockState());
			BlockState door = Blocks.IRON_DOOR.defaultBlockState();
			level.setBlock(at.offset(6, 0, 3), door, 18);
			level.setBlock(at.offset(6, 1, 3), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
			BlockPos onDoor = at.offset(6, 1, 2);
			level.setBlockAndUpdate(onDoor, Arms.C4_DOOR_CHARGE.defaultBlockState().setValue(DoorCharge.FACING, Direction.NORTH));
			use(p, charge, null, false);
			use(p, onDoor, null, false);
			ArmsTest.later(h, 60, () -> c.check(level.getBlockState(charge).is(Arms.C4_DOOR_CHARGE), "a door charge waits", ""));
			ArmsTest.later(h, 100, () -> {
				int gone = 0;
				for (int x = 0; x <= 5; x++) for (int y = 0; y < 4; y++) for (int z = 3; z <= 4; z++) if (level.getBlockState(at.offset(x, y, z)).isAir()) gone++;
				c.check(gone == 4 && level.getBlockState(at.offset(2, 0, 4)).isAir() && level.getBlockState(at.offset(2, 1, 6)).is(Blocks.GLASS), "after 4 seconds there is a way through as big as a door, no more", gone);
				c.check(level.getBlockState(at.offset(6, 0, 3)).isAir() && level.getBlockState(at.offset(6, 1, 3)).isAir(), "it opens an iron door", level.getBlockState(at.offset(6, 0, 3)));
				// The mortar, over a wall
				BlockPos m = at.offset(0, 0, -6);
				level.setBlockAndUpdate(m, Arms.MORTAR.defaultBlockState().setValue(Mortar.FACING, Direction.SOUTH));
				use(p, m, null, false);
				c.check(level.getBlockState(m).getValue(Mortar.FAR) == 3, "using a mortar sets it further", "");
				use(p, m, null, true);
				use(p, m, null, true);
				c.check(level.getBlockState(m).getValue(Mortar.FAR) == 1, "sneaking sets it nearer", "");
				ItemStack bombs = give(p, Arms.HAND_GRENADE, 3);
				List<String> seen = new ArrayList<>();
				boolean ok = true;
				for (int far : new int[]{1, 4, 8}) {
					level.setBlockAndUpdate(m, level.getBlockState(m).setValue(Mortar.FAR, far));
					p.getCooldowns().removeCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Arms.HAND_GRENADE));
					use(p, m, Arms.HAND_GRENADE, false);
					ThrownBomb b = level.getEntitiesOfClass(ThrownBomb.class, new AABB(m).inflate(3)).getFirst();
					double top = 0;
					Vec3 last = b.position();
					// By hand, and only as far as it is above the ground: the land out there is asleep.
					for (int i = 0; i < 199 && !b.isRemoved() && (b.getY() > m.getY() + 0.7 || b.getDeltaMovement().y > 0); i++) {
						last = b.position();
						b.tick();
						top = Math.max(top, b.getY() - m.getY());
					}
					double reached = last.subtract(m.getBottomCenter()).horizontalDistance();
					seen.add(far * 10 + ": " + Math.round(reached * 10) / 10.0 + " up " + Math.round(top));
					ok &= Math.abs(reached - far * 10) < 1.5 + far * 0.5 && top > far * 4;
					b.discard();
				}
				c.check(ok && bombs.getCount() == 0, "a mortar throws high and as far as it is set", seen);
				clear(level, at);
				p.discard();
				c.done(h);
			});
		}, 3000);
	}

	@GameTest(maxTicks = 300)
	public void armor(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 3100);
			ServerPlayer p = player(level, at, 0, 0);
			LivingEntity husk = ArmsTest.mob(level, EntityType.HUSK, at(at, 0, 1.6));
			float bare = Gear.bullet(husk, 10);
			husk.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Arms.BULLETPROOF_VEST));
			float vest = Gear.bullet(husk, 10);
			husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Arms.COMBAT_HELMET));
			float both = Gear.bullet(husk, 10);
			c.check(bare == 10 && Math.abs(vest - 4) < 0.01 && Math.abs(both - 2) < 0.01, "a vest stops 60 percent of a bullet, with the helmet 80", bare + " " + vest + " " + both);
			ItemStack gun = give(p, Guns.ITEMS.get("mauser_98k"), 1);
			gun.set(Guns.LOADED, 5);
			gun.use(level, p, InteractionHand.MAIN_HAND);
			c.check(husk.getHealth() > 18 && husk.getHealth() < 20, "somebody in both hardly feels a rifle", husk.getHealth());
			husk.discard();
			c.check(p.getEquipmentSlotForItem(new ItemStack(Arms.NIGHT_VISION_GOGGLES)) == EquipmentSlot.HEAD && p.getEquipmentSlotForItem(new ItemStack(Arms.BULLETPROOF_VEST)) == EquipmentSlot.CHEST, "they are worn where they belong", "");
			// The shield
			ItemStack shield = give(p, Arms.RIOT_SHIELD, 1);
			LivingEntity ahead = ArmsTest.mob(level, EntityType.HUSK, at(at, 0, 3)), back = ArmsTest.mob(level, EntityType.HUSK, at(at, 0, -3));
			p.startUsingItem(InteractionHand.MAIN_HAND);
			c.check(p.isBlocking(), "a riot shield is up at once", "");
			p.hurtServer(level, new DamageSource(level.registryAccess().getOrThrow(Guns.BULLET), ahead), 10);
			float front = p.getHealth();
			int worn = shield.getDamageValue();
			p.invulnerableTime = 0;
			p.hurtServer(level, new DamageSource(level.registryAccess().getOrThrow(Guns.BULLET), back), 10);
			c.check(front == 20 && worn > 0 && p.getHealth() == 10, "it stops bullets from the front, not from behind", front + " " + worn + " " + p.getHealth());
			p.setHealth(20);
			p.invulnerableTime = 0;
			c.check(!Taser.shock(level, player(level, at.offset(0, 0, 3), 180, 0), p), "and the needles of a taser", "");
			p.stopUsingItem();
			clear(level, at);
			// The goggles
			ItemStack g = new ItemStack(Arms.NIGHT_VISION_GOGGLES);
			p.setItemSlot(EquipmentSlot.HEAD, g);
			for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 3, 1))) if (!q.equals(at) && !q.equals(at.above())) level.setBlockAndUpdate(q, Blocks.STONE.defaultBlockState());
			// Nobody is connected, so nothing ticks this player by itself.
			for (int i = 1; i < 100; i++) ArmsTest.later(h, i, () -> {
				if (!p.isRemoved()) p.doTick();
			});
			ArmsTest.later(h, 30, () -> {
				c.check(p.hasEffect(MobEffects.NIGHT_VISION) && g.getDamageValue() > 0, "goggles see in the dark and use their battery", g.getDamageValue());
				p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
				ArmsTest.later(h, 12, () -> {
					c.check(!p.hasEffect(MobEffects.NIGHT_VISION), "without them it is dark again", "");
					g.setDamageValue(g.getMaxDamage());
					p.setItemSlot(EquipmentSlot.HEAD, g);
					ArmsTest.later(h, 30, () -> {
						c.check(!p.hasEffect(MobEffects.NIGHT_VISION), "with an empty battery they do nothing", "");
						p.discard();
						for (ServerPlayer q : List.copyOf(level.players())) if (q.blockPosition().closerThan(at, 12)) q.discard();
						c.done(h);
					});
				});
			});
		}, 3100);
	}

	@GameTest(maxTicks = 500)
	public void turrets(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 3200), mg = at.offset(-7, 0, -7), sniper = at.offset(7, 0, -7);
			ServerPlayer p = player(level, at.offset(0, 0, -3), 0, 0);
			for (var e : java.util.Map.of(mg, Arms.MACHINE_GUN_TURRET, sniper, Arms.SNIPER_TURRET).entrySet()) {
				level.setBlockAndUpdate(e.getKey(), e.getValue().defaultBlockState());
				e.getValue().setPlacedBy(level, e.getKey(), level.getBlockState(e.getKey()), p, ItemStack.EMPTY);
			}
			TurretEntity a = (TurretEntity) level.getBlockEntity(mg), b = (TurretEntity) level.getBlockEntity(sniper);
			dev.livingseasons.beast.DireWolf wolf = ArmsTest.mob(level, dev.livingseasons.beast.Beasts.DIRE_WOLF, at(at, 3, -3));
			wolf.tame(p);
			LivingEntity mammoth = ArmsTest.mob(level, dev.livingseasons.beast.Beasts.MAMMOTH, at(at, -6, 3));
			LivingEntity cow = ArmsTest.mob(level, EntityType.COW, at(at, -3, -3)), husk = ArmsTest.mob(level, EntityType.HUSK, at(at, 0, 4));
			ArmsTest.later(h, 30, () -> {
				c.check(husk.getHealth() == 20, "without rounds they do nothing", husk.getHealth());
				ItemStack rounds = give(p, Guns.ITEMS.get("rifle_round"), 40);
				use(p, mg, rounds.getItem(), false);
				c.check(a.rounds() == 40 && p.getMainHandItem().isEmpty(), "rounds go in by hand", a.rounds());
				ArmsTest.later(h, 60, () -> {
					c.check(!husk.isAlive() && a.rounds() < 40, "a machine gun turret kills a monster", husk.getHealth() + " " + a.rounds());
					c.check(cow.getHealth() == cow.getMaxHealth() && p.getHealth() == 20, "and leaves cows and players alone", cow.getHealth() + " " + p.getHealth());
					c.check(wolf.getHealth() == wolf.getMaxHealth() && mammoth.getHealth() == mammoth.getMaxHealth(), "and a tame wolf and a peaceful mammoth", wolf.getHealth() + " " + mammoth.getHealth());
					ItemStack box = box(new ItemStack(Guns.ITEMS.get("heavy_round"), 20), new ItemStack(Guns.ITEMS.get("pistol_round"), 5));
					p.setItemInHand(InteractionHand.MAIN_HAND, box);
					use(p, sniper, box.getItem(), false);
					c.check(b.rounds() == 20 && in(box) == 5, "or straight out of an Ammo Box", b.rounds() + " " + in(box));
					int before = a.rounds();
					use(p, mg, null, true);
					c.check(a.rounds() == 0 && p.getInventory().countItem(Guns.ITEMS.get("rifle_round")) == before, "sneaking takes them out again", before);
					LivingEntity hidden = ArmsTest.mob(level, EntityType.HUSK, at(at, 0, 7));
					for (int x = -2; x <= 2; x++) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(at.offset(x, y, 5), Blocks.STONE.defaultBlockState());
					ArmsTest.later(h, 70, () -> {
						c.check(hidden.getHealth() == 20 && b.rounds() == 20, "it does not shoot at walls", hidden.getHealth());
						hidden.setPos(at(at, 6, 7));
						ArmsTest.later(h, 130, () -> {
							c.check(!hidden.isAlive() && b.rounds() >= 17, "a sniper turret needs two shots", hidden.getHealth() + " " + b.rounds());
							level.destroyBlock(sniper, false);
							c.check(level.getEntitiesOfClass(ItemEntity.class, new AABB(sniper).inflate(3), e -> e.getItem().is(Guns.ITEMS.get("heavy_round"))).stream().mapToInt(e -> e.getItem().getCount()).sum() >= 17, "a broken one drops its rounds", "");
							clear(level, at);
							p.discard();
							c.done(h);
						});
					});
				});
			});
		}, 3200);
	}

	@GameTest(maxTicks = 400)
	public void ropeAndBox(GameTestHelper h) {
		ArmsTest.awake(h, () -> {
			ArmsTest.Claims c = claims();
			ServerLevel level = h.getLevel();
			BlockPos at = ArmsTest.place(level, h, 3300);
			ServerPlayer p = player(level, at.offset(0, 0, -5), 0, -30);
			for (int x = -2; x <= 2; x++) for (int y = 0; y < 7; y++) level.setBlockAndUpdate(at.offset(x, y, 3), Blocks.STONE.defaultBlockState());
			ItemStack hook = give(p, Arms.GRAPPLING_HOOK, 1);
			hook.use(level, p, InteractionHand.MAIN_HAND);
			ArmsTest.later(h, 15, () -> {
				Vec3 to = p.getAttached(Grapple.PULL);
				c.check(to != null && to.y > at.getY() + 4 && hook.getDamageValue() == 1, "the hook bites into the wall", to);
				if (to != null) {
					// The computer of the player does this; here there is none.
					int n = 0;
					for (; n < 60 && !Grapple.there(p, to); n++) {
						p.setDeltaMovement(Grapple.pull(p, to));
						p.move(MoverType.SELF, p.getDeltaMovement());
					}
					c.check(Grapple.there(p, to) && n < 30, "and pulls its owner there", n + " ticks " + p.position());
				}
				ArmsTest.later(h, 5, () -> {
					c.check(p.getAttached(Grapple.PULL) == null && level.getEntitiesOfClass(Grapple.class, new AABB(at).inflate(20)).isEmpty(), "there it lets go", "");
					p.getInventory().clearContent();
					// The box
					ItemStack gun = give(p, Guns.ITEMS.get("glock_17"), 1), box = box(new ItemStack(Guns.ITEMS.get("pistol_round"), 30), new ItemStack(Arms.ROCKET, 2));
					p.getInventory().setItem(12, box);
					((Gun) gun.getItem()).reload(p, gun);
					Long ready = gun.get(Guns.READY);
					c.check(ready != null, "a gun finds rounds in an Ammo Box", ready);
					gun.set(Guns.READY, 0L);
					gun.inventoryTick(level, p, EquipmentSlot.MAINHAND);
					c.check(gun.get(Guns.LOADED) == 17 && in(box) == 15, "and loads straight from it", gun.get(Guns.LOADED) + " " + in(box));
					AmmoBox b = (AmmoBox) Arms.AMMO_BOX;
					c.check(AmmoBox.has(p, Arms.ROCKET) && b.takes(new ItemStack(Items.ARROW)) && b.takes(new ItemStack(Items.SPECTRAL_ARROW)) && !b.takes(new ItemStack(Items.DIRT)) && !b.takes(new ItemStack(Arms.BOOK_BAG)), "only what can be shot goes into it", "");
					for (String m : List.of("copper", "bronze", "bismuth_bronze", "black_bronze", "iron", "steel")) c.check(b.takes(new ItemStack(Flintfall.item(m + "_arrow"))), "arrows with a metal tip go into it", m);
					// The sling
					Item stone = Flintfall.item("loose_stone");
					p.getInventory().clearContent();
					ItemStack sling = give(p, Flintfall.item("sling"), 1), stones = box(new ItemStack(stone, 2));
					c.check(b.takes(new ItemStack(stone)), "loose stones go into it", "");
					c.check(!AmmoBox.has(p, stone) && sling.use(level, p, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "a sling needs a stone", "");
					p.getInventory().setItem(12, stones);
					sling.use(level, p, InteractionHand.MAIN_HAND);
					sling.releaseUsing(level, p, sling.getUseDuration(p) - 20);
					p.stopUsingItem();
					c.check(in(stones) == 1, "a sling takes its stone out of the box", in(stones));
					level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(at).inflate(12)).forEach(Entity::discard);
					// Both bows shoot the arrow with the metal tip
					for (Item kind : List.of(Arms.COMPOUND_BOW, Arms.TACTICAL_CROSSBOW)) {
						p.getInventory().clearContent();
						ItemStack s = give(p, kind, 1);
						p.getInventory().setItem(9, new ItemStack(Flintfall.item("steel_arrow"), 2));
						s.use(level, p, InteractionHand.MAIN_HAND);
						s.onUseTick(level, p, s.getUseDuration(p) - 40);
						s.releaseUsing(level, p, s.getUseDuration(p) - 40);
						p.stopUsingItem();
						if (CrossbowItem.isCharged(s)) s.use(level, p, InteractionHand.MAIN_HAND);
						var shot = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, new AABB(at).inflate(12));
						c.check(shot.size() == 1 && shot.getFirst().getPickupItemStackOrigin().is(Flintfall.item("steel_arrow")) && p.getInventory().getItem(9).getCount() == 1, "shoots a steel arrow", kind + " " + shot);
						shot.forEach(Entity::discard);
					}
					p.discard();
					c.done(h);
				});
			});
		}, 3300);
	}
}
