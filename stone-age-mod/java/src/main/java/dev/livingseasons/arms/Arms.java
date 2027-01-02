package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.lab.Chemistry;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.UseEffects;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Weapons for the hand, launchers, bombs and mines, and the bags to carry them in. */
public final class Arms {
	/** By name, in the order of the creative tab. */
	public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
	/** On a rocket launcher that nobody has a rocket for: its picture then has none in front. */
	public static final DataComponentType<Unit> EMPTY = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("empty"), DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	public static final RecipeSerializer<BagRecipe> BAG_RECIPE = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("bag"), new BagRecipe.Serializer());

	public static final EntityType<ThrownBomb> THROWN_BOMB = entity("thrown_bomb", ThrownBomb::new, 0.3F, 0.3F, 8, 2);
	public static final EntityType<ThrownKnife> THROWN_KNIFE = entity("thrown_knife", ThrownKnife::new, 0.4F, 0.4F, 6, 20);
	public static final EntityType<Missile> MISSILE = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("missile"),
		EntityType.Builder.<Missile>of(Missile::new, MobCategory.MISC).sized(1, 1).clientTrackingRange(32).updateInterval(1).noSave().fireImmune().build(key("missile")));

	public static final EntityType<Dart> THROWN_DART = entity("dart", Dart::new, 0.2F, 0.2F, 6, 2);
	public static final EntityType<Grapple> THROWN_HOOK = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("hook"),
		EntityType.Builder.<Grapple>of(Grapple::new, MobCategory.MISC).noLootTable().noSave().sized(0.3F, 0.3F).clientTrackingRange(6).updateInterval(2).build(key("hook")));

	public static final Item COMBAT_KNIFE = item("combat_knife", Item::new, melee(5, 3, 800, Metals.of("steel")));
	public static final Item MACHETE = item("machete", Item::new, melee(6, 2, 900, Metals.of("steel")).component(DataComponents.TOOL, blades()));
	public static final Item KATANA = item("katana", Item::new, melee(9, 1.7, 1400, Metals.of("chromoly_steel"), 1.5, 0));
	public static final Item BATTLE_AXE = item("battle_axe", Item::new, melee(12, 0.8, 1100, Metals.of("steel")).component(DataComponents.TOOL, wood(7)).component(DataComponents.WEAPON, new Weapon(1, Weapon.AXE_DISABLES_BLOCKING_FOR_SECONDS)));
	public static final Item WAR_HAMMER = item("war_hammer", WarHammer::new, melee(11, 0.8, 1600, Metals.of("tungsten_steel"), 0, 1));
	public static final Item SPIKED_BAT = item("spiked_bat", Item::new, melee(7, 1.4, 350, Items.IRON_NUGGET, 0, 0.5));
	public static final Item LONGSWORD = item("longsword", Item::new, melee(8, 1.4, 420, Items.IRON_INGOT, 1, 0));
	public static final Item FLANGED_MACE = item("flanged_mace", Mace::new, melee(8, 1.1, 480, Items.IRON_INGOT));
	public static final Item HALBERD = item("halberd", Item::new, melee(9, 0.85, 420, Items.IRON_INGOT, 2, 0).component(DataComponents.TOOL, wood(6)).component(DataComponents.WEAPON, new Weapon(1, Weapon.AXE_DISABLES_BLOCKING_FOR_SECONDS)));
	public static final Item THROWING_KNIFE = item("throwing_knife", ThrownKnife.Knife::new, new Item.Properties().stacksTo(16));
	public static final Item COMPOUND_BOW = item("compound_bow", CompoundBow::new, new Item.Properties().durability(900).enchantable(1).repairable(Metals.of("duralumin")));
	public static final Item CHAINSAW = item("chainsaw", Chainsaw::new, melee(8, 1.6, 1500, Metals.of("steel")).component(DataComponents.TOOL, wood(14)));
	public static final Item ROCKET_LAUNCHER = item("rocket_launcher", p -> new Launcher(p, "launcher_rocket", 3, 0.3F, 50), launcher(300));
	public static final Item GRENADE_LAUNCHER = item("grenade_launcher", p -> new Launcher(p, "hand_grenade", 1.7F, 0.8F, 30), launcher(400));
	public static final Item FLAMETHROWER = item("flamethrower", Flamethrower::new, launcher(1200).component(DataComponents.USE_EFFECTS, new UseEffects(false, false, 0.7F)));
	public static final Item ROCKET = item("launcher_rocket", Item::new, new Item.Properties().stacksTo(16));

	public static final Item TACTICAL_CROSSBOW = item("tactical_crossbow", TacticalCrossbow::new, new Item.Properties().durability(900).enchantable(1).repairable(Metals.of("duralumin")).component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
	public static final Item TASER = item("taser", Taser::new, new Item.Properties().component(DataComponents.MAX_DAMAGE, Taser.SHOTS).component(DataComponents.DAMAGE, 0).stacksTo(1));
	public static final Item TRANQUILIZER_GUN = item("tranquilizer_gun", Dart.Gun::new, launcher(400));
	public static final Item TRANQUILIZER_DART = item("tranquilizer_dart", Item::new, new Item.Properties());
	public static final Item BULLETPROOF_VEST = item("bulletproof_vest", Item::new, Gear.armor("bulletproof_vest", ArmorType.CHESTPLATE, 7));
	public static final Item COMBAT_HELMET = item("combat_helmet", Item::new, Gear.armor("combat_helmet", ArmorType.HELMET, 3));
	public static final Item RIOT_SHIELD = item("riot_shield", ShieldItem::new, new Item.Properties().durability(1200).repairable(Metals.of("steel")).component(DataComponents.BLOCKS_ATTACKS, Gear.shield()).equippableUnswappable(EquipmentSlot.OFFHAND));
	public static final Item NIGHT_VISION_GOGGLES = item("night_vision_goggles", Gear.Goggles::new, new Item.Properties().component(DataComponents.MAX_DAMAGE, Gear.Goggles.LASTS).component(DataComponents.DAMAGE, 0).stacksTo(1)
		.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setAsset(Gear.asset("night_vision_goggles")).setDamageOnHurt(false).build()));

	public static final Item DYNAMITE = bomb("dynamite"), HAND_GRENADE = bomb("hand_grenade"), SMOKE_GRENADE = bomb("smoke_grenade"), FLASHBANG = bomb("flashbang"), FIRE_BOTTLE = bomb("fire_bottle"), STICKY_BOMB = bomb("sticky_bomb");
	public static final Block LAND_MINE = block("land_mine", LandMine::new, props(MapColor.COLOR_GREEN, 1, SoundType.METAL).pushReaction(PushReaction.DESTROY));
	public static final Block REMOTE_BOMB = block("remote_bomb", RemoteBomb::new, props(MapColor.SAND, 0.5F, SoundType.WOOL).pushReaction(PushReaction.DESTROY));
	public static final Item DETONATOR = item("detonator", RemoteBomb.Detonator::new, new Item.Properties().stacksTo(1));

	static {
		for (Block b : List.of(Chemistry.MINI_NUKE, Chemistry.NEUTRON_BOMB, Chemistry.GIANT_NUKE)) ITEMS.put(BuiltInRegistries.BLOCK.getKey(b).getPath(), b.asItem());
	}

	public static final Item NUCLEAR_MISSILE = item("nuclear_missile", Missile.Launch::new, new Item.Properties().stacksTo(1));
	public static final Block MORTAR = block("mortar", Mortar::new, props(MapColor.METAL, 2, SoundType.METAL));
	public static final Block CLAYMORE = block("claymore", Claymore::new, props(MapColor.COLOR_GREEN, 0.8F, SoundType.METAL).noCollision().pushReaction(PushReaction.DESTROY));
	public static final Block C4_DOOR_CHARGE = block("c4_door_charge", DoorCharge::new, props(MapColor.SAND, 0.5F, SoundType.WOOL).noCollision().pushReaction(PushReaction.DESTROY));
	public static final Block SNIPER_TURRET = block("sniper_turret", p -> new Turret(p, Turret.SNIPER), props(MapColor.METAL, 3, SoundType.METAL).pushReaction(PushReaction.BLOCK));
	public static final Block MACHINE_GUN_TURRET = block("machine_gun_turret", p -> new Turret(p, Turret.MACHINE_GUN), props(MapColor.METAL, 3, SoundType.METAL).pushReaction(PushReaction.BLOCK));
	public static final BlockEntityType<TurretEntity> TURRET = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("turret"), FabricBlockEntityTypeBuilder.create(TurretEntity::new, SNIPER_TURRET, MACHINE_GUN_TURRET).build());
	public static final Item GRAPPLING_HOOK = item("grappling_hook", Grapple.Hook::new, launcher(250));
	public static final Item AMMO_BOX = item("ammo_box", AmmoBox::new, new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
	public static final Item QUIVER = item("quiver", Quiver::new, new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
	public static final Item BOOK_BAG = bag("book_bag", 1), BIG_BOOK_BAG = bag("big_book_bag", 2), HIKING_BACKPACK = bag("hiking_backpack", 3), ARMY_BACKPACK = bag("army_backpack", 6);

	private Arms() {
	}

	private static ResourceKey<EntityType<?>> key(String name) {
		return ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
	}

	private static <T extends Entity> EntityType<T> entity(String name, EntityType.EntityFactory<T> factory, float w, float h, int range, int every) {
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id(name), EntityType.Builder.of(factory, MobCategory.MISC).noLootTable().sized(w, h).clientTrackingRange(range).updateInterval(every).build(key(name)));
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), factory, props);
		ITEMS.put(name, i);
		return i;
	}

	private static Item bomb(String name) {
		return item(name, ThrownBomb.Bomb::new, new Item.Properties().stacksTo(16).useCooldown(0.5F));
	}

	private static Item bag(String name, int rows) {
		return item(name, p -> new Bag(p, rows), new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), factory, props);
		ITEMS.put(name, Items.registerBlock(b));
		return b;
	}

	private static BlockBehaviour.Properties props(MapColor color, float hard, SoundType sound) {
		return BlockBehaviour.Properties.of().mapColor(color).strength(hard).sound(sound).noOcclusion();
	}

	private static Item.Properties launcher(int uses) {
		return new Item.Properties().durability(uses).repairable(Metals.of("steel"));
	}

	private static Item.Properties melee(double damage, double speed, int uses, Item repairs) {
		return melee(damage, speed, uses, repairs, 0, 0);
	}

	/** damage: all of it. speed: hits a second. */
	private static Item.Properties melee(double damage, double speed, int uses, Item repairs, double reach, double push) {
		var a = ItemAttributeModifiers.builder()
			.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
			.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		if (reach > 0) a.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(LivingSeasons.id("reach"), reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		if (push > 0) a.add(Attributes.ATTACK_KNOCKBACK, new AttributeModifier(LivingSeasons.id("push"), push, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		return new Item.Properties().durability(uses).repairable(repairs).enchantable(12).attributes(a.build()).component(DataComponents.WEAPON, new Weapon(1));
	}

	private static HolderGetter<Block> blocks() {
		return BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
	}

	/** Leaves, vines and cobwebs give way at once. */
	private static Tool blades() {
		return new Tool(List.of(Tool.Rule.minesAndDrops(net.minecraft.core.HolderSet.direct(Blocks.COBWEB.builtInRegistryHolder()), 200),
			Tool.Rule.overrideSpeed(blocks().getOrThrow(BlockTags.SWORD_INSTANTLY_MINES), Float.MAX_VALUE), Tool.Rule.overrideSpeed(blocks().getOrThrow(BlockTags.SWORD_EFFICIENT), 30)), 1, 1, true);
	}

	private static Tool wood(float speed) {
		return new Tool(List.of(Tool.Rule.minesAndDrops(blocks().getOrThrow(BlockTags.MINEABLE_WITH_AXE), speed)), 1, 1, true);
	}

	/** Once a tick in every world. */
	public static void tick(ServerLevel level) {
		Gear.tick(level);
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, LivingSeasons.id("arms"), FabricItemGroup.builder().title(Component.translatable("itemGroup.living_seasons.arms"))
			.icon(() -> new ItemStack(KATANA)).displayItems((params, out) -> ITEMS.values().forEach(out::accept)).build());
		// Named here so that it is there before the game closes its lists.
		if (Grapple.PULL == null) throw new IllegalStateException("arms");
		RemoteBomb.init();
		Down.init();
	}
}
