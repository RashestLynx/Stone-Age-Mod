import { world, system, EquipmentSlot } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { NAMES } from "../guns/table.js";
import { AMMO, ARROWS, BOX, PEBBLE, content, draw, free, giveOut, hand, owns, say, write } from "./hands.js";

/** What one wears or holds up against bullets, what runs on a battery, and the Ammo Box. */
const VEST = "ls:bulletproof_vest", HELMET = "ls:combat_helmet", SHIELD = "ls:riot_shield", GOGGLES = "ls:night_vision_goggles", BATTERY = "ls:battery";
const equips = (e) => {
  try {
    return e.getComponent("minecraft:equippable");
  } catch (x) {
    return undefined;
  }
};

/** What is left of a bullet. */
export function bullet(e, damage) {
  const q = equips(e);
  if (!q) return damage;
  return damage * (1 - (q.getEquipment(EquipmentSlot.Chest)?.typeId === VEST ? 0.6 : 0) - (q.getEquipment(EquipmentSlot.Head)?.typeId === HELMET ? 0.2 : 0));
}

/** The hand with the shield, if it is held up against what comes from there. */
export function shield(e, from) {
  if (e.typeId !== "minecraft:player" || !e.isSneaking || !from) return undefined;
  const q = equips(e), slot = [EquipmentSlot.Mainhand, EquipmentSlot.Offhand].find((s) => q?.getEquipment(s)?.typeId === SHIELD);
  if (!slot) return undefined;
  const l = e.location, v = e.getViewDirection(), x = from.x - l.x, z = from.z - l.z, n = (Math.hypot(x, z) || 1) * (Math.hypot(v.x, v.z) || 1);
  return (x * v.x + z * v.z) / n > 0.3 ? slot : undefined;
}

function dent(p, slot, n) {
  const q = equips(p), s = q?.getEquipment(slot), d = s?.getComponent("minecraft:durability");
  if (s?.typeId !== SHIELD) return;
  p.dimension.playSound("item.shield.block", p.location);
  if (free(p)) return;
  if (d.damage + n >= d.maxDurability) {
    q.setEquipment(slot, undefined);
    return void p.dimension.playSound("random.break", p.location);
  }
  d.damage += n;
  q.setEquipment(slot, s);
}

export function start() {
  world.beforeEvents.entityHurt.subscribe((e) => {
    const by = e.damageSource.damagingProjectile ?? e.damageSource.damagingEntity;
    if (!by?.isValid || by.id === e.hurtEntity.id) return;
    const slot = shield(e.hurtEntity, (e.damageSource.damagingEntity?.isValid ? e.damageSource.damagingEntity : by).location);
    if (!slot) return;
    e.cancel = true;
    const p = e.hurtEntity, n = Math.max(1, Math.round(e.damage));
    system.run(() => p.isValid && dent(p, slot, n));
  });
}

/** Whether a thing has any battery left, or finds a new one in the pockets. It comes back as it is then. */
export function power(p, slot) {
  const q = equips(p), s = q?.getEquipment(slot), d = s?.getComponent("minecraft:durability");
  if (!d) return undefined;
  if (d.damage < d.maxDurability || free(p)) return s;
  if (!owns(p, BATTERY) || !draw(p, BATTERY, 1)) return undefined;
  d.damage = 0;
  q.setEquipment(slot, s);
  p.dimension.playSound("random.click", p.location, { volume: 0.6, pitch: 1.6 });
  return s;
}

export function drain(p, slot, n) {
  const q = equips(p), s = q?.getEquipment(slot), d = s?.getComponent("minecraft:durability");
  if (!d || free(p)) return;
  d.damage = Math.min(d.maxDurability, d.damage + n);
  s.setLore([`§r§7Battery ${Math.round(100 - (100 * d.damage) / d.maxDurability)}%`]);
  q.setEquipment(slot, s);
}

/** Players whose goggles are on, and since when. They come on by themselves when it gets dark, and only then use the battery. */
const seeing = new Map();
export function tick() {
  const t = system.currentTick;
  if (t % 10) return;
  for (const p of world.getPlayers()) {
    const on = seeing.get(p.id), eye = p.getHeadLocation();
    let light = 15;
    try {
      const sky = p.dimension.getSkyLightLevel(eye), hour = world.getTimeOfDay() % 24000, night = hour > 13000 && hour < 23000;
      light = p.dimension.id === "minecraft:overworld" && sky > 7 && !night ? 15 : Math.max(p.dimension.getLightLevel(eye) - (night && p.dimension.getLightLevel(eye) <= sky ? 11 : 0), 0);
    } catch (x) {
      // Up above the world it is bright.
    }
    const wears = equips(p)?.getEquipment(EquipmentSlot.Head)?.typeId === GOGGLES;
    if (wears && light <= (on ? 9 : 7) && power(p, EquipmentSlot.Head)) {
      p.addEffect("night_vision", 300, { showParticles: false });
      if (on === undefined) seeing.set(p.id, t);
      else if ((t - on) % 100 === 0) drain(p, EquipmentSlot.Head, 5);
    } else if (on !== undefined) {
      seeing.delete(p.id);
      p.removeEffect("night_vision");
    }
  }
}

// ------------------------------------------------------------------ the Ammo Box

const HOLDS = 1728, NAME = { ...Object.fromEntries(Object.entries(NAMES).map(([k, v]) => ["ls:" + k.replace("ls:", ""), v])), "ls:launcher_rocket": "Launcher Rocket", "ls:hand_grenade": "Hand Grenade", "ls:tranquilizer_dart": "Tranquilizer Dart", "minecraft:arrow": "Arrow", "ls:battery": "Battery", [PEBBLE]: "Loose Stone", ...Object.fromEntries(ARROWS.map((id) => [id, id.slice(10).replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase())])) };
export const nameOf = (id) => NAME[id] ?? id;
const all = (o) => Object.values(o).reduce((a, b) => a + b, 0);

/** Everything in the pockets that can be shot goes into the box in the hand. */
export function stow(p) {
  const s = hand(p), c = p.getComponent("minecraft:inventory").container;
  if (s?.typeId !== BOX) return 0;
  const has = content(s);
  let n = 0;
  for (let i = 0; i < c.size; i++) {
    const a = c.getItem(i), room = HOLDS - all(has);
    if (!a || !AMMO.has(a.typeId) || !room) continue;
    const k = Math.min(room, a.amount);
    has[a.typeId] = (has[a.typeId] ?? 0) + k;
    n += k;
    if (k === a.amount) c.setItem(i, undefined);
    else {
      a.amount -= k;
      c.setItem(i, a);
    }
  }
  if (n) c.setItem(p.selectedSlotIndex, write(s, has));
  return n;
}

/** One stack comes out again. */
export function unload(p, id) {
  const s = hand(p), c = p.getComponent("minecraft:inventory").container, has = content(s ?? {});
  if (s?.typeId !== BOX || !has[id]) return 0;
  const n = Math.min(id === "ls:launcher_rocket" || id === "ls:hand_grenade" ? 16 : 64, has[id]);
  has[id] -= n;
  c.setItem(p.selectedSlotIndex, write(s, has));
  giveOut(p, id, n);
  return n;
}

export async function open(p) {
  const has = content(hand(p)), ids = Object.keys(has), f = new ActionFormData().title("Ammo Box");
  f.body(`${all(has)} of ${HOLDS} rounds. Guns load straight out of it.`);
  f.button("Put all my ammo in");
  for (const id of ids) f.button(`Take out: ${nameOf(id)} (${has[id]})`);
  const { selection: i } = await f.show(p);
  if (i === undefined || !p.isValid) return;
  const n = i === 0 ? stow(p) : unload(p, ids[i - 1]);
  say(p, n ? `${i === 0 ? "In the box" : "Taken out"}: ${n}` : "Nothing to put in");
}
