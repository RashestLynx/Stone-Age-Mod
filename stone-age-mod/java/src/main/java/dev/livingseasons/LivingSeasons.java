package dev.livingseasons;

import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Biome;
import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Tornado;
import dev.livingseasons.net.SeasonPayload;
import dev.livingseasons.net.TornadoPayload;
import dev.livingseasons.world.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LivingSeasons implements ModInitializer {
	public static final String ID = "living_seasons";
	public static final Logger LOG = LoggerFactory.getLogger(ID);

	/** Leaves carried on the wind, streaks of blowing snow, and the white cloud of an avalanche. */
	public static final SimpleParticleType DRIFTING_LEAF = FabricParticleTypes.simple();
	public static final SimpleParticleType SNOW_STREAK = FabricParticleTypes.simple(true);
	public static final SimpleParticleType WIND_LINE = FabricParticleTypes.simple();
	public static final SimpleParticleType MIST = FabricParticleTypes.simple(true);
	public static final SimpleParticleType FOOTPRINT = FabricParticleTypes.simple(true);
	public static final SimpleParticleType SNOW_POWDER = FabricParticleTypes.simple(true);
	public static final SimpleParticleType MOON_DUST = FabricParticleTypes.simple(true);
	/** Sand and loose snow that a gust sweeps along. */
	public static final SimpleParticleType SWEPT = FabricParticleTypes.simple(true);
	public static final SimpleParticleType HOT_AIR = FabricParticleTypes.simple(true);
	public static final SimpleParticleType ROOM_SMOKE = FabricParticleTypes.simple(true);
	public static final SimpleParticleType SAND_STREAK = FabricParticleTypes.simple(true);
	public static final SimpleParticleType HAILSTONE = FabricParticleTypes.simple(true);
	/** Drawn in the sky, and there for as long as it lasts. Which piece of it is passed where others have a speed. */
	public static final SimpleParticleType RAINBOW = FabricParticleTypes.simple(true);
	public static final SimpleParticleType AURORA = FabricParticleTypes.simple(true);

	/** One ring of a tornado, and a scrap it has picked up. Their place in it is passed where others have a speed. */
	public static final SimpleParticleType FUNNEL = FabricParticleTypes.simple(true);
	public static final SimpleParticleType DEBRIS = FabricParticleTypes.simple(true);
	/** Dust, or now and then a bit of straw, whirled up by a dust devil. Which one, how high and where is passed where others have a speed. */
	public static final SimpleParticleType DEVIL_DUST = FabricParticleTypes.simple(true);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	@Override
	public void onInitialize() {
		SeasonConfig.load();
		// First of all: what is held back is held back from everything else.
		dev.livingseasons.age.Locks.init();
		ModBlocks.init();
		dev.livingseasons.entity.ModEntities.init();
		dev.livingseasons.block.ChainLinkFence.init();
		dev.livingseasons.castle.Castle.init();
		dev.livingseasons.invent.Invent.init();
		dev.livingseasons.metal.Metals.init();
		dev.livingseasons.gun.Guns.init();
		dev.livingseasons.world.Timber.init();
		dev.livingseasons.gun.ReloadPayload.register();
		dev.livingseasons.gun.ShotPayload.register();
		dev.livingseasons.item.Flashlight.init();
		dev.livingseasons.item.Phone.init();
		dev.livingseasons.item.Backpack.init();
		dev.livingseasons.arms.Worn.init();
		dev.livingseasons.item.Parachute.init();
		dev.livingseasons.item.Gps.init();
		dev.livingseasons.beast.Beasts.init();
		dev.livingseasons.feral.Ferals.init();
		dev.livingseasons.feral.FenceBreaking.init();
		dev.livingseasons.trap.AnimalTraps.init();
		dev.livingseasons.lab.Chemistry.init();
		dev.livingseasons.arms.Arms.init();
		dev.livingseasons.worker.Workers.init();
		dev.livingseasons.camp.Camp.init();
		dev.livingseasons.camp.CavePainting.init();
		dev.livingseasons.camp.Canoe.init();
		dev.livingseasons.air.Aircraft.init();
		dev.livingseasons.drive.Vehicles.init();
		dev.livingseasons.space.Moon.init();
		dev.livingseasons.care.Wounds.init();
		dev.livingseasons.horse.Bond.init();
		dev.livingseasons.world.DeepWinter.init();
		dev.livingseasons.age.StoneAge.init();
		dev.livingseasons.age.BronzeAge.init();
		dev.livingseasons.age.Ages.init();
		dev.livingseasons.item.WarmArmor.init();
		dev.livingseasons.item.Warmth.init();
		dev.livingseasons.item.Cozy.init();
		dev.livingseasons.item.Heat.init();
		dev.livingseasons.item.Grit.init();
		dev.livingseasons.item.Almanac.init();
		CropSeasons.init();
		Gifts.init();
		Goals.init();
		Spoilage.init();
		Winter.init();
		dev.livingseasons.world.Breeding.init();
		ChunkMemory.init();
		CatchUp.init();
		Dunes.init();
		SeasonEngine.init();
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("drifting_leaf"), DRIFTING_LEAF);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("snow_streak"), SNOW_STREAK);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("wind_line"), WIND_LINE);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("mist"), MIST);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("footprint"), FOOTPRINT);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("snow_powder"), SNOW_POWDER);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("moon_dust"), MOON_DUST);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("swept"), SWEPT);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("hot_air"), HOT_AIR);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("room_smoke"), ROOM_SMOKE);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("sand_streak"), SAND_STREAK);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("hailstone"), HAILSTONE);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("rainbow"), RAINBOW);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("aurora"), AURORA);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("funnel"), FUNNEL);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("debris"), DEBRIS);
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("devil_dust"), DEVIL_DUST);
		PayloadTypeRegistry.playS2C().register(TornadoPayload.TYPE, TornadoPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(dev.livingseasons.net.TopplePayload.TYPE, dev.livingseasons.net.TopplePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SeasonPayload.TYPE, SeasonPayload.CODEC);

		// Something green for the winter: spruces mixed into the woods that go bare, and a few out in the open.
		spruces("spruce_in_forests", Biomes.FOREST, Biomes.FLOWER_FOREST, Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.DARK_FOREST, Biomes.WINDSWEPT_FOREST);
		spruces("spruce_in_the_open", Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.CHERRY_GROVE, Biomes.WINDSWEPT_HILLS, Biomes.SWAMP);

		CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> SeasonCommands.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(SeasonEngine::start);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			SeasonEngine.stop();
			dev.livingseasons.feral.Ferals.stop();
			dev.livingseasons.arms.Missile.clear();
			dev.livingseasons.arms.Senses.clear();
			SeasonConfig.leave();
		});
		ServerTickEvents.START_SERVER_TICK.register(server -> CatchUp.tickStarts());
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			for (var player : level.players()) {
				dev.livingseasons.block.HeldLightBlock.follow(level, player);
				if (player.tickCount % 20 == 1) dev.livingseasons.age.Ages.tell(player);
				if (player.tickCount % 20 == 11) {
					dev.livingseasons.item.Cozy.tick(level, player);
					dev.livingseasons.beast.Giants.keep(player);
					dev.livingseasons.care.Wounds.tick(level, player);
				}
			}
			dev.livingseasons.arms.Missile.tick(level);
			dev.livingseasons.arms.Arms.tick(level);
			dev.livingseasons.arms.Senses.tick(level);
			dev.livingseasons.lab.Nukes.tick(level);
			dev.livingseasons.lab.Radiation.tick(level);
			if (level.dimension() == ServerLevel.OVERWORLD) {
				SeasonEngine.tick(level);
				dev.livingseasons.beast.Beasts.tick(level);
				dev.livingseasons.feral.Ferals.tick(level);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> dev.livingseasons.item.Cozy.left(handler.player));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayNetworking.send(handler.player, SeasonPayload.of(SeasonClock.current));
			ServerPlayNetworking.send(handler.player, TornadoPayload.of(Tornado.current));
		});

		// "Deep enough to land in."
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			!(source.is(DamageTypeTags.IS_FALL) && entity.level() instanceof ServerLevel level && FallLeaves.cushions(level, entity)));

		// One lightning strike on yellow grass is all it takes.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof LightningBolt && !entity.getTags().contains(SeasonEngine.HARMLESS) && level.dimension() == ServerLevel.OVERWORLD) {
				BlockPos at = entity.blockPosition();
				// A lightning rod takes it down into the ground.
				if (Rods.caught(level, at)) return;
				SeasonEngine.later(3, () -> Wildfire.ignite(level, at.getX(), at.getZ(), 2));
			}
		});

		// Bone meal can't beat winter either.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			BlockPos pos = hit.getBlockPos();
			var held = player.getItemInHand(hand);
			// Nor does anything take root in frozen ground.
			boolean sowing = held.getItem() instanceof BlockItem seed && seed.getBlock().defaultBlockState().is(BlockTags.CROPS) && level.getBlockState(pos).is(Blocks.FARMLAND);
			if (!sowing && !held.is(Items.BONE_MEAL) && !held.is(dev.livingseasons.lab.Chemistry.FERTILIZER) || level.dimension() != ServerLevel.OVERWORLD
				|| dev.livingseasons.age.Ages.winterFields(player) || !Seasonal.is(level.getBiome(pos).value()) || !SeasonClock.current.dormant(pos.getY())) return InteractionResult.PASS;
			player.displayClientMessage(Component.translatable("living_seasons.winter.frozen"), true);
			return InteractionResult.FAIL;
		});
	}

	@SafeVarargs
	private static void spruces(String feature, ResourceKey<Biome>... biomes) {
		BiomeModifications.addFeature(BiomeSelectors.includeByKey(biomes), GenerationStep.Decoration.VEGETAL_DECORATION, ResourceKey.create(Registries.PLACED_FEATURE, id(feature)));
	}
}
