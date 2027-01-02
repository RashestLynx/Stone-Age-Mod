import { world, ItemStack } from "@minecraft/server";

/**
 * A quiver, a bag or an ammo box over each shoulder, and one on the back where no backpack is. No pack can add slots to
 * the inventory here, so what is worn is written down on the player, with everything the thing itself carries.
 */
export const QUIVER = "ls:quiver", RIGHT = "right", LEFT = "left", BEHIND = "behind";
const PLACES = [RIGHT, LEFT, BEHIND], BACKPACK = "ls:back";
const BAGS = ["ls:book_bag", "ls:big_book_bag", "ls:hiking_backpack", "ls:army_backpack"];
/** How each one is shown. 7 is a quiver with arrows in it. */
const SHOWN = { [QUIVER]: 1, "ls:ammo_box": 2, ...Object.fromEntries(BAGS.map((id, i) => [id, 3 + i])) };
const key = (where) => `ls:on_${where}`, plain = (id) => id?.replace(/_full$/, "");

export const wearable = (id) => plain(id) in SHOWN;
export const isBag = (id) => BAGS.includes(plain(id));

function read(p, where) {
  const s = p.getDynamicProperty(key(where));
  return typeof s === "string" ? JSON.parse(s) : undefined;
}

/** What is there, as a thing again. */
export function get(p, where) {
  const s = read(p, where);
  if (!s) return undefined;
  const item = new ItemStack(s.id);
  for (const [k, v] of Object.entries(s.has)) item.setDynamicProperty(k, v);
  if (s.lore.length) item.setLore(s.lore);
  if (s.name) item.nameTag = s.name;
  return item;
}

export function put(p, where, item) {
  p.setDynamicProperty(key(where), item && JSON.stringify({ id: item.typeId, has: Object.fromEntries(item.getDynamicPropertyIds().map((k) => [k, item.getDynamicProperty(k)])), lore: item.getLore(), name: item.nameTag }));
}

/** Everything worn, as [where, thing]. */
export const all = (p) => PLACES.map((w) => [w, get(p, w)]).filter(([, item]) => item);
export const any = (p) => PLACES.some((w) => p.getDynamicProperty(key(w)) !== undefined);

/** Where there is room for it: a bag on the back first, a quiver or an ammo box over the right shoulder. */
export function room(p, id) {
  const free = (w) => p.getDynamicProperty(key(w)) === undefined && (w !== BEHIND || typeof p.getDynamicProperty(BACKPACK) !== "string");
  return (isBag(id) ? [BEHIND, RIGHT, LEFT] : PLACES).find(free);
}

/** What others see there. */
export function shown(p, where) {
  const s = read(p, where);
  if (!s) return 0;
  return s.id === QUIVER && s.has["ls:in"] ? 7 : SHOWN[plain(s.id)] ?? 0;
}

/** The strongest smell of food out of a bag that is worn. */
export const smell = (p) => Math.max(0, ...PLACES.map((w) => read(p, w)?.has["ls:smell"] ?? 0));

/** It is left where its owner died, like everything else. */
export function died(p) {
  if (p?.typeId !== "minecraft:player" || !p.isValid || world.gameRules.keepInventory) return;
  for (const [where, item] of all(p)) {
    p.dimension.spawnItem(item, p.location);
    put(p, where, undefined);
  }
}
