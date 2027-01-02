package dev.flintfall;

import dev.livingseasons.arms.AmmoBox;
import net.minecraft.server.level.ServerLevel;
import java.util.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Chain and scale armor, slings, blown glass, lights and furniture you can sit on. */
public final class Comfort {
    static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final List<String> GLASS = List.of("leaded_glass", "amber_leaded_glass", "rose_leaded_glass", "moss_leaded_glass", "sea_leaded_glass");
    public static final List<String> LIGHTS = List.of("brass_chandelier", "antler_chandelier", "candle_sconce", "glass_lamp");
    static {
        for (String m : Smithing.HARD) {
            ToolMaterial t = Smithing.tierOf(m); int k = m.equals("steel") ? 2 : m.equals("copper") ? 0 : 1;
            Flintfall.ITEMS.registerSimpleItem(m + "_links"); Flintfall.ITEMS.registerSimpleItem(m + "_scales");
            var chain = Flintfall.metalArmor(m + "_chain", 1 + k / 2, 3 + k, 3 + k / 2, 1, m); var scale = Flintfall.metalArmor(m + "_scale", 2 + k / 2, 5 + k, 4 + k, 1 + k, m);
            for (var a : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) {
                Flintfall.ITEMS.registerItem(m + "_chain_" + a.getName(), p -> new Item(p.humanoidArmor(chain, a).durability(a.getDurability(8 + t.durability() / 60))));
                Flintfall.ITEMS.registerItem(m + "_scale_" + a.getName(), p -> new Item(p.humanoidArmor(scale, a).durability(a.getDurability(12 + t.durability() / 45))));
            }
        }
        for (var a : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) Flintfall.ITEMS.registerItem("wool_" + a.getName(), p -> new Item(p.humanoidArmor(Flintfall.WOOL_ARMOR, a).durability(a.getDurability(6))));
        Flintfall.ITEMS.registerItem("sling", p -> new Sling(p.durability(160)));
        for (String n : List.of("raw_glass_gob", "glass_gob", "antler")) Flintfall.ITEMS.registerSimpleItem(n);
        for (String g : GLASS) Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(g, () -> new TransparentBlock(Reg.props().strength(.4f).sound(SoundType.GLASS).noOcclusion().isValidSpawn((a, b, c, d) -> false).isSuffocating((a, b, c) -> false).isViewBlocking((a, b, c) -> false))));
        for (String n : LIGHTS) Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(n, () -> new Fixture(n, Reg.props().mapColor(MapColor.GOLD).strength(.8f).sound(SoundType.LANTERN).noOcclusion().noCollision().lightLevel(s -> n.equals("candle_sconce") ? 12 : 15))));
    }
    static void init() {}

    // ---- lights ----
    public static class Fixture extends Block {
        final String kind;
        Fixture(String k, Properties p) { super(p); kind = k; registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            Direction f = c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection().getOpposite(); BlockState s = defaultBlockState().setValue(FACING, f); return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
        }
        Direction support(BlockState s) { return kind.endsWith("chandelier") ? Direction.UP : kind.equals("candle_sconce") ? s.getValue(FACING).getOpposite() : Direction.DOWN; }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { Direction d = support(s); return Block.canSupportCenter(l, p.relative(d), d.getOpposite()); }
        @Override protected BlockState updateShape(BlockState s, LevelReader l, net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos p, Direction d, BlockPos np, BlockState n, RandomSource rnd) { return d == support(s) && !canSurvive(s, l, p) ? Blocks.AIR.defaultBlockState() : s; }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind.endsWith("chandelier") ? box(1, 2, 1, 15, 16, 15) : box(4, 0, 4, 12, 12, 12); }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (r.nextInt(4) == 0 && kind.endsWith("chandelier")) l.addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_FLAME, p.getX() + (r.nextBoolean() ? .15 : .85), p.getY() + .62, p.getZ() + (r.nextBoolean() ? .15 : .85), 0, 0, 0); }
    }

    // ---- sling ----
    /** Hold and let go to hurl a loose stone from your pockets or an Ammo Box. */
    static class Sling extends Item {
        Sling(Properties p) { super(p); }
        @Override public ItemUseAnimation getUseAnimation(ItemStack s) { return ItemUseAnimation.BOW; }
        @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 72000; }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (!AmmoBox.has(p, Flintfall.item("loose_stone"))) { if (!l.isClientSide()) p.displayClientMessage(Flintfall.msg("no_stones"), true); return InteractionResult.FAIL; }
            p.startUsingItem(h); return InteractionResult.CONSUME;
        }
        @Override public boolean releaseUsing(ItemStack s, Level l, LivingEntity e, int left) {
            if (!(e instanceof Player p) || l.isClientSide()) return false; int held = Math.min(25, getUseDuration(s, e) - left); if (held < 8 || AmmoBox.take(p, Flintfall.item("loose_stone"), 1) < 1) return false;
            SpearEntity t = new SpearEntity(l, p, new ItemStack(Flintfall.item("loose_stone")), 2 + held / 10f); t.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, .7f + held * .05f, 1.5f);
            if (p.hasInfiniteMaterials()) t.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            l.addFreshEntity(t); s.hurtAndBreak(1, p, (p.getUsedItemHand()).asEquipmentSlot()); l.playSound(null, p, SoundEvents.WITCH_THROW, SoundSource.PLAYERS, .7f, .8f);
            return true;
        }
    }
    private Comfort() {}
}
