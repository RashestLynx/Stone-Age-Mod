import { EquipmentSlot, ItemStack } from "@minecraft/server";
import * as Worn from "./worn.js";

/** What somebody holds, uses up and wears out. */
export const free = (p) => p.getGameMode() === "Creative";
export const say = (p, text) => p.onScreenDisplay.setActionBar(text);
export const add = (a, v, n) => ({ x: a.x + v.x * n, y: a.y + v.y * n, z: a.z + v.z * n });
export const hand = (p) => p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Mainhand);
const put = (p, item) => p.getComponent("minecraft:equippable").setEquipment(EquipmentSlot.Mainhand, item);
const pockets = (p) => p.getComponent("minecraft:inventory").container;

/** One less of what is in the hand. */
export function pay(p, id, always = false) {
  const s = hand(p);
  if (s?.typeId !== id || (free(p) && !always)) return;
  if (s.amount > 1) {
    s.amount--;
    put(p, s);
  } else put(p, undefined);
}

/** Arrows with a metal tip, the softest first. */
export const ARROWS = ["copper", "bronze", "bismuth_bronze", "black_bronze", "iron", "steel"].map((m) => `flintfall:${m}_arrow`), PEBBLE = "flintfall:loose_stone";

/** What can be shot, and fits into an Ammo Box. */
export const BOX = "ls:ammo_box", AMMO = new Set(["ls:pistol_round", "ls:rifle_round", "ls:heavy_round", "ls:shotgun_shell", "ls:musket_ball", "ls:launcher_rocket", "ls:hand_grenade", "ls:tranquilizer_dart", "ls:battery", "minecraft:arrow", ...ARROWS, PEBBLE]);
/** What holds ammo: what fits into it, and how much. */
export const HOLDERS = { [BOX]: { name: "Ammo Box", takes: AMMO, most: 1728 }, [Worn.QUIVER]: { name: "Quiver", takes: new Set([...ARROWS, "minecraft:arrow"]), most: 576 } };
const IN = "ls:in", NAMED = (id) => id.replace(/^.*:/, "").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());

/** How many of what are in a box. */
export function content(box) {
  try {
    return JSON.parse(box.getDynamicProperty(IN) ?? "{}");
  } catch (e) {
    return {};
  }
}

export function write(box, has) {
  const some = Object.entries(has).filter(([, n]) => n > 0);
  box.setDynamicProperty(IN, some.length ? JSON.stringify(Object.fromEntries(some)) : undefined);
  box.setLore(some.map(([id, n]) => `§r§7${n} ${NAMED(id)}`));
  return box;
}

/** Takes up to so many of a thing out of one box. */
export function fromBox(box, id, most) {
  const has = content(box), n = Math.min(most, has[id] ?? 0);
  if (n) write(box, { ...has, [id]: has[id] - n });
  return n;
}

const holds = (s, id) => !!HOLDERS[s?.typeId]?.takes.has(id) && content(s)[id] > 0;

/** Whether it is in a box or a quiver, in the pockets or worn. */
export function stored(p, id) {
  const c = pockets(p);
  for (let i = 0; i < c.size; i++) if (holds(c.getItem(i), id)) return true;
  return Worn.all(p).some(([, s]) => holds(s, id));
}

export function owns(p, id) {
  const c = pockets(p);
  for (let i = 0; i < c.size; i++) if (c.getItem(i)?.typeId === id) return true;
  return stored(p, id);
}

/** Takes up to so many of a thing, out of the pockets first, then out of the boxes and quivers in them, then out of those that are worn, and says how many there were. */
export function draw(p, id, most) {
  const c = pockets(p);
  let got = 0;
  for (let i = 0; i < c.size && got < most; i++) {
    const s = c.getItem(i);
    if (s?.typeId !== id) continue;
    const n = Math.min(most - got, s.amount);
    got += n;
    if (n === s.amount) c.setItem(i, undefined);
    else {
      s.amount -= n;
      c.setItem(i, s);
    }
  }
  if (AMMO.has(id)) for (let i = 0; i < c.size && got < most; i++) {
    const s = c.getItem(i);
    if (!holds(s, id)) continue;
    const n = fromBox(s, id, most - got);
    if (n) c.setItem(i, s);
    got += n;
  }
  if (AMMO.has(id) && got < most) for (const [where, s] of Worn.all(p)) {
    if (got >= most || !holds(s, id)) continue;
    got += fromBox(s, id, most - got);
    Worn.put(p, where, s);
  }
  return got;
}

/** One of a thing, or false when there is none. */
export const take = (p, id) => draw(p, id, 1) === 1;

/** Which arrow somebody would shoot: one with a metal tip first. */
export const arrow = (p) => [...ARROWS, "minecraft:arrow"].find((id) => owns(p, id)) ?? (free(p) ? "minecraft:arrow" : undefined);

/** Into the pockets, and what does not fit falls down. */
export function giveOut(p, id, n) {
  for (const most = new ItemStack(id).maxAmount; n > 0; n -= most) {
    const rest = pockets(p).addItem(new ItemStack(id, Math.min(most, n)));
    if (rest) p.dimension.spawnItem(rest, p.location);
  }
}

export function give(p, item) {
  if (!hand(p)) return put(p, item);
  const rest = pockets(p).addItem(item);
  if (rest) p.dimension.spawnItem(rest, p.location);
}

/** Wears out what is in the hand, until it breaks. */
export function wear(p, n) {
  const s = hand(p), d = s?.getComponent("minecraft:durability");
  if (!d || free(p)) return;
  if (d.damage + n >= d.maxDurability) {
    put(p, undefined);
    return void p.dimension.playSound("random.break", p.location);
  }
  d.damage += n;
  put(p, s);
}
