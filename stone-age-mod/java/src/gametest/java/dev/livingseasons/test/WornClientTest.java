package dev.livingseasons.test;

import dev.livingseasons.arms.Arms;

import dev.livingseasons.arms.Worn;
import dev.livingseasons.item.Backpack;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** What is worn over the shoulders, in a real window: the slots, a real right click, and how it looks from behind. */
public class WornClientTest implements FabricClientGameTest {
	private static ItemStack full(Item bag, int arrows) {
		ItemStack s = new ItemStack(bag);
		s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.ARROW, arrows))));
		return s;
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			c.getInput().resizeWindow(1280, 720);
			c.waitTicks(40);
			Consumer<Consumer<ServerPlayer>> on = run -> w.getServer().runOnServer(s -> run.accept(s.overworld().players().getFirst()));
			on.accept(p -> {
				p.level().setDayTime(6000);
				BlockPos o = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (BlockPos q : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, -1, 9))) p.level().setBlockAndUpdate(q, Blocks.GRASS_BLOCK.defaultBlockState());
				p.teleportTo(p.level(), o.getX() + 0.5, 200, o.getZ() + 0.5, Set.of(), 0, 5, true);
				p.setGameMode(GameType.SURVIVAL);
				p.getInventory().clearContent();
				Backpack.wear(p, new ItemStack(Backpack.BACKPACK));
				p.getInventory().setItem(0, new ItemStack(Items.BOW));
				p.getInventory().setItem(3, full(Arms.QUIVER, 12));
			});
			c.waitTicks(20);
			c.getInput().pressKey(o -> o.keyInventory);
			c.waitTicks(10);
			c.takeScreenshot("worn-slots-empty");
			c.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, 39, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player));
			c.waitTicks(10);
			c.takeScreenshot("worn-quiver-and-backpack");
			c.runOnClient(mc -> {
				if (!mc.player.inventoryMenu.slots.get(Worn.SLOTS).getItem().is(Arms.QUIVER)) throw new AssertionError("the quiver is not over the shoulder");
			});
			// A real right click on the slot opens the quiver.
			double[] at = c.computeOnClient(mc -> {
				double k = mc.getWindow().getGuiScale();
				return new double[]{((mc.screen.width - 176) / 2 + 77 + 8) * k, ((mc.screen.height - 166) / 2 - Backpack.TALLER / 2 + 8 + 8) * k};
			});
			c.getInput().setCursorPos(at[0], at[1]);
			c.waitTicks(3);
			c.takeScreenshot("worn-tooltip");
			c.getInput().pressMouse(1);
			c.waitTicks(15);
			c.takeScreenshot("worn-quiver-open");
			c.runOnClient(mc -> {
				if (mc.player.containerMenu == mc.player.inventoryMenu || mc.player.containerMenu.getSlot(0).getItem().getCount() != 12) throw new AssertionError("the quiver did not open: " + mc.screen);
			});
			c.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
			c.waitTicks(10);
			// The bow in the hand is drawn with the arrows of the quiver alone.
			c.getInput().holdMouseFor(1, 30);
			c.waitTicks(10);
			on.accept(p -> {
				int n = Worn.get(p, Worn.RIGHT).get(DataComponents.CONTAINER).nonEmptyStream().mapToInt(ItemStack::getCount).sum();
				if (n != 11) throw new AssertionError("one arrow shot out of the quiver, not " + (12 - n));
			});
			c.runOnClient(mc -> {
				mc.options.hideGui = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			});
			c.waitTicks(10);
			c.takeScreenshot("worn-back-quiver-backpack");
			Consumer<ItemStack[]> wear = s -> {
				on.accept(p -> {
					Backpack.wear(p, s[3]);
					for (int i = 0; i < 3; i++) Worn.put(p, i, s[i]);
				});
				c.waitTicks(10);
			};
			ItemStack no = ItemStack.EMPTY;
			wear.accept(new ItemStack[]{full(Arms.QUIVER, 5), no, no, no});
			c.takeScreenshot("worn-back-quiver");
			wear.accept(new ItemStack[]{full(Arms.QUIVER, 5), new ItemStack(Arms.AMMO_BOX), new ItemStack(Arms.BOOK_BAG), no});
			c.takeScreenshot("worn-back-bookbag-box");
			wear.accept(new ItemStack[]{new ItemStack(Arms.BIG_BOOK_BAG), new ItemStack(Arms.QUIVER), new ItemStack(Arms.ARMY_BACKPACK), no});
			c.takeScreenshot("worn-back-army");
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			c.waitTicks(5);
			c.takeScreenshot("worn-front");
			c.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			});
			on.accept(p -> p.setGameMode(GameType.CREATIVE));
			c.waitTicks(5);
			c.getInput().pressKey(o -> o.keyInventory);
			c.waitTicks(10);
			c.takeScreenshot("worn-creative");
			c.setScreen(() -> null);
		}
	}
}
