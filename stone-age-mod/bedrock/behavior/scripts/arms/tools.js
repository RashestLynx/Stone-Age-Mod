import { world, system, EntityDamageCause, EquipmentSlot, ItemStack } from "@minecraft/server";
import * as Bombs from "./bombs.js";
import * as Down from "./down.js";
import * as Gear from "./gear.js";
import { add, arrow, draw, free, hand, owns, pay, say, wear } from "./hands.js";

/** What is shot, thrown or pulled and is no gun: crossbow, taser, tranquilizer gun, and grappling hook. */
const MAIN = EquipmentSlot.Mainhand, now = () => system.currentTick;
const next = new Map();
/** Whether somebody has waited long enough, and how long they have to wait now. */
function ready(p, id, wait) {
  const k = p.id + id;
  if (now() < (next.get(k) ?? 0)) return false;
  next.set(k, now() + wait);
  return true;
}
const click = (p) => p.dimension.playSound("random.click", p.location, { volume: 0.6, pitch: 1.4 });

export function start() {
  Bombs.flies("dart", dart);
  Bombs.flies("hook", bite);
  // Nobody breaks a leg at the end of the rope.
  world.beforeEvents.entityHurt.subscribe((e) => {
    if (e.damageSource.cause === "fall" && (ropes.has(e.hurtEntity.id) || now() < (landing.get(e.hurtEntity.id) ?? 0))) e.cancel = true;
  });
}

// ------------------------------------------------------------------ the crossbow

const EMPTY = "ls:tactical_crossbow", LOADED = "ls:tactical_crossbow_full", LOADS = 12, WITH = "ls:with";
/** By player: since when they draw it, and when they used it last. */
const bows = new Map();

/** The same one, loaded or not: what it went through, its enchantments and its sight stay. */
function turn(s, id, arrow) {
  const o = new ItemStack(id), a = s.getComponent("minecraft:durability"), b = o.getComponent("minecraft:durability");
  if (a && b) b.damage = a.damage;
  o.nameTag = s.nameTag;
  o.setLore(s.getLore());
  for (const k of s.getDynamicPropertyIds()) o.setDynamicProperty(k, s.getDynamicProperty(k));
  o.setDynamicProperty(WITH, arrow);
  const from = s.getComponent("minecraft:enchantable")?.getEnchantments() ?? [];
  if (from.length) o.getComponent("minecraft:enchantable")?.addEnchantments(from);
  return o;
}

function load(p, b) {
  if (hand(p)?.typeId !== EMPTY) return void bows.delete(p.id);
  if (now() - b.since < LOADS) return;
  delete b.since;
  const id = arrow(p);
  if (!id || (!free(p) && !draw(p, id, 1))) return;
  // Whoever goes on holding the button does not want to shoot yet.
  b.last = now() + 4;
  p.getComponent("minecraft:equippable").setEquipment(MAIN, turn(hand(p), LOADED, id));
  p.dimension.playSound("crossbow.loading.end", p.location);
  say(p, "Loaded");
}

function loose(p) {
  const b = bows.get(p.id) ?? {}, held = now() - (b.last ?? -99) < 8;
  bows.set(p.id, b);
  b.last = now();
  if (held) return;
  const look = p.getViewDirection(), a = p.dimension.spawnEntity(hand(p).getDynamicProperty(WITH) ?? "minecraft:arrow", add(p.getHeadLocation(), look, 1)), fly = a.getComponent("minecraft:projectile");
  fly.owner = p;
  fly.shoot({ x: look.x * 4.6, y: look.y * 4.6, z: look.z * 4.6 });
  p.dimension.playSound("crossbow.shoot", p.location);
  p.playAnimation("animation.ls.gun.fired_light", { controller: "ls.shot", blendOutTime: 0 });
  p.getComponent("minecraft:equippable").setEquipment(MAIN, turn(hand(p), EMPTY));
  wear(p, 1);
}

export function held(p, item) {
  if (item?.typeId !== EMPTY) return;
  if (!arrow(p)) return click(p), say(p, "§cNeeds an Arrow");
  bows.set(p.id, { since: now() });
  p.dimension.playSound("crossbow.loading.start", p.location);
}

export function letGo(p) {
  const b = bows.get(p?.id);
  if (b) delete b.since;
}

// ------------------------------------------------------------------ the taser

const RANGE = 8;
function tase(p) {
  if (!Gear.power(p, MAIN)) return click(p), say(p, "§cThe battery is empty. A new one from your pockets goes in by itself");
  Gear.drain(p, MAIN, 1);
  const dim = p.dimension, eye = p.getHeadLocation(), look = p.getViewDirection();
  const stop = Bombs.wall(dim, eye, add(eye, look, RANGE)), far = stop ? Math.hypot(stop.x - eye.x, stop.y - eye.y, stop.z - eye.z) : RANGE;
  const hit = dim.getEntitiesFromRay(eye, look, { maxDistance: Math.max(0.1, far) }).filter((h) => h.entity.id !== p.id && h.distance <= far && h.entity.getComponent("minecraft:health") && !Bombs.isOurs(h.entity) && Bombs.mayHurt(p, h.entity)).sort((a, b) => a.distance - b.distance)[0];
  dim.playSound("firework.blast", eye, { volume: 0.8, pitch: 1.8 });
  for (let d = 0.8, n = hit?.distance ?? far; d < n; d += 0.4) {
    try {
      Down.sparkAt(dim, { ...add(eye, look, d), y: eye.y + look.y * d - 0.2 });
    } catch (e) {
      // Outside the loaded world.
    }
  }
  if (hit) shock(p, hit.entity);
}

export function shock(p, e) {
  if (Down.big(e)) return say(p, "Too big for that"), false;
  if (!Down.can(e) || Gear.shield(e, p.location)) return false;
  e.applyDamage(1, { cause: EntityDamageCause.entityAttack, damagingEntity: p });
  if (!e.isValid || !Down.drop(e, false)) return false;
  e.dimension.playSound("beacon.power", e.location, { volume: 0.7, pitch: 2 });
  return true;
}

// ------------------------------------------------------------------ the dart

function dart(p, dim, at, e) {
  dim.playSound("random.bowhit", at, { volume: 0.6, pitch: 1.8 });
  if (!e?.isValid || !e.getComponent("minecraft:health") || Bombs.isOurs(e) || !Bombs.mayHurt(p, e)) return;
  if (Down.isPlayer(e)) {
    if (free(e) || Gear.shield(e, p.isValid ? p.location : at)) return;
    e.addEffect("nausea", 160);
    e.addEffect("slowness", 160, { amplifier: 2 });
    e.addEffect("weakness", 160);
  } else if (!Down.drop(e, true) && Down.big(e) && p.isValid) say(p, "Too big for that");
}

// ------------------------------------------------------------------ the hook

const ROPE = 40, SPEED = 1.05, THERE = 1.5, HOOK = "ls:grappling_hook";
/** Who is being pulled where: player id -> { p, e, to, since }. e: the claw in the wall. */
const ropes = new Map(), landing = new Map();
const holdsHook = (p) => [MAIN, EquipmentSlot.Offhand].some((s) => p.getComponent("minecraft:equippable")?.getEquipment(s)?.typeId === HOOK);

function bite(p, dim, at, e) {
  if (e || !p.isValid || p.dimension.id !== dim.id || ropes.has(p.id) || !holdsHook(p)) return;
  const l = p.location;
  if (Math.hypot(at.x - l.x, at.y - l.y, at.z - l.z) > ROPE + 4) return;
  const claw = Bombs.keep(dim.spawnEntity("ls:stuck_hook", at));
  try {
    claw.getComponent("minecraft:leashable").leashTo(p);
  } catch (x) {
    // Then it pulls without being seen.
  }
  dim.playSound("place.chain", at, { volume: 1.5, pitch: 0.9 });
  ropes.set(p.id, { p, e: claw, to: { ...at }, since: now(), near: 99 });
  if (hand(p)?.typeId === HOOK) wear(p, 1);
}

function release(r, hop) {
  ropes.delete(r.p.id);
  if (r.e.isValid) {
    // Not untied first: that would leave a lead lying there.
    r.e.remove();
  }
  if (!r.p.isValid) return;
  landing.set(r.p.id, now() + 60);
  const look = r.p.getViewDirection(), n = Math.hypot(look.x, look.z) || 1;
  if (hop) r.p.applyKnockback({ x: (look.x / n) * 0.45, z: (look.z / n) * 0.45 }, 0.55);
}

function pull(r) {
  const { p, to } = r;
  if (!p.isValid || !r.e.isValid || p.dimension.id !== r.e.dimension.id || !p.getComponent("minecraft:health")?.currentValue) return release(r, false);
  const l = p.location, d = { x: to.x - l.x, y: to.y - l.y - 0.9, z: to.z - l.z }, far = Math.hypot(d.x, d.y, d.z);
  if (far < THERE) return release(r, !p.isSneaking);
  if (p.isSneaking || now() - r.since > 100 || !holdsHook(p)) return release(r, false);
  // Up against the edge of a roof: over it.
  if (now() - r.since > 12 && far > r.near - 0.05 && far < 3 && d.y < 1) return release(r, true);
  r.near = far;
  const v = Math.min(SPEED, 0.25 + far * 0.25) / far;
  p.applyKnockback({ x: d.x * v, z: d.z * v }, d.y * v + 0.08);
}

// ------------------------------------------------------------------

export function used(p, item) {
  const id = item?.typeId;
  if (id === LOADED) loose(p);
  else if (id === "ls:taser") ready(p, id, 60) && tase(p);
  else if (id === "ls:ammo_box" || id === "ls:quiver") ready(p, id, 10) && Gear.open(p);
  else if (id === "ls:tranquilizer_gun") {
    if (!ready(p, id, 40)) return;
    if (!free(p) && !draw(p, "ls:tranquilizer_dart", 1)) return next.set(p.id + id, now() + 10), click(p), say(p, "§cNeeds a Tranquilizer Dart");
    Bombs.send(p, "ls:thrown_dart", "dart", 3);
    p.dimension.playSound("wind_charge.throw", p.location, { volume: 0.7, pitch: 1.7 });
    wear(p, 1);
  } else if (id === HOOK) {
    if (!ready(p, id, 8)) return;
    const r = ropes.get(p.id);
    if (r) return release(r, false);
    Bombs.send(p, "ls:thrown_hook", "hook", 3);
    p.dimension.playSound("random.bow", p.location, { pitch: 0.5 });
  }
}

export function tick() {
  for (const p of world.getPlayers()) {
    const b = bows.get(p.id);
    if (b?.since !== undefined) load(p, b);
  }
  for (const r of [...ropes.values()]) pull(r);
}
