import { world, system, BlockVolume, ItemStack, EquipmentSlot } from "@minecraft/server";
import { F, T, say, tell, free, held, setHeld, use, give, wear, stack, drop, pack, unpack, nameOf } from "./store.js";
import { PEBBLE, take } from "../arms/hands.js";
import { SPEARS } from "./places.js";
import { SPEAR_DAMAGE } from "./words.js";

/** Things for the hand: spears to throw, slings, strong bows, bandages, the pan, the glider and the prospecting pick. */

// ---------------------------------------------------------------- throwing

const look = (p, speed) => {
  const v = p.getViewDirection();
  return { x: v.x * speed, y: v.y * speed, z: v.z * speed };
};
function hurl(p, type, speed, spread) {
  const h = p.getHeadLocation(), v = p.getViewDirection(), e = p.dimension.spawnEntity(type, { x: h.x + v.x, y: h.y + v.y - 0.1, z: h.z + v.z }), fly = e.getComponent("minecraft:projectile");
  fly.owner = p;
  fly.shoot(look(p, speed), { uncertainty: spread });
  return e;
}
const KIND = "flintfall:kind", ITEM = "flintfall:item", HURTS = "flintfall:hurts", since = new Map(), stuck = new Set();
export function started(p, item) {
  if (/_spear$|:sling$/.test(item?.typeId ?? "")) since.set(p.id, system.currentTick);
}
/** Let go of what was held back. */
export function released(p, item) {
  const id = item?.typeId, t = since.get(p.id), h = held(p);
  since.delete(p.id);
  if (t === undefined || h?.typeId !== id) return;
  const n = system.currentTick - t;
  if (SPEARS.includes(id)) return n >= 10 ? void spear(p, h) : undefined;
  if (id !== "flintfall:sling" || n < 8) return;
  if (!free(p) && !take(p, PEBBLE)) return say(p, "no_stones");
  const far = Math.min(25, n), e = hurl(p, "flintfall:sling_stone", 0.7 + far * 0.05, 1.5);
  e.setDynamicProperty(HURTS, 2 + far / 10);
  if (!free(p)) e.setDynamicProperty(ITEM, JSON.stringify({ i: PEBBLE, n: 1 }));
  wear(p);
  p.dimension.playSound("random.bow", p.location, { volume: 0.7, pitch: 0.6 });
}
function spear(p, h) {
  const d = h.getComponent("minecraft:durability");
  if (!free(p)) d.damage = Math.min(d.maxDurability, d.damage + 2);
  if (d.damage >= d.maxDurability) {
    setHeld(p, undefined);
    return void p.playSound("random.break");
  }
  const e = hurl(p, "flintfall:spear", 1.8, 1);
  e.setProperty(KIND, SPEARS.indexOf(h.typeId));
  e.setDynamicProperty(HURTS, SPEAR_DAMAGE[h.typeId.slice(10)] ?? 4);
  if (!free(p)) {
    e.setDynamicProperty(ITEM, JSON.stringify({ ...pack(h), n: 1 }));
    use(p);
  }
  p.dimension.playSound("item.trident.throw", p.location, { volume: 0.7, pitch: 1.2 });
  return e;
}
const leave = (e, at) => {
  const o = e.isValid && e.getDynamicProperty(ITEM);
  if (o) drop(e.dimension, at, unpack(JSON.parse(o)));
  if (e.isValid) e.remove();
};
const OURS = /^flintfall:(spear|sling_stone)$/;
export function struck({ projectile: e, source, location, dimension, getEntityHit }, target) {
  if (!e?.isValid || !OURS.test(e.typeId)) return;
  const n = e.getDynamicProperty(HURTS) ?? 2;
  if (target?.isValid) try { target.applyDamage(n, { cause: "projectile", damagingEntity: source?.isValid ? source : undefined, damagingProjectile: e }); } catch (x) { target.applyDamage(n); }
  leave(e, location);
}
export function landed({ projectile: e, location }) {
  if (!e?.isValid || !OURS.test(e.typeId)) return;
  if (e.typeId === "flintfall:sling_stone") return leave(e, location);
  stuck.add(e.id);
}
/** A thrown spear is picked up by walking to it. */
export const loaded = (e) => e.typeId === "flintfall:spear" && stuck.add(e.id);
function spears(players) {
  for (const id of stuck) {
    const e = world.getEntity(id);
    if (!e?.isValid) {
      stuck.delete(id);
      continue;
    }
    const v = e.getVelocity(), by = Math.hypot(v.x, v.y, v.z) < 0.05 && players.find((p) => p.dimension.id === e.dimension.id && Math.hypot(p.location.x - e.location.x, p.location.y + 0.8 - e.location.y, p.location.z - e.location.z) < 1.8);
    if (!by) continue;
    const o = e.getDynamicProperty(ITEM);
    stuck.delete(id);
    e.remove();
    if (!o) continue;
    give(by, unpack(JSON.parse(o)));
    by.playSound("random.pop", { volume: 0.4, pitch: 1.5 });
  }
}

/** A stronger bow sends its arrow off faster. */
const PULL = { "flintfall:longbow": 1.2, "flintfall:recurve_bow": 1.4 };
export function shot(e) {
  if (!/arrow$/.test(e.typeId)) return;
  const by = e.getComponent("minecraft:projectile")?.owner, pull = by?.typeId === "minecraft:player" && PULL[held(by)?.typeId];
  if (!pull) return;
  const v = e.getVelocity();
  e.applyImpulse({ x: v.x * (pull - 1), y: v.y * (pull - 1), z: v.z * (pull - 1) });
}

// ---------------------------------------------------------------- healing, panning

const HEALS = { "flintfall:herb_poultice": 3, "flintfall:linen_bandage": 6, "flintfall:strong_bandage": 12 };
function heal(p, id) {
  const h = p.getComponent("minecraft:health");
  if (!h || h.currentValue >= h.effectiveMax) return;
  h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + HEALS[id]));
  p.addEffect("regeneration", 120, { amplifier: 0 });
  p.dimension.playSound("dig.cloth", p.location);
  use(p);
}

const LOAD = "flintfall:pans", FINDS = [[160, "loose_stone"], [330, "copper_nugget"], [440, "minecraft:flint"], [480, "minecraft:clay_ball"], [515, "zinc_nugget"], [545, "tin_nugget"], [560, "bismuth_nugget"], [575, "silver_nugget"], [590, "minecraft:gold_nugget"], [612, "rusty_gear"], [622, "minecraft:lapis_lazuli"], [626, "chrono_gear"]];
export const sift = (n = Math.floor(Math.random() * 1000)) => FINDS.find(([to]) => n < to)?.[1];
const load = (h) => h?.getDynamicProperty(LOAD) ?? 0;
const fill = (p, h, n) => {
  h.setDynamicProperty(LOAD, n || undefined);
  h.setLore([`§r§7${T("pan_load", n)}`]);
  setHeld(p, h);
};
const LOOSE = /^minecraft:(sand|red_sand|gravel|suspicious_sand|suspicious_gravel)$/;
function pan(p) {
  const h = held(p), n = load(h);
  if (h?.typeId !== "flintfall:wooden_pan") return;
  if (!n || !p.isInWater) return say(p, n ? "pan_wet" : "pan_fill");
  fill(p, h, n - 1);
  const o = sift();
  p.dimension.playSound("random.splash", p.location, { volume: 0.4, pitch: 1.5 });
  if (!o) return;
  give(p, stack(o));
  p.playSound("random.pop", { volume: 0.6, pitch: 1.2 });
}
/** Something held for a while is done. */
export function done(p, item) {
  if (HEALS[item?.typeId]) heal(p, item.typeId);
  else if (item?.typeId === "flintfall:wooden_pan") pan(p);
}

// ---------------------------------------------------------------- the prospecting pick

const NAMED = /^(ls|minecraft|flintfall):(?:deepslate_|lit_deepslate_|lit_)?(\w+_ore|ancient_debris)$/, rest = new Map();
export function survey(dim, { x, y, z }) {
  const n = new Map(), low = Math.max(dim.heightRange.min, y - 10), high = Math.min(dim.heightRange.max - 1, y + 10);
  for (let b = low; b <= high; b++)
    for (let a = x - 10; a <= x + 10; a++)
      for (let c = z - 10; c <= z + 10; c++) {
        const k = NAMED.exec(dim.getBlock({ x: a, y: b, z: c })?.typeId ?? "");
        if (k) n.set(k[2], (n.get(k[2]) ?? 0) + 1);
      }
  if (!n.size) return T("no_ore");
  return T("survey", [...n].sort((a, b) => b[1] - a[1]).slice(0, 6).map(([k, v]) => `${nameOf(k)} (${T(v > 25 ? "much" : v > 8 ? "some" : "little")})`).join(", "));
}

const STONE = ["minecraft:is_pickaxe_item_destructible", "stone", "metal"];
/** Before the game does anything with a click. */
export function used({ player: p, block, itemStack, isFirstEvent }) {
  const id = itemStack?.typeId ?? "", dim = block.dimension, pos = block.location;
  if (/_prospecting_pick$/.test(id) && STONE.some((t) => block.hasTag(t))) {
    if (isFirstEvent === false || system.currentTick - (rest.get(p.id) ?? -99) < 30) return true;
    rest.set(p.id, system.currentTick);
    system.run(() => {
      if (!p.isValid || held(p)?.typeId !== id) return;
      p.sendMessage(survey(dim, pos));
      wear(p);
      dim.playSound("hit.netherite", pos, { pitch: 1.4 });
    });
    return true;
  }
  if (id === "flintfall:wooden_pan" && LOOSE.test(block.typeId) && !load(itemStack)) {
    if (isFirstEvent !== false) system.run(() => {
      const b = dim.getBlock(pos), h = p.isValid && held(p);
      if (h?.typeId !== id || load(h) || !LOOSE.test(b?.typeId)) return;
      dim.playSound(/gravel/.test(b.typeId) ? "dig.gravel" : "dig.sand", pos);
      b.setType("minecraft:air");
      fill(p, h, 8);
      say(p, "pan_wet");
    });
    return true;
  }
  return false;
}

// ---------------------------------------------------------------- the glider

/** Hold it while falling to glide. */
const slow = new Set();
function glide(p, tick) {
  const eq = p.getComponent("minecraft:equippable"), slot = [EquipmentSlot.Mainhand, EquipmentSlot.Offhand].find((s) => eq?.getEquipment(s)?.typeId === "flintfall:glider"), v = slot && p.getVelocity();
  const flies = slot && !p.isOnGround && !p.isInWater && !p.isFlying && !p.isGliding && !p.getComponent("minecraft:riding") && (v.y < -0.1 || slow.has(p.id));
  if (!flies) return void (slow.delete(p.id) && p.removeEffect("slow_falling"));
  if (!slow.has(p.id) || tick % 20 === 0) p.addEffect("slow_falling", 30, { showParticles: false });
  slow.add(p.id);
  const l = p.getViewDirection(), dive = Math.max(0, -l.y), push = 0.045 + dive * 0.05;
  try { p.applyImpulse({ x: (v.x * -0.08 + l.x * push) * 0.6, y: dive > 0.3 ? -dive * 0.05 : 0, z: (v.z * -0.08 + l.z * push) * 0.6 }); } catch (e) {}
  if (tick % 20 || free(p)) return;
  const s = eq.getEquipment(slot), d = s.getComponent("minecraft:durability");
  if (d.damage + 1 >= d.maxDurability) eq.setEquipment(slot, undefined);
  else {
    d.damage++;
    eq.setEquipment(slot, s);
  }
}
export function tick() {
  const t = system.currentTick, players = world.getAllPlayers().filter((p) => p.isValid);
  for (const p of players) glide(p, t);
  if (stuck.size && t % 4 === 0) spears(players);
}

/** Fat animals leave fat. */
export function died(e, by) {
  if (!/^minecraft:(cow|pig|sheep)$/.test(e.typeId) || e.hasComponent("minecraft:is_baby") || by?.damagingEntity?.typeId !== "minecraft:player") return;
  drop(e.dimension, e.location, stack("fat", 1 + Math.floor(Math.random() * 2)));
}

// ---------------------------------------------------------------- lights

const LIGHT = /^flintfall:(brass_chandelier|antler_chandelier|candle_sconce|glass_lamp)$/, BACK = { north: [0, 0, 1], south: [0, 0, -1], east: [-1, 0, 0], west: [1, 0, 0] };
/** What a lamp hangs on or stands on. */
function holds(b) {
  const [x, y, z] = /chandelier/.test(b.typeId) ? [0, 1, 0] : /sconce/.test(b.typeId) ? BACK[b.permutation.getState("minecraft:cardinal_direction")] ?? BACK.north : [0, -1, 0], o = b.offset({ x, y, z });
  return !o || !(o.isAir || o.isLiquid);
}
export function check(block) {
  if (LIGHT.test(block?.typeId) && !holds(block)) block.dimension.runCommand(`setblock ${block.x} ${block.y} ${block.z} air destroy`);
}
export function around(block) {
  for (const [x, y, z] of [[0, 1, 0], [0, -1, 0], [1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1]]) try { check(block.offset({ x, y, z })); } catch (e) {}
}

// ---------------------------------------------------------------- shields

const raised = new Set(), HANDS = [EquipmentSlot.Offhand, EquipmentSlot.Mainhand], SHIELD = /^flintfall:\w+_shield$/;
export const raise = (p, item) => SHIELD.test(item?.typeId ?? "") && raised.add(p.id);
export const lower = (p) => raised.delete(p.id);
/** Before somebody is hurt: a shield held up or crouched behind stops what comes from the front, as the game's own does. */
export function guards(e) {
  const p = e.hurtEntity, from = e.damageSource.damagingProjectile ?? e.damageSource.damagingEntity;
  if (p.typeId !== "minecraft:player" || !from?.isValid || !(p.isSneaking || raised.has(p.id)) || !/^(entityAttack|projectile|entityExplosion|ramAttack|sonicBoom)$/.test(e.damageSource.cause)) return false;
  const eq = p.getComponent("minecraft:equippable"), slot = HANDS.find((s) => SHIELD.test(eq?.getEquipment(s)?.typeId ?? "")), v = p.getViewDirection();
  if (!slot || v.x * (from.location.x - p.location.x) + v.z * (from.location.z - p.location.z) <= 0) return false;
  const n = e.damage;
  e.cancel = true;
  system.run(() => {
    if (!p.isValid) return;
    const s = eq.getEquipment(slot), d = s?.getComponent("minecraft:durability");
    p.dimension.playSound("item.shield.block", p.location);
    if (!d || !SHIELD.test(s.typeId) || n < 3 || free(p)) return;
    if (d.damage + 1 + Math.floor(n) >= d.maxDurability) {
      eq.setEquipment(slot, undefined);
      return void p.playSound("random.break");
    }
    d.damage += 1 + Math.floor(n);
    eq.setEquipment(slot, s);
  });
  return true;
}
