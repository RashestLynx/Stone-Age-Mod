import { world, system, EquipmentSlot, ItemStack } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { NAMES } from "../guns/table.js";
import { ARROWS, HOLDERS, PEBBLE, content, draw, free, give, giveOut, hand, owns, say, stored, write } from "./hands.js";
import * as Worn from "./worn.js";

/** What one wears or holds up against bullets, what runs on a battery, and what holds ammo: the Ammo Box and the quiver. */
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
  if (t % 5 === 0) for (const p of world.getPlayers()) reach(p);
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

// ------------------------------------------------------------------ what holds ammo

const NAME = { ...Object.fromEntries(Object.entries(NAMES).map(([k, v]) => ["ls:" + k.replace("ls:", ""), v])), "ls:launcher_rocket": "Launcher Rocket", "ls:hand_grenade": "Hand Grenade", "ls:tranquilizer_dart": "Tranquilizer Dart", "minecraft:arrow": "Arrow", "ls:battery": "Battery", [PEBBLE]: "Loose Stone", ...Object.fromEntries(ARROWS.map((id) => [id, id.slice(10).replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase())])) };
export const nameOf = (id) => NAME[id] ?? id;
const all = (o) => Object.values(o).reduce((a, b) => a + b, 0);

/** An arrow with an effect on it would come out as a plain one, so it stays where it is. */
const counts = (a) => a.typeId !== "minecraft:arrow" || a.isStackableWith(new ItemStack("minecraft:arrow"));

/** The box or quiver that is meant: the one in the hand, or the one worn there. */
const meant = (p, where) => (where ? Worn.get(p, where) : hand(p));
const back = (p, where, s) => (where ? Worn.put(p, where, s) : p.getComponent("minecraft:inventory").container.setItem(p.selectedSlotIndex, s));

/** Everything in the pockets that fits goes into it. */
export function stow(p, where) {
  const s = meant(p, where), c = p.getComponent("minecraft:inventory").container, kind = HOLDERS[s?.typeId];
  if (!kind) return 0;
  const has = content(s);
  let n = 0;
  for (let i = 0; i < c.size; i++) {
    const a = c.getItem(i), room = kind.most - all(has);
    if (!a || !kind.takes.has(a.typeId) || !room || !counts(a)) continue;
    const k = Math.min(room, a.amount);
    has[a.typeId] = (has[a.typeId] ?? 0) + k;
    n += k;
    if (k === a.amount) c.setItem(i, undefined);
    else {
      a.amount -= k;
      c.setItem(i, a);
    }
  }
  if (n) back(p, where, write(s, has));
  return n;
}

/** One stack comes out again. */
export function unload(p, id, where) {
  const s = meant(p, where), has = content(s ?? {});
  if (!HOLDERS[s?.typeId] || !has[id]) return 0;
  const n = Math.min(id === "ls:launcher_rocket" || id === "ls:hand_grenade" ? 16 : 64, has[id]);
  has[id] -= n;
  back(p, where, write(s, has));
  giveOut(p, id, n);
  return n;
}

export async function open(p, where) {
  const s = meant(p, where), kind = HOLDERS[s?.typeId];
  if (!kind) return;
  const has = content(s), ids = Object.keys(has), quiver = s.typeId === Worn.QUIVER, f = new ActionFormData().title(s.nameTag || kind.name);
  f.body(`${all(has)} of ${kind.most} ${quiver ? "arrows. Bows shoot" : "rounds. Guns load"} straight out of it.`);
  f.button(quiver ? "Put all my arrows in" : "Put all my ammo in");
  for (const id of ids) f.button(`Take out: ${nameOf(id)} (${has[id]})`);
  f.button(where ? "Take it off" : "Wear it");
  const { selection: i } = await f.show(p);
  // While it was open the thing may have gone elsewhere.
  if (i === undefined || !p.isValid || meant(p, where)?.typeId !== s.typeId) return;
  if (i > ids.length) return void (where ? takeOff(p, where) : putOn(p));
  const n = i === 0 ? stow(p, where) : unload(p, ids[i - 1], where);
  say(p, n ? `${i === 0 ? "In it" : "Taken out"}: ${n}` : "Nothing to put in");
}

// ------------------------------------------------------------------ what is worn

/** Over a shoulder or on the back with what is in the hand. */
export function putOn(p) {
  const s = hand(p);
  if (!Worn.wearable(s?.typeId)) return false;
  const where = Worn.room(p, s.typeId);
  if (!where) return say(p, "There is no room on your back and shoulders"), false;
  Worn.put(p, where, s);
  p.getComponent("minecraft:equippable").setEquipment(EquipmentSlot.Mainhand, undefined);
  p.dimension.playSound("armor.equip_leather", p.location);
  say(p, "On. Crouch, look at your feet and hit with an empty hand to open it or take it off");
  return true;
}

export function takeOff(p, where) {
  const s = Worn.get(p, where);
  if (!s) return;
  Worn.put(p, where, undefined);
  give(p, s);
  p.dimension.playSound("armor.equip_leather", p.location, { pitch: 0.8 });
}

const PLACE = { [Worn.RIGHT]: "right shoulder", [Worn.LEFT]: "left shoulder", [Worn.BEHIND]: "back" }, choosing = new Set();
const titleOf = (s) => s.nameTag || HOLDERS[s.typeId]?.name || s.typeId.replace(/^ls:|_full$/g, "").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());

/** Which of the things worn. `pack` takes the backpack off, if there is one. */
export async function choose(p, pack) {
  const on = Worn.all(p);
  if (!on.length || choosing.has(p.id)) return;
  choosing.add(p.id);
  try {
    const f = new ActionFormData().title("What you wear").body("Open a quiver or an ammo box here, or take something off.");
    for (const [where, s] of on) f.button(`${HOLDERS[s.typeId] ? "" : "Take off: "}${titleOf(s)} (${PLACE[where]})`);
    if (pack) f.button("Take off: Backpack");
    const { selection: i } = await f.show(p);
    if (i === undefined || !p.isValid) return;
    if (i === on.length) return void pack?.();
    const [where, s] = on[i];
    if (HOLDERS[s.typeId]) await open(p, where);
    else takeOff(p, where);
  } finally {
    choosing.delete(p.id);
  }
}

/** Bows of the game itself only find arrows in the pockets, so a few come out of the quiver when there are none left. */
const BOWS = { "minecraft:bow": ["minecraft:arrow"], "minecraft:crossbow": ["minecraft:arrow"], "flintfall:longbow": [...ARROWS, "minecraft:arrow"], "flintfall:recurve_bow": [...ARROWS, "minecraft:arrow"] }, FEW = 16;
export function reach(p) {
  const fits = BOWS[hand(p)?.typeId];
  if (!fits || free(p)) return;
  const c = p.getComponent("minecraft:inventory").container;
  if (!c.emptySlotsCount || fits.includes(equips(p)?.getEquipment(EquipmentSlot.Offhand)?.typeId)) return;
  for (let i = 0; i < c.size; i++) if (fits.includes(c.getItem(i)?.typeId)) return;
  const id = fits.find((a) => stored(p, a));
  if (!id) return;
  // Not among what is at hand, if there is room elsewhere.
  let to = c.size - 1;
  while (c.getItem(to)) to--;
  c.setItem(to, new ItemStack(id, draw(p, id, FEW)));
}
