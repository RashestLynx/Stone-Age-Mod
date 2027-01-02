package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.arms.AmmoBox;
import dev.livingseasons.arms.Bag;
import dev.livingseasons.arms.Quiver;
import dev.livingseasons.arms.Worn;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What somebody has over their shoulders, and a bag on the back. The shapes are those of tools/gen_worn.py. */
public class WornLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	/** What is on the right shoulder, the left one and the back, as codes, and whether there is anything on the back. */
	public static final RenderStateDataKey<int[]> WORN = RenderStateDataKey.create(() -> "living_seasons:worn");
	private static final ModelLayerLocation SHAPE = new ModelLayerLocation(LivingSeasons.id("worn"), "main");
	private static final Identifier SKIN = LivingSeasons.id("textures/entity/worn.png");
	private static final List<String> KINDS = List.of("quiver", "box", "bag1", "bag2", "bag3", "bag4");
	private static final int WITH_ARROWS = 7;

	private static class Thing extends EntityModel<AvatarRenderState> {
		Thing(ModelPart root) {
			super(root);
		}
	}

	private final Map<String, Thing> things = new HashMap<>();

	private WornLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, ModelPart shape) {
		super(parent);
		for (String n : KINDS) things.put(n, new Thing(shape.getChild(n)));
		for (String n : List.of("arrows", "strap")) things.put(n, new Thing(shape.getChild(n)));
	}

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(SHAPE, WornLayer::shapes);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> r) helper.register(new WornLayer(r, context.bakeLayer(SHAPE)));
		});
	}

	private static LayerDefinition shapes() {
		MeshDefinition mesh = new MeshDefinition();
		var root = mesh.getRoot();
		root.addOrReplaceChild("quiver", CubeListBuilder.create().texOffs(0, 0).addBox(-2, 0, -2, 4, 10, 4).texOffs(0, 14).addBox(-2.5F, -0.5F, -2.5F, 5, 2, 5), PartPose.ZERO);
		root.addOrReplaceChild("arrows", CubeListBuilder.create().texOffs(20, 0).addBox(-1.4F, -4.5F, -0.6F, 1, 5, 1).texOffs(24, 0).addBox(0.4F, -5, -1.2F, 1, 5, 1).texOffs(28, 0).addBox(-0.3F, -4, 0.5F, 1, 5, 1), PartPose.ZERO);
		root.addOrReplaceChild("strap", CubeListBuilder.create().texOffs(32, 0).addBox(-0.5F, -7, -0.5F, 1, 14, 1), PartPose.ZERO);
		root.addOrReplaceChild("box", CubeListBuilder.create().texOffs(36, 0).addBox(-3.5F, 0, -2, 7, 4, 4), PartPose.ZERO);
		for (int i = 0; i < 4; i++) root.addOrReplaceChild("bag" + (i + 1), CubeListBuilder.create().texOffs(20 * i, 24).addBox(-3.5F, 0, -1.5F, 7, 8, 3).texOffs(12 * i, 36).addBox(-2.5F, 3.5F, 1.5F, 5, 4, 1), PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	private static int code(ItemStack s) {
		if (s.getItem() instanceof Quiver) return s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().findAny().isPresent() ? WITH_ARROWS : 1;
		if (s.getItem() instanceof AmmoBox) return 2;
		return s.getItem() instanceof Bag b ? 3 + Math.min(b.rows - 1, 3) : 0;
	}

	public static int[] codes(Player p, boolean pack) {
		int behind = code(Worn.get(p, Worn.BACK));
		return new int[]{code(Worn.get(p, Worn.RIGHT)), code(Worn.get(p, Worn.LEFT)), behind, pack || behind > 0 ? 1 : 0};
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yaw, float pitch) {
		int[] worn = s.getDataOrDefault(WORN, null);
		if (s.isInvisible || worn == null) return;
		pose.pushPose();
		getParentModel().body.translateAndRotate(pose);
		for (int i = 0; i < 3; i++) {
			if (worn[i] == 0) continue;
			int side = i == Worn.RIGHT ? -1 : i == Worn.LEFT ? 1 : 0;
			boolean quiver = worn[i] == 1 || worn[i] == WITH_ARROWS;
			// Beside what is on the back, if anything is.
			float x = side * (worn[3] == 1 ? 6.5F : 3);
			if (side != 0) draw("strap", pose, out, light, s, 0, 6, -2.3F, side * 32, 1);
			if (quiver) {
				draw("quiver", pose, out, light, s, x, side == 0 ? 0 : -1, 4.7F, side * 8, 1);
				if (worn[i] == WITH_ARROWS) draw("arrows", pose, out, light, s, x, side == 0 ? 0 : -1, 4.7F, side * 8, 1);
			} else if (side != 0) draw(KINDS.get(worn[i] - 1), pose, out, light, s, x, 5, 3.4F, 0, 0.6F);
			else draw(KINDS.get(worn[i] - 1), pose, out, light, s, 0, 1.5F, worn[i] == 2 ? 4.2F : 3.7F, 0, 1);
		}
		pose.popPose();
	}

	private void draw(String what, PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float x, float y, float z, float turn, float size) {
		pose.pushPose();
		pose.translate(x / 16, y / 16, z / 16);
		pose.mulPose(Axis.ZP.rotationDegrees(turn));
		pose.scale(size, size, size);
		renderColoredCutoutModel(things.get(what), SKIN, pose, out, light, s, -1, 1);
		pose.popPose();
	}
}
