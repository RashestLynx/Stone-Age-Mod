import { world, system, ItemStack } from "@minecraft/server";
import * as W from "./world.js";
import * as Engine from "./engine.js";
import * as Avalanche from "./avalanche.js";
import * as Fire from "./fire.js";
import * as Ice from "./ice.js";
import * as Leaves from "./leaves.js";
import { tickWarmth, sweepLights } from "./warmth.js";
import { tickAmbience, daylight } from "./ambience.js";
import { registerCommands } from "./menu.js";
import { later } from "./later.js";
import * as Frost from "./frost.js";
import { ate, tickFood, opened, broken, eating } from "./food.js";
import * as Fridge from "./fridge.js";
import * as Heater from "./heater.js";
import * as Furniture from "./furniture/main.js";
import { read } from "./cookbook.js";
import { read as readMetals } from "./metals/handbook.js";
import * as Ores from "./metals/ores.js";
import * as Flashlight from "./flashlight.js";
import * as Lab from "./lab/main.js";
import * as Guns from "./guns/main.js";
import * as Arms from "./arms/main.js";
import * as Timber from "./timber.js";
import * as Reindeer from "./reindeer.js";
import * as Workers from "./workers/main.js";
import { tickWinter, tooCold, lookAgain, fed } from "./winter.js";
import * as Crops from "./crops.js";
import * as Heat from "./heat.js";
import * as Grit from "./grit.js";
import * as Hail from "./hail.js";
import * as Rods from "./rods.js";
import * as Gifts from "./gifts.js";
import * as Goals from "./goals.js";
import * as Almanac from "./almanac.js";
import * as SkyLights from "./skylights.js";
import * as Survive from "./survive.js";
import * as StoneAge from "./stoneage.js";
import * as Phone from "./phone.js";
import * as HotAir from "./hotair.js";
import * as DryWinds from "./drywinds.js";
import * as Smoke from "./smoke.js";
import * as Beasts from "./beasts.js";
import * as Taming from "./taming.js";
import * as Horse from "./horse.js";
import * as Giants from "./giants.js";
import * as Ferals from "./ferals.js";
import * as Foes from "./foes.js";
import * as Fences from "./fences.js";
import * as Traps from "./traps.js";
import * as WildFruit from "./flint/wildfruit.js";
import * as Cozy from "./cozy.js";
import * as LeftHand from "./lefthand.js";
import * as Backpack from "./backpack.js";
import * as Worn from "./arms/worn.js";
import * as Parachute from "./parachute.js";
import * as Thermometer from "./thermometer.js";
import * as Flint from "./flint/main.js";
import * as Camp from "./workers/camp.js";
import * as Wounds from "./wounds.js";
import * as DeepWinter from "./deepwinter.js";
import * as Extras from "./extras.js";
import * as Aircraft from "./aircraft.js";
import * as Gps from "./gps.js";
import * as Drive from "./drive.js";
import * as Train from "./train.js";
import * as Gusts from "./gusts.js";
import * as Herds from "./herds.js";
import * as Moon from "./moon.js";
import * as Base from "./base.js";
import * as Rocket from "./rocket.js";
import * as Castle from "./castle.js";
import * as Invent from "./invent.js";
import * as Locks from "./locks.js";

const overworld = (d) => d.id === "minecraft:overworld";

// First of all: what is held back is held back from everything else.
Locks.start();
Foes.start();

system.beforeEvents.startup.subscribe(({ blockComponentRegistry, itemComponentRegistry, customCommandRegistry, dimensionRegistry }) => {
  Moon.register(dimensionRegistry);
  Fire.registerFire(blockComponentRegistry);
  Fridge.register(blockComponentRegistry);
  Heater.register(blockComponentRegistry);
  Furniture.register(blockComponentRegistry);
  Lab.register(blockComponentRegistry, itemComponentRegistry);
  Arms.register(blockComponentRegistry);
  Workers.register(itemComponentRegistry);
  StoneAge.register(blockComponentRegistry);
  Giants.register(blockComponentRegistry);
  Ferals.register(blockComponentRegistry);
  Fences.register(blockComponentRegistry);
  Castle.register(blockComponentRegistry);
  Invent.register(blockComponentRegistry, itemComponentRegistry);
  Traps.register(blockComponentRegistry);
  WildFruit.register(blockComponentRegistry);
  Extras.register(blockComponentRegistry, itemComponentRegistry);
  Thermometer.register(blockComponentRegistry);
  Flint.register(blockComponentRegistry, itemComponentRegistry);
  registerCommands(customCommandRegistry);
});

function every(run) {
  let told = 0;
  system.runInterval(() => {
    try {
      run();
    } catch (e) {
      if (told++ < 20) console.warn(`Stone Age Mod: ${e} ${e.stack}`);
    }
  }, 1);
}

world.afterEvents.worldLoad.subscribe(() => {
  Engine.start();
  sweepLights();
  every(tickWarmth);
  every(tickAmbience);
  every(walkOnIce);
  every(tickFood);
  every(Fridge.tickDoors);
  every(Reindeer.tick);
  every(tickWinter);
  Flashlight.start();
  every(Flashlight.tick);
  every(Guns.tick);
  every(Phone.tick);
  every(StoneAge.tick);
  every(HotAir.tick);
  every(Beasts.tick);
  every(Taming.tick);
  every(Horse.tick);
  every(Giants.tick);
  every(Ferals.tick);
  every(Fences.tick);
  Castle.start();
  Invent.start();
  every(Castle.tick);
  every(Invent.tick);
  every(Traps.tick);
  every(WildFruit.tick);
  every(Cozy.tick);
  every(LeftHand.tick);
  every(Survive.tickFires);
  every(Backpack.tick);
  every(() => Parachute.tick(world.getAllPlayers()));
  every(Flint.tick);
  every(Wounds.tick);
  every(Extras.tick);
  every(Aircraft.tick);
  every(Drive.tick);
  every(Train.tick);
  every(Gps.tick);
  every(Rocket.tick);
  every(Moon.tick);
  every(Herds.tick);
  every(Heat.tick);
  every(Grit.tick);
  every(Hail.tick);
  every(DryWinds.tick);
  every(Gusts.tick);
  every(Gifts.tick);
  every(Goals.tick);
  every(Almanac.tick);
  every(SkyLights.tick);
  every(() => Smoke.tick(daylight));
  Lab.start();
  every(Lab.tick);
  Arms.start();
  every(Arms.tick);
  Workers.start();
  every(Workers.tick);
});
system.beforeEvents.shutdown.subscribe(() => {
  Survive.saveFires();
  Heater.saveHeaters();
  StoneAge.saveRacks();
  Flint.save();
  Engine.stop();
});

world.afterEvents.playerSpawn.subscribe(({ player, initialSpawn }) => {
  Flint.spawned(player, initialSpawn);
});
world.afterEvents.weatherChange.subscribe(({ dimension, newWeather }) => {
  if (/overworld/.test(dimension)) Engine.weatherChanged(newWeather);
});

/** "I threw one snowball." */
world.afterEvents.projectileHitBlock.subscribe(({ projectile, dimension, location }) => {
  if (overworld(dimension) && (!projectile?.isValid || projectile.typeId === "minecraft:snowball")) Avalanche.trigger(Math.floor(location.x), Math.floor(location.z));
});
world.afterEvents.explosion.subscribe((e) => {
  const blown = e.getImpactedBlocks();
  if (!overworld(e.dimension) || !blown.length) return;
  for (const b of blown) W.forget(b.x, b.z);
  const { x, z } = blown[blown.length >> 1];
  later(2, () => {
    for (let i = 0; i < 4; i++) if (Avalanche.trigger(x + (i - 2) * 4, z + (((i * 3) % 4) - 2) * 4)) return;
  });
});
world.afterEvents.entitySpawn.subscribe(({ entity, cause }) => {
  if (entity.isValid) Survive.spawned(entity, cause);
  if (entity.isValid && overworld(entity.dimension)) {
    Gifts.cast(entity);
    Gifts.landed(entity);
  }
  if (!entity.isValid || entity.typeId !== "minecraft:lightning_bolt" || !overworld(entity.dimension)) return;
  const at = { ...entity.location };
  // What a lightning rod catches starts no fire.
  later(3, () => Rods.caught(at) || Fire.ignite(Math.floor(at.x), Math.floor(at.z), 2));
});

world.afterEvents.playerInteractWithBlock.subscribe(({ player, block, beforeItemStack }) => {
  opened(player, block);
  Fridge.usedBlock(block);
  if (/bone_meal$|fertilizer$/.test(beforeItemStack?.typeId ?? "") && overworld(block.dimension)) fed(block);
  // A hoe or a shovel just changed the ground here. Going by what it was would undo that.
  if (overworld(block.dimension)) W.forget(block.x, block.z);
});
world.beforeEvents.playerInteractWithEntity.subscribe((e) => {
  if (Horse.touched(e) || Wounds.touched(e) || Extras.touched(e) || Aircraft.touched(e) || Rocket.touched(e) || Drive.touched(e) || Train.touched(e) || Taming.touched(e) || Workers.touched(e.player, e.target, e.itemStack) || Survive.refuses(e.player, e.target, e.itemStack)) e.cancel = true;
  else Fridge.touched(e.player, e.target);
});
// The window itself opening and closing says it best, where the game tells us.
world.afterEvents.entityContainerOpened?.subscribe((e) => {
  Fridge.touched(e.openSource?.entity, e.entity);
  Workers.opened(e.openSource?.entity, e.entity);
  Backpack.opened(e.openSource?.entity, e.entity);
});
world.afterEvents.entityContainerClosed?.subscribe((e) => {
  Fridge.left(e.closeSource?.entity, e.entity);
  Workers.closed(e.closeSource?.entity, e.entity);
  Backpack.closed(e.closeSource?.entity, e.entity);
});
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && Fridge.loaded(entity));
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && DryWinds.loaded(entity));
world.afterEvents.entityHitEntity.subscribe(({ damagingEntity, hitEntity }) => DryWinds.hit(hitEntity, damagingEntity));
world.afterEvents.projectileHitEntity.subscribe((e) => DryWinds.hit(e.getEntityHit()?.entity, e.source));
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && Moon.stray(entity));
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && Flint.loaded(entity));
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && Workers.loaded(entity));
world.afterEvents.entityLoad.subscribe(({ entity }) => entity.isValid && Backpack.loaded(entity));
world.beforeEvents.playerLeave.subscribe(({ player }) => Backpack.leaving(player));
world.afterEvents.entityHurt.subscribe(Beasts.hurt);
world.afterEvents.entityHurt.subscribe(Wounds.struck, { entityTypes: ["minecraft:player"] });
world.afterEvents.entityHurt.subscribe(({ hurtEntity }) => Camp.hurt(hurtEntity), { entityTypes: ["ls:worker"] });
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Wounds.died(deadEntity), { entityTypes: ["minecraft:player"] });
world.afterEvents.entityDie.subscribe(({ deadEntity }) => deadEntity && Workers.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Backpack.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Worn.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Taming.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Giants.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Ferals.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => Cozy.died(deadEntity));
world.afterEvents.entityDie.subscribe(({ deadEntity, damageSource }) => StoneAge.died(deadEntity, damageSource));
world.afterEvents.entityHitBlock.subscribe(({ damagingEntity, hitBlock }) => StoneAge.struck(damagingEntity, hitBlock));
world.afterEvents.entityHitBlock.subscribe(({ damagingEntity }) => Backpack.struckGround(damagingEntity));
world.afterEvents.entityHitEntity.subscribe(({ damagingEntity, hitEntity }) => {
  Fridge.struck(damagingEntity, hitEntity);
  Guns.struck(damagingEntity, hitEntity);
  Arms.struck(damagingEntity, hitEntity);
  Castle.struck(damagingEntity, hitEntity);
  Beasts.bit({ damagingEntity, hitEntity });
  Backpack.struck(damagingEntity, hitEntity);
  Extras.struck({ damagingEntity, hitEntity });
  Aircraft.struck({ damagingEntity, hitEntity });
  Drive.struck({ damagingEntity, hitEntity });
  Train.struck({ damagingEntity, hitEntity });
  Rocket.struck({ damagingEntity, hitEntity });
});
world.afterEvents.itemStartUse.subscribe(({ source, itemStack }) => {
  if (Arms.isDown(source) || Locks.stops(source, itemStack?.typeId)) return;
  eating(source, true);
  Guns.held(source, itemStack);
  Arms.held(source, itemStack);
  Flint.started(source, itemStack);
});
world.afterEvents.itemStopUse.subscribe(({ source }) => {
  eating(source, false);
  Guns.letGo(source);
  Arms.letGo(source);
});
world.afterEvents.itemReleaseUse.subscribe(({ source, itemStack }) => (Guns.letGo(source), Arms.letGo(source), Flint.released(source, itemStack)));
world.afterEvents.playerSwingStart?.subscribe(({ player }) => Aircraft.swung(player) || Guns.swung(player));
world.afterEvents.itemCompleteUse.subscribe(({ source, itemStack }) => (ate(source, itemStack), Flint.ate(source, itemStack), itemStack?.typeId.startsWith("flintfall:") && Wounds.used(source, itemStack)));

/** Nothing takes root in frozen ground. */
world.beforeEvents.playerInteractWithBlock.subscribe((e) => {
  const { player, block, itemStack } = e;
  if (Locks.stops(player, block.typeId) || Locks.stops(player, itemStack?.typeId)) return void (e.cancel = true);
  if (Moon.used(e) || Camp.used(e) || DeepWinter.used(e) || LeftHand.used(e) || Guns.atTable(e) || Flint.used(e) || StoneAge.used(e) || Survive.tendFire(e) || Heater.tend(e)) return void (e.cancel = true);
  if (!itemStack) return;
  if (!tooCold(block, itemStack.typeId)) {
    const word = e.isFirstEvent === false ? undefined : Crops.advice(block, itemStack.typeId);
    if (word) later(0, () => player.isValid && player.onScreenDisplay.setActionBar(word));
    return;
  }
  e.cancel = true;
  later(0, () => player.isValid && player.onScreenDisplay.setActionBar("The ground is frozen. Nothing grows until spring."));
});

/** Straw, faded grass and frozen ground are still what they were: a tool or a plant turns the block back so it can do its work. */
world.beforeEvents.playerInteractWithBlock.subscribe(({ block, itemStack }) => {
  const id = itemStack?.typeId;
  if (!id || (block.typeId !== W.DRY && block.typeId !== W.FROZEN) || !(W.isPlant(id) || /_hoe$|_shovel$|sapling|propagule|azalea$|bone_meal/.test(id))) return;
  const { x, y, z } = block;
  later(0, () => {
    Frost.unfreeze(x, y, z);
    if (W.typeAt(x, y, z) === W.DRY) W.put(x, y, z, W.perm(W.GRASS));
  });
});

/** Anything built or dug changes what the seasons see there. */
world.afterEvents.playerPlaceBlock.subscribe(({ player, block }) => {
  // A roof closed just now counts at once, for smoke and shelter.
  if (overworld(block.dimension)) W.forget(block.x, block.z);
  Lab.placed(player, block);
  Arms.placed(player, block);
  Fridge.placed(block);
  Heater.placedHeater(block);
  StoneAge.placed(player, block);
  Camp.placed(player, block);
  Base.placed(block);
  if (block.typeId === Survive.CAMPFIRE && overworld(block.dimension)) {
    Survive.forgetFire(block);
    lookAgain(block.x, block.z);
  }
  W.forgetNear(block.x, block.z, 2);
});
world.afterEvents.blockExplode.subscribe(({ block, explodedBlockPermutation }) => (Base.broken(block, explodedBlockPermutation), Ores.blownUp(block, explodedBlockPermutation), Arms.blownUp(block, explodedBlockPermutation), Flint.broken(block)));
world.afterEvents.playerBreakBlock.subscribe(({ player, block, brokenBlockPermutation, itemStackBeforeBreak }) => {
  Ores.mined(player, block, brokenBlockPermutation, itemStackBeforeBreak);
  StoneAge.mined(player, block, brokenBlockPermutation, itemStackBeforeBreak);
  Arms.broken(player, block, brokenBlockPermutation, itemStackBeforeBreak);
  Timber.cut(player, block, brokenBlockPermutation);
  broken(block);
  Flint.broken(block, player, brokenBlockPermutation, itemStackBeforeBreak);
  Ferals.broken(block, brokenBlockPermutation);
  Traps.broken(block, brokenBlockPermutation);
  Base.broken(block, brokenBlockPermutation);
  Fridge.broken(player, block, brokenBlockPermutation);
  const coal = Heater.brokenHeater(block, brokenBlockPermutation);
  if (coal > 0) block.dimension.spawnItem(new ItemStack("minecraft:coal", coal), block.center());
  if (!overworld(block.dimension)) return;
  Gifts.harvest(player, block, brokenBlockPermutation);
  if (brokenBlockPermutation.type.id === Survive.CAMPFIRE) Survive.forgetFire(block);
  W.forgetNear(block.x, block.z, 2);
  if (brokenBlockPermutation.type.id === W.THIN) W.put(block.x, block.y, block.z, W.perm("minecraft:water", { liquid_depth: 0 }));
});

/** Frozen farmland and crops are dug up as what they really are, so they drop what they should. */
world.beforeEvents.playerBreakBlock.subscribe((e) => {
  const { player, block } = e;
  if (e.cancel) return;
  if (StoneAge.tooHard(player, block, e.itemStack)) return void (e.cancel = true);
  if (block.typeId !== W.FIELD && block.typeId !== W.FROZEN_CROP) return;
  e.cancel = true;
  const { x, y, z } = block, creative = player.getGameMode() === "Creative";
  later(0, () => {
    const b = W.block(x, y, z);
    if (!b || !Frost.thawAt(b)) return;
    if (creative) W.clear(x, y, z);
    else W.smash(x, y, z);
    W.forgetNear(x, z, 2);
  });
});

world.afterEvents.itemUse.subscribe(({ source, itemStack }) => Almanac.used(source, itemStack.typeId));
world.afterEvents.itemCompleteUse.subscribe(({ source, itemStack }) => Heat.swallowed(source, itemStack.typeId));
world.afterEvents.entityDie.subscribe(({ deadEntity }) => deadEntity.typeId === "minecraft:player" && Goals.died(deadEntity), { entityTypes: ["minecraft:player"] });
world.afterEvents.playerLeave.subscribe(({ playerId }) => (Goals.left(playerId), Gps.left(playerId), Moon.left(playerId), Wounds.left(playerId)));

world.beforeEvents.entityHurt.subscribe((e) => {
  Flint.hurt(e);
  Horse.hurt(e);
  if (e.damageSource.cause === "fall" && Rocket.safe(e.hurtEntity)) e.cancel = true;
  if (e.damageSource.cause === "fall" && overworld(e.hurtEntity.dimension) && Leaves.cushions(e.hurtEntity)) e.cancel = true;
});

/** Thin ice holds you if you walk. It cracks, then gives way, if you sprint or drop onto it. */
const fell = new Map();
function walkOnIce() {
  for (const p of Engine.players()) {
    const v = p.getVelocity().y, was = fell.get(p.id) ?? 0;
    fell.set(p.id, v);
    if (!p.isOnGround) continue;
    const landed = was < -0.5;
    if (!landed && !(p.isSprinting && system.currentTick % 5 === 0)) continue;
    const { x, y, z } = p.location;
    Ice.crack(Math.floor(x), Math.floor(y - 0.1), Math.floor(z));
  }
}

world.afterEvents.itemUse.subscribe(LeftHand.usedInAir);
world.afterEvents.itemUse.subscribe(({ source, itemStack }) => {
  if (Locks.locked(source, itemStack?.typeId)) return;
  if (itemStack?.typeId === "lf:cookbook") read(source);
  if (itemStack?.typeId === "ls:metal_handbook") readMetals(source);
  Guns.used(source, itemStack);
  Arms.used(source, itemStack);
  Flashlight.used(source, itemStack);
  Phone.used(source, itemStack);
  Gps.used(source, itemStack);
  Lab.used(source, itemStack);
  Backpack.used(source, itemStack);
  Parachute.used(source, itemStack);
  Giants.used(source, itemStack);
  Flint.usedItem(source, itemStack);
  Extras.usedItem(source, itemStack);
  Aircraft.usedItem(source, itemStack);
  Rocket.usedItem(source, itemStack);
  Drive.usedItem(source, itemStack);
  Train.usedItem(source, itemStack);
  Horse.usedItem(source, itemStack);
  if (itemStack?.typeId.startsWith("ls:")) Wounds.used(source, itemStack);
});
