package dev.livingseasons.mixin;

import dev.livingseasons.arms.Bag;
import dev.livingseasons.arms.Quiver;
import dev.livingseasons.arms.Worn;
import dev.livingseasons.item.Backpack;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A slot for the back, and those of the backpack on it. */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractContainerMenu {
	private InventoryMenuMixin(MenuType<?> type, int id) {
		super(type, id);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void livingSeasons$back(Inventory pockets, boolean active, Player player, CallbackInfo info) {
		Backpack.Back back = new Backpack.Back(player);
		addSlot(new Backpack.BackSlot(back));
		for (int i = 0; i < Backpack.SLOTS; i++) addSlot(new Backpack.PackSlot(back, i));
		addSlot(new Worn.ShoulderSlot(player, Worn.RIGHT));
		addSlot(new Worn.ShoulderSlot(player, Worn.LEFT));
	}

	/** A right click with an empty hand opens what is worn. Only after this click is over: it still belongs to this window. */
	@Override
	public void clicked(int at, int button, ClickType type, Player p) {
		if (type == ClickType.PICKUP && button == 1 && (at == Backpack.BACK || at == Worn.SLOTS || at == Worn.SLOTS + 1) && getCarried().isEmpty() && slots.get(at).getItem().getItem() instanceof Bag) {
			ItemStack bag = slots.get(at).getItem();
			if (p instanceof ServerPlayer s) s.level().getServer().schedule(new TickTask(s.level().getServer().getTickCount(), () -> Worn.open(s, bag)));
			return;
		}
		super.clicked(at, button, type, p);
	}

	/** Shift-click puts a backpack or a quiver on, and what no longer fits in the pockets into the backpack. */
	@Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$wear(Player player, int at, CallbackInfoReturnable<ItemStack> info) {
		Slot from = slots.get(at), back = slots.get(Backpack.BACK);
		if (at < Backpack.BACK && from.getItem().getItem() instanceof Quiver && from.mayPickup(player)) {
			for (int i = Worn.SLOTS; i < Worn.SLOTS + 2; i++) {
				Slot shoulder = slots.get(i);
				ItemStack quiver = from.getItem();
				if (shoulder.hasItem() || !shoulder.mayPlace(quiver)) continue;
				from.setByPlayer(ItemStack.EMPTY);
				shoulder.setByPlayer(quiver);
				from.onTake(player, quiver);
				info.setReturnValue(ItemStack.EMPTY);
				return;
			}
		}
		if (at >= Backpack.BACK || !from.getItem().is(Backpack.BACKPACK) || back.hasItem() || !from.mayPickup(player)) return;
		ItemStack pack = from.getItem();
		from.setByPlayer(ItemStack.EMPTY);
		back.setByPlayer(pack);
		from.onTake(player, pack);
		info.setReturnValue(ItemStack.EMPTY);
	}

	@Inject(method = "quickMoveStack", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$stow(Player player, int at, CallbackInfoReturnable<ItemStack> info) {
		if (!info.getReturnValue().isEmpty() || at < InventoryMenu.INV_SLOT_START || at >= InventoryMenu.USE_ROW_SLOT_END) return;
		Slot from = slots.get(at);
		if (!from.hasItem() || !Backpack.shown(this)) return;
		ItemStack rest = from.getItem();
		if (!moveItemStackTo(rest, Backpack.FIRST, Backpack.END, false)) return;
		if (rest.isEmpty()) from.setByPlayer(ItemStack.EMPTY);
		else from.setChanged();
	}
}
