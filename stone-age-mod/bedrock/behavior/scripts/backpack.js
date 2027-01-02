import { world, system, EquipmentSlot, ItemStack, StructureSaveMode } from "@minecraft/server";
import { later } from "./later.js";
import * as Food from "./food.js";
import * as Parachute from "./parachute.js";
import { COLORS } from "./chutewords.js";
import { smellIn } from "./smell.js";
import * as Worn from "./arms/worn.js";
import { choose, takeOff as takeOffWorn } from "./arms/gear.js";

/**
 * Using a backpack puts it on. No pack can add slots to the inventory here, so what is in it opens as a window: crouch,
 * look at your feet and use it. A hit there takes it off.
 *
 * The backpack only carries a number. What is in it is kept in the world under that number, as a structure with nothing
 * in it but an unseen helper that holds the things. The helper only comes out while it is needed. Every change is written
 * down within half a second.
 */
const BAG = "ls:backpack", STORE = "ls:backpack_store", SHOWN = "ls:backpack_worn", ID = "ls:pack";
/** On a player: the number of the one on the back, and the name somebody gave it. */
const BACK = "ls:back", NAME = "ls:back_name";
/** On a player: the color of the parachute on that backpack, from 1. */
const CHUTE = "ls:back_chute", WITH = "ls:parachute_backpack_";
export const isBag = (id) => id === BAG || !!id?.startsWith(WITH);
const EVERY = 10, WAIT = 20, LINGER = 60;
/** player id -> { p, id, dim, store, saved, low, until }. low: at the feet, to be used. */
const out = new Map();
/** Things on the ground next to people with full pockets, and since when. */
const lying = new Map();

const record = (id) => `ls:pack_${id}`;
/** How what is in it smells. It is written down too, for nobody can look into one that is put away. */
const scent = (id) => `ls:pack_smell_${id}`;
const nameOf = (id, n) => `ls:pack_${id}_${n}`;
const floor = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
const inside = (e) => e.getComponent("minecraft:inventory")?.container;
const told = new Set();
function warn(what, e) {
  if (told.has(what)) return;
  told.add(what);
  console.warn(`Stone Age Mod: backpack: ${what}: ${e} ${e?.stack ?? ""}`);
}

/** The number of this backpack. A new one gets one, and `put` writes it back. */
function numberOf(item, put) {
  let id = item.getDynamicProperty(ID);
  if (typeof id === "string") return id;
  id = Date.now().toString(36) + Math.floor(Math.random() * 1e6).toString(36);
  item.setDynamicProperty(ID, id);
  put(item);
  return id;
}

const worn = (p) => {
  const id = p.getDynamicProperty(BACK);
  return typeof id === "string" ? id : undefined;
};

export const wears = (p) => !!worn(p);
export const chuteOf = (p) => (worn(p) ? p.getDynamicProperty(CHUTE) ?? 0 : 0);
export const setChute = (p, color) => p.setDynamicProperty(CHUTE, color || undefined);

/** How the backpack on the back smells, and any other one that is a thing. */
export const smellWorn = (p) => Math.max(Worn.smell(p), (worn(p) && world.getDynamicProperty(scent(worn(p)))) || 0);
export function smellOfBag(item) {
  const id = isBag(item.typeId) && item.getDynamicProperty(ID);
  return (typeof id === "string" && world.getDynamicProperty(scent(id))) || 0;
}
/** One filled before smells were written down. It is taken out once to find out. */
const sniffed = new Set();
function unknown(id) {
  if (sniffed.has(id)) return false;
  sniffed.add(id);
  return typeof world.getDynamicProperty(record(id)) === "number" && world.getDynamicProperty(scent(id)) === undefined;
}

/** The one on the back, as a thing again. */
function asItem(p) {
  const item = new ItemStack(chuteOf(p) ? WITH + COLORS[chuteOf(p) - 1] : BAG), name = p.getDynamicProperty(NAME);
  item.setDynamicProperty(ID, worn(p));
  if (typeof name === "string") item.nameTag = name;
  return item;
}

function putOn(p) {
  const hands = p.getComponent("minecraft:equippable"), item = hands?.getEquipment(EquipmentSlot.Mainhand);
  if (!isBag(item?.typeId)) return;
  const s = out.get(p.id);
  if (s && !end(p.id, s)) return;
  const was = worn(p) ? asItem(p) : undefined, id = numberOf(item, () => {});
  p.setDynamicProperty(BACK, id);
  p.setDynamicProperty(NAME, item.nameTag);
  setChute(p, item.typeId === BAG ? 0 : COLORS.indexOf(item.typeId.slice(WITH.length)) + 1);
  hands.setEquipment(EquipmentSlot.Mainhand, was);
  // There is room for one thing on the back.
  if (Worn.get(p, Worn.BEHIND)) takeOffWorn(p, Worn.BEHIND);
  p.playSound("armor.equip_leather");
  p.onScreenDisplay.setActionBar("Backpack on. Crouch and look at your feet: use opens it, a hit takes it off");
}

function takeOff(p) {
  if (!worn(p)) return;
  const s = out.get(p.id);
  if (s && !end(p.id, s)) return;
  const hands = p.getComponent("minecraft:equippable"), item = asItem(p);
  p.setDynamicProperty(BACK, undefined);
  p.setDynamicProperty(NAME, undefined);
  setChute(p, 0);
  if (!hands.getEquipment(EquipmentSlot.Mainhand)) hands.setEquipment(EquipmentSlot.Mainhand, item);
  else {
    const rest = inside(p).addItem(item);
    if (rest) p.dimension.spawnItem(rest, p.location);
  }
  p.playSound("armor.equip_leather", { pitch: 0.8 });
}

/** Enough to notice any change. */
function look(c) {
  let s = "";
  for (let i = 0; i < c.size; i++) {
    const it = c.getItem(i);
    if (it) s += `${i}:${it.typeId}*${it.amount}~${it.nameTag ?? ""}~${it.getComponent("minecraft:durability")?.damage ?? ""}~${it.getLore().join()}~${it.getDynamicPropertyIds().map((k) => k + it.getDynamicProperty(k)).join()};`;
  }
  return s;
}

/** At the feet while its owner looks there, or else over the head where nobody touches it. */
function placeOf(s) {
  if (!s.low) {
    const { x, y, z } = s.p.getHeadLocation();
    return { x, y: y + 2, z };
  }
  const { x, y, z } = s.p.location, turn = (s.p.getRotation().y * Math.PI) / 180;
  return { x: x - Math.sin(turn) * 0.5, y: y + 0.05, z: z + Math.cos(turn) * 0.5 };
}

const looksDown = (p) => p.isSneaking && p.getRotation().x > 50;

function begin(p, id, low) {
  if ([...out.values()].some((s) => s.id === id)) return undefined;
  const s = { p, id, dim: p.dimension, low, until: system.currentTick + LINGER, since: system.currentTick };
  const n = world.getDynamicProperty(record(id)), at = placeOf(s);
  try {
    if (typeof n !== "number") s.store = s.dim.spawnEntity(STORE, at);
    else {
      s.at = floor(at);
      s.there = new Set(s.dim.getEntities({ location: at, maxDistance: 6 }).map((e) => e.id));
      world.structureManager.place(nameOf(id, n), s.dim, s.at, { includeBlocks: false, includeEntities: true });
    }
  } catch (e) {
    return void warn("could not be opened", e);
  }
  out.set(p.id, s);
  arrive(s);
  return s;
}

/** The helper comes out of the structure at once, or a moment later. Anything else that was near when it was written down is not wanted twice. */
function arrive(s) {
  if (!s.store) {
    for (const e of s.dim.getEntities({ location: { x: s.at.x + 0.5, y: s.at.y + 0.5, z: s.at.z + 0.5 }, maxDistance: 4 })) {
      if (s.there.has(e.id) || e.typeId !== STORE) continue;
      if (s.store) e.remove();
      else s.store = e;
    }
    if (!s.store) return;
    for (const e of s.dim.getEntities({ location: { x: s.at.x + 0.5, y: s.at.y + 0.5, z: s.at.z + 0.5 }, maxDistance: 2 }))
      if (!s.there.has(e.id) && e.id !== s.store.id && e.typeId !== "minecraft:player" && s.since === system.currentTick) e.remove();
  }
  // The title of its window. Without one the game can call it "Unknown".
  const name = s.p.isValid && s.p.getDynamicProperty(NAME);
  s.store.nameTag = typeof name === "string" && name ? name : "Backpack";
  s.saved = look(inside(s.store));
}

/** Backpacks do not go into backpacks: it would have no end. */
function noBags(s) {
  const c = inside(s.store);
  for (let i = 0; i < c.size; i++) {
    const item = c.getItem(i);
    if (!isBag(item?.typeId)) continue;
    c.setItem(i, undefined);
    const rest = s.p.isValid ? inside(s.p)?.addItem(item) : item;
    if (rest) s.dim.spawnItem(rest, s.p.isValid ? s.p.location : s.store.location);
  }
}

/** Written down anew, and only then is the old one thrown away. */
function save(s) {
  noBags(s);
  const smell = smellIn(inside(s.store));
  if (world.getDynamicProperty(scent(s.id)) !== smell) world.setDynamicProperty(scent(s.id), smell);
  const now = look(inside(s.store));
  if (now === s.saved) return true;
  const n = world.getDynamicProperty(record(s.id)), next = (typeof n === "number" ? n : 0) + 1, at = floor(s.store.location);
  try {
    if (world.structureManager.get(nameOf(s.id, next))) world.structureManager.delete(nameOf(s.id, next));
    world.structureManager.createFromWorld(nameOf(s.id, next), s.dim, at, at, { includeBlocks: false, includeEntities: true, saveMode: StructureSaveMode.World });
    world.setDynamicProperty(record(s.id), next);
    s.saved = now;
    if (typeof n === "number") world.structureManager.delete(nameOf(s.id, n));
    return true;
  } catch (e) {
    warn("could not be written down", e);
    return false;
  }
}

/** Put away. Until what is in it is safe, it stays out. */
function end(key, s) {
  if (s.store?.isValid) {
    if (!save(s)) return false;
    s.store.remove();
  }
  out.delete(key);
  return true;
}

const room = (c, item) => {
  if (c.emptySlotsCount) return true;
  for (let i = 0; i < c.size; i++) {
    const it = c.getItem(i);
    if (it && it.amount < it.maxAmount && it.isStackableWith(item)) return true;
  }
  return false;
};

/** What full pockets leave lying. */
function leftLying(p) {
  if (inside(p)?.emptySlotsCount !== 0) return [];
  return p.dimension.getEntities({ type: "minecraft:item", location: p.location, maxDistance: 1.8 }).filter((e) => {
    if (isBag(e.getComponent("minecraft:item")?.itemStack.typeId)) return false;
    if (!lying.has(e.id)) lying.set(e.id, system.currentTick);
    return system.currentTick - lying.get(e.id) >= WAIT;
  });
}

function pickUp(s, things) {
  const c = inside(s.store);
  for (const e of things) {
    const item = e.getComponent("minecraft:item")?.itemStack;
    if (!item || !room(c, item)) continue;
    const at = e.location, rest = c.addItem(item);
    e.remove();
    if (rest) s.dim.spawnItem(rest, at);
    s.until = system.currentTick + LINGER;
    s.p.playSound("random.pop", { volume: 0.4, pitch: 1.4 });
  }
}

export function tick() {
  const t = system.currentTick;
  for (const [key, s] of out) {
    if (!s.p.isValid) {
      end(key, s);
      continue;
    }
    if (!s.store) {
      arrive(s);
      // It never came. Nothing was changed, so it can be tried again.
      if (!s.store && t - s.since > 40) out.delete(key);
      continue;
    }
    if (!s.store.isValid) {
      out.delete(key);
      continue;
    }
    if (s.p.dimension.id !== s.dim.id) {
      end(key, s);
      continue;
    }
    s.store.teleport(placeOf(s));
  }
  for (const p of world.getAllPlayers()) {
    if (!p.isValid || p.getGameMode() === "Spectator") continue;
    show(p);
    let s = out.get(p.id);
    const id = worn(p);
    if (s && s.id !== id) {
      if (!end(p.id, s)) continue;
      s = undefined;
    }
    if (!id) continue;
    const low = looksDown(p);
    if (low && !s) s = begin(p, id, true);
    if (s && low) {
      s.low = true;
      s.until = t + LINGER;
    }
    // While its window is open the head does not move, so it stays where it is.
    else if (s && s.low && !s.open) s.low = false;
    if ((t + p.name.length) % EVERY) continue;
    const things = leftLying(p);
    if (!s && (things.length || unknown(id))) s = begin(p, id, false);
    if (!s?.store?.isValid) continue;
    if (things.length) pickUp(s, things);
    if (!s.open && t > s.until) end(p.id, s);
    else save(s);
  }
  if (t % 40 === 0) sweep();
  if (t % 1200 === 0) for (const [id, since] of lying) if (t - since > 6000) lying.delete(id);
}

// ---------------------------------------------------------------- what others see

/** What is on the back and the shoulders is a thing of its own that rides along, the way a parrot does. */
const seen = new Map();
/** One whose player is gone, or that stayed from before the world was closed, belongs to nobody. */
function sweep() {
  const kept = new Set();
  for (const [key, e] of seen) {
    if (e.isValid && world.getEntity(key)) kept.add(e.id);
    else seen.delete(key);
  }
  for (const d of new Set(world.getAllPlayers().map((p) => p.dimension.id)))
    for (const e of world.getDimension(d).getEntities({ type: SHOWN })) if (!kept.has(e.id)) e.remove();
}
function paint(p, e) {
  const color = chuteOf(p), open = !!color && Parachute.isOpen(p);
  if (e.getProperty("ls:color") !== color) e.setProperty("ls:color", color);
  if (e.getProperty("ls:open") !== open) e.setProperty("ls:open", open);
  if (e.getProperty("ls:pack") !== !!worn(p)) e.setProperty("ls:pack", !!worn(p));
  for (const where of [Worn.RIGHT, Worn.LEFT, Worn.BEHIND]) {
    const thing = Worn.shown(p, where);
    if (e.getProperty(`ls:${where}`) !== thing) e.setProperty(`ls:${where}`, thing);
  }
}
function show(p) {
  const id = worn(p) || Worn.any(p), e = seen.get(p.id);
  if (e?.isValid) {
    if (id && e.dimension.id === p.dimension.id) paint(p, e);
    if (id && e.dimension.id === p.dimension.id && (system.currentTick % 20 || e.getComponent("minecraft:riding")?.entityRidingOn?.id === p.id)) return;
    e.remove();
    seen.delete(p.id);
  }
  if (!id || system.currentTick % 20 || p.isSleeping) return;
  try {
    const n = p.dimension.spawnEntity(SHOWN, p.location);
    if (p.getComponent("minecraft:rideable")?.addRider(n)) (seen.set(p.id, n), paint(p, n));
    else n.remove();
  } catch (err) {
    warn("could not be shown", err);
  }
}

// ---------------------------------------------------------------- what people do

export function used(player, item) {
  if (isBag(item?.typeId)) later(0, () => player.isValid && putOn(player));
}

export function struck(player, entity) {
  if (entity?.typeId !== STORE || player?.typeId !== "minecraft:player") return;
  if (out.get(player.id)?.store?.id !== entity.id) return;
  later(0, () => player.isValid && (Worn.any(player) ? choose(player, () => takeOff(player)) : takeOff(player)));
}

/** Without a backpack the hit goes to the ground at the feet. With something in the hand it is only digging. */
export function struckGround(player) {
  if (player?.typeId !== "minecraft:player" || !looksDown(player) || worn(player) || !Worn.any(player)) return;
  if (player.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Mainhand)) return;
  later(0, () => player.isValid && choose(player));
}

export function opened(player, entity) {
  if (entity?.typeId !== STORE || !player) return;
  const s = out.get(player.id);
  if (s?.store?.id === entity.id) s.open = true;
  Food.openedStore(player, entity, 1);
  player.playSound("armor.equip_leather", { volume: 0.7, pitch: 0.9 });
}

export function closed(player, entity) {
  if (entity?.typeId !== STORE || !player) return;
  const s = out.get(player.id);
  if (!s) return;
  s.open = false;
  s.until = system.currentTick + LINGER;
}

/** It is left where its owner died, like everything else. */
export function died(player) {
  if (player?.typeId !== "minecraft:player" || !player.isValid || !worn(player) || world.gameRules.keepInventory) return;
  const s = out.get(player.id);
  if (s && !end(player.id, s)) return;
  player.dimension.spawnItem(asItem(player), player.location);
  player.setDynamicProperty(BACK, undefined);
  player.setDynamicProperty(NAME, undefined);
  setChute(player, 0);
}

/** One left out when the game was closed. All that was in it was written down. */
export function loaded(entity) {
  if (entity.typeId !== STORE && entity.typeId !== SHOWN) return;
  later(50, () => {
    if (entity.isValid && ![...out.values()].some((s) => s.store?.id === entity.id) && ![...seen.values()].some((e) => e.id === entity.id)) entity.remove();
  });
}

export function leaving(player) {
  const e = seen.get(player.id);
  seen.delete(player.id);
  if (e) later(0, () => e.isValid && e.remove());
  const s = out.get(player.id);
  if (!s?.store?.isValid) return;
  s.p = player;
  later(0, () => end(player.id, s));
}
