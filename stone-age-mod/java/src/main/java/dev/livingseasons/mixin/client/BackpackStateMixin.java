package dev.livingseasons.mixin.client;

import dev.livingseasons.client.BackpackLayer;
import dev.livingseasons.client.WornLayer;
import dev.livingseasons.item.Backpack;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Who wears a backpack, or something over a shoulder. It covers a cape. */
@Mixin(AvatarRenderer.class)
public class BackpackStateMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void livingSeasons$backpack(Avatar who, AvatarRenderState s, float partial, CallbackInfo info) {
		boolean worn = who instanceof Player p && !Backpack.worn(p).isEmpty();
		s.setData(BackpackLayer.WORN, worn);
		s.setData(BackpackLayer.CHUTE, worn ? Backpack.chute(Backpack.worn((Player) who)) : null);
		int[] over = who instanceof Player p ? WornLayer.codes(p, worn) : null;
		s.setData(WornLayer.WORN, over);
		if (worn || over != null && over[0] + over[1] + over[2] > 0) s.showCape = false;
		s.setData(dev.livingseasons.client.Harness.REINS, who.getVehicle() instanceof dev.livingseasons.drive.Cart c && c.hitched() && c.getFirstPassenger() == who);
		// On a chariot one stands.
		if (who.getVehicle() instanceof dev.livingseasons.drive.Cart c && c.isChariot()) s.isPassenger = false;
	}
}
