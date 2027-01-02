package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws the slot for the back, and the slots of the backpack above those of the pockets while there is one on it. */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends AbstractContainerScreen<InventoryMenu> {
	@Unique
	private boolean livingSeasons$shown;

	private InventoryScreenMixin(InventoryMenu menu, Inventory pockets, Component title) {
		super(menu, pockets, title);
	}

	@Inject(method = "containerTick", at = @At("TAIL"))
	private void livingSeasons$fit(CallbackInfo info) {
		if (Backpack.shown(menu) == livingSeasons$shown || minecraft.screen != (Object) this) return;
		livingSeasons$shown = !livingSeasons$shown;
		resize(width, height);
	}

	/** The recipe book's button moves along with everything else. */
	@Inject(method = "getRecipeBookButtonPosition", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$button(CallbackInfoReturnable<ScreenPosition> info) {
		info.setReturnValue(new ScreenPosition(info.getReturnValue().x(), topPos + 61));
	}

	@Inject(method = "renderBg", at = @At("TAIL"))
	private void livingSeasons$rows(GuiGraphics g, float partial, int mouseX, int mouseY, CallbackInfo info) {
		// The frame of the slot for the shield again, one higher.
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos + 76, topPos + 43, 76, 61, 18, 18, 256, 256);
		// And for the shoulders above it.
		for (int y : new int[]{7, 25}) g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos + 76, topPos + y, 76, 61, 18, 18, 256, 256);
		if (!Backpack.shown(menu)) return;
		// Room for a title, the three rows of the pockets, the same again, and the hotbar.
		livingSeasons$bare(g, 83, 8);
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos, topPos + 91, 0, 83, imageWidth, 54, 256, 256);
		livingSeasons$bare(g, 145, 12);
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos, topPos + 157, 0, 83, imageWidth, 83, 256, 256);
	}

	/** The empty panel, from one line of it. */
	@Unique
	private void livingSeasons$bare(GuiGraphics g, int y, int lines) {
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos, topPos + y, 0, 81, imageWidth, lines, imageWidth, 1, 256, 256);
	}

	@Inject(method = "renderLabels", at = @At("TAIL"))
	private void livingSeasons$titles(GuiGraphics g, int mouseX, int mouseY, CallbackInfo info) {
		if (!Backpack.shown(menu)) return;
		String pack = menu.slots.get(Backpack.BACK).getItem().getHoverName().getString();
		g.drawString(font, font.plainSubstrByWidth(pack, 160), 8, 81, 0xFF404040, false);
		g.drawString(font, playerInventoryTitle, 8, 147, 0xFF404040, false);
	}
}
