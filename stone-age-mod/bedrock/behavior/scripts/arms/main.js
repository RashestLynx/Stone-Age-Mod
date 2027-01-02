import { world, system, EntityDamageCause, ItemStack } from "@minecraft/server";
import { later } from "../later.js";
import { pose, letGo as gunLetGo } from "../guns/main.js";
import * as W from "../world.js";
import * as Timber from "../timber.js";
import * as Bombs from "./bombs.js";
import * as Bags from "./bags.js";
import * as Missile from "./missile.js";
import * as Traps from "./traps.js";
import * as Snares from "./snares.js";
import * as Turret from "./turret.js";
import * as Tools from "./tools.js";
import * as Down from "./down.js";
import * as Gear from "./gear.js";
import * as Worn from "./worn.js";
import { add, arrow, free, hand, pay, say, take, wear } from "./hands.js";

/** Everything that is not a gun: what is swung, thrown, launched, laid or carried. */
const ARMS = { "ls:rocket_launcher": true, "ls:grenade_launcher": true, "ls:flamethrower": true, "ls:chainsaw": true, "ls:tactical_crossbow_full": true, "ls:tranquilizer_gun": true, "ls:taser": false };
/** By player: until when they have to wait with what, since when they hold something on, and how their arms are. */
const hands = new Map();
const of = (p) => hands.get(p.id) ?? hands.set(p.id, { next: {} }).get(p.id);

export function register(blocks) {
  Traps.register(blocks);
  Snares.register(blocks);
  Turret.register(blocks);
}

export function start() {
  Bombs.start();
  Tools.start();
  Gear.start();
  Down.start();
  Down.onFall((p) => {
    letGo(p);
    gunLetGo(p);
  });
}

export function used(p, item) {
  const id = item?.typeId, h = of(p), now = system.currentTick;
  if (Down.is(p)) return;
  // Crouching puts it on instead of opening it or setting it down.
  if (p.isSneaking && Worn.wearable(id)) {
    if (now < (h.next.wear ?? 0)) return;
    h.next.wear = now + 8;
    return void Gear.putOn(p);
  }
  if (Bags.used(p, item)) return;
  Tools.used(p, item);
  if (Bombs.isThrown(id)) {
    if (Snares.busy(p)) return;
    if (now < (h.next[id] ?? 0)) return;
    h.next[id] = now + 8;
    Bombs.toss(p, id);
    return pay(p, id);
  }
  if (id === "ls:rocket_launcher" || id === "ls:grenade_launcher") {
    if (now < (h.next[id] ?? 0)) return;
    const rocket = id === "ls:rocket_launcher", ammo = rocket ? "ls:launcher_rocket" : "ls:hand_grenade";
    if (!free(p) && !take(p, ammo, 1)) {
      h.next[id] = now + 10;
      p.dimension.playSound("random.click", p.location, { volume: 0.6, pitch: 1.4 });
      return say(p, `§cNeeds a ${rocket ? "Launcher Rocket" : "Hand Grenade"}`);
    }
    h.next[id] = now + (rocket ? 50 : 30);
    Bombs.launch(p, rocket);
    p.playAnimation("animation.ls.gun.fired_heavy", { controller: "ls.shot", blendOutTime: 0 });
    return wear(p, 1);
  }
  if (id === "ls:detonator" && now >= (h.next[id] ?? 0)) {
    h.next[id] = now + 10;
    p.dimension.playSound("random.click", p.location, { volume: 0.8, pitch: 1.4 });
    if (!Traps.press(p)) say(p, "None of your Remote Bombs are in reach.");
  }
  if (id === "ls:nuclear_missile" && now >= (h.next[id] ?? 0)) {
    h.next[id] = now + 20;
    if (Missile.launch(p)) pay(p, id);
  }
}

export function held(p, item) {
  if (Down.is(p)) return;
  Tools.held(p, item);
  if (item?.typeId !== "ls:flamethrower" && item?.typeId !== "ls:compound_bow") return;
  Object.assign(of(p), { on: item.typeId, since: system.currentTick });
}

export function letGo(p) {
  Tools.letGo(p);
  const h = hands.get(p?.id);
  if (!h?.on) return;
  const id = h.on, long = system.currentTick - h.since;
  delete h.on;
  if (id === "ls:compound_bow" && hand(p)?.typeId === id) shoot(p, long);
}

/** The arrow is half as fast again as a bow's, and goes where it is aimed. */
function shoot(p, ticks) {
  const t = ticks / 20, power = Math.min(1, (t * t + t * 2) / 3);
  if (power < 0.1) return;
  const id = arrow(p);
  if (!id || (!free(p) && !take(p, id))) return say(p, "§cNeeds an Arrow");
  const look = p.getViewDirection(), a = p.dimension.spawnEntity(id, add(p.getHeadLocation(), look, 1)), fly = a.getComponent("minecraft:projectile");
  fly.owner = p;
  fly.shoot({ x: look.x * power * 4.5, y: look.y * power * 4.5, z: look.z * power * 4.5 });
  p.dimension.playSound("random.bow", p.location, { pitch: 1.3 });
  wear(p, 1);
}

const REACH = 9;
function spray(p, h) {
  const t = system.currentTick - h.since;
  if (hand(p)?.typeId !== h.on) return void delete h.on;
  if (t % 40 === 1 && !free(p) && !take(p, "minecraft:blaze_powder", 1)) {
    delete h.on;
    return say(p, "§cNeeds Blaze Powder");
  }
  if (t && t % 20 === 0) wear(p, 1);
  const dim = p.dimension, eye = p.getHeadLocation(), look = p.getViewDirection();
  const wall = dim.getBlockFromRay(eye, look, { maxDistance: REACH, includePassableBlocks: false, includeLiquidBlocks: true });
  const stop = wall && add(wall.block.location, wall.faceLocation, 1), far = stop ? Math.hypot(stop.x - eye.x, stop.y - eye.y, stop.z - eye.z) : REACH;
  if (t % 2 === 0) for (let i = 0; i < 7; i++) {
    const d = 1.2 + Math.random() * Math.max(0, far - 1.2), wide = d * 0.07, at = add(eye, look, d);
    try {
      dim.spawnParticle(Math.random() < 0.15 ? "minecraft:basic_smoke_particle" : "minecraft:basic_flame_particle", { x: at.x + (Math.random() * 2 - 1) * wide, y: at.y - 0.3 / d + (Math.random() * 2 - 1) * wide, z: at.z + (Math.random() * 2 - 1) * wide });
    } catch (e) {
      // Outside the loaded world.
    }
  }
  if (t % 4 === 0) dim.playSound("mob.blaze.shoot", p.location, { volume: 0.4, pitch: 0.7 });
  if (p.isInWater) return;
  if (t % 10 === 0) for (const e of dim.getEntities({ location: eye, maxDistance: far + 1.5 })) {
    if (e.id === p.id || !e.getComponent("minecraft:health") || !Bombs.mayHurt(p, e) || Bombs.isOurs(e)) continue;
    const l = e.location, m = e.getHeadLocation(), v = { x: l.x - eye.x, y: (l.y + m.y) / 2 - eye.y, z: l.z - eye.z }, n = Math.hypot(v.x, v.y, v.z) || 1;
    if ((v.x * look.x + v.y * look.y + v.z * look.z) / n < (n < 2.5 ? 0.75 : 0.93)) continue;
    e.setOnFire(6, true);
    e.applyDamage(2, { cause: EntityDamageCause.fire, damagingEntity: p });
  }
  if (wall && t % 6 === 5) Bombs.light(wall.block[{ Up: "above", Down: "below", North: "north", South: "south", East: "east", West: "west" }[wall.face]]?.());
}

/** Every tick. */
export function tick() {
  for (const p of world.getPlayers()) {
    const id = hand(p)?.typeId, h = of(p);
    if (h.on === "ls:flamethrower") spray(p, h);
    if (id in ARMS) {
      if (h.arms?.type !== id) h.arms = { type: id, kind: { two: ARMS[id] }, has: {} };
      pose(p, h.arms);
    } else delete h.arms;
  }
  Bombs.tick();
  Down.tick();
  Tools.tick();
  Gear.tick();
  Turret.tick();
  Missile.tick();
  Bags.tick();
}

/** The hammer throws back everything around the one it hits. */
export function struck(p, target) {
  if (Bags.struck(p, target)) return;
  if (p?.typeId !== "minecraft:player" || !target?.isValid || hand(p)?.typeId !== "ls:war_hammer") return;
  const h = of(p), from = p.location, at = target.location;
  if (system.currentTick < (h.swing ?? 0)) return;
  h.swing = system.currentTick + 20;
  for (const e of p.dimension.getEntities({ location: at, maxDistance: 3.5 })) {
    if (e.id === p.id || !e.getComponent("minecraft:health") || Bombs.isOurs(e) || !Bombs.mayHurt(p, e)) continue;
    const x = e.location.x - from.x, z = e.location.z - from.z, n = Math.hypot(x, z) || 1, power = e.id === target.id ? 1.6 : 1.2;
    try {
      e.applyKnockback({ x: (x / n) * power, z: (z / n) * power }, 0.4);
    } catch (x) {
      // Not everything can be pushed.
    }
  }
  p.dimension.playSound("mace.smash_ground", at, { volume: 0.8 });
}

/** One cut of the chainsaw, and the whole tree is down. Who sneaks only takes the one log. A tree cut at its foot falls over by itself. */
export function broken(p, block, was, tool) {
  if (tool?.typeId !== "ls:chainsaw" || !W.isLog(was.type.id) || p.isSneaking || Timber.falls(block, was)) return;
  const dim = block.dimension, from = block.location, seen = new Set([`${from.x},${from.y},${from.z}`]), next = [from], logs = [];
  let grown = false;
  while (next.length && logs.length < 300) {
    const at = next.shift();
    for (let y = 0; y <= 1; y++) for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) {
      const q = { x: at.x + x, y: at.y + y, z: at.z + z }, k = `${q.x},${q.y},${q.z}`;
      if (seen.has(k)) continue;
      seen.add(k);
      const b = dim.getBlock(q);
      if (!b) continue;
      if (W.isLeaf(b.typeId) && !b.permutation.getState("persistent_bit")) grown = true;
      if (W.isLog(b.typeId)) logs.push(q), next.push(q);
    }
  }
  // Nothing grows on it, so somebody built it.
  if (!grown) return;
  let n = 0;
  const take = (q) => {
    const b = dim.getBlock(q);
    if (!b || b.isAir) return;
    const id = b.typeId;
    b.setType("minecraft:air");
    if (!free(p)) dim.spawnItem(new ItemStack(id), { x: q.x + 0.5, y: q.y + 0.5, z: q.z + 0.5 });
    n++;
  };
  // A big trunk is cut through at once, and falls with all its leaves.
  logs.filter((q) => q.y === from.y).forEach(take);
  if (Timber.falls(block, was)) Timber.cut(p, block, was);
  else logs.forEach(take);
  dim.playSound("block.stonecutter.use", block.center(), { pitch: 0.7 });
  if (n) later(1, () => p.isValid && hand(p)?.typeId === "ls:chainsaw" && wear(p, n));
}

export function placed(p, block) {
  Traps.placed(p, block);
  Turret.placed(p, block);
}
export const blownUp = Traps.blownUp;
export const isDown = Down.is;
