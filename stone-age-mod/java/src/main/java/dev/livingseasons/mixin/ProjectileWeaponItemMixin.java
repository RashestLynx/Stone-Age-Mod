package dev.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.livingseasons.arms.Quiver;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.spongepowered.asm.mixin.Mixin;

/** What is shot out of a quiver is then gone from it. */
@Mixin(ProjectileWeaponItem.class)
public class ProjectileWeaponItemMixin {
	@WrapMethod(method = "useAmmo")
	private static ItemStack stoneAge$quiver(ItemStack bow, ItemStack arrows, LivingEntity who, boolean free, Operation<ItemStack> use) {
		boolean elsewhere = who instanceof Player p && !p.level().isClientSide() && !Quiver.inPockets(p, arrows);
		ItemStack shot = use.call(bow, arrows, who, free);
		if (elsewhere && !shot.isEmpty() && !shot.has(DataComponents.INTANGIBLE_PROJECTILE)) Quiver.shot((Player) who, shot);
		return shot;
	}
}
