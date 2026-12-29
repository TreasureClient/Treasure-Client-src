package net.minecraft.client.gui;

import java.io.IOException;

import net.lax1dude.eaglercraft.EagRuntime;

/**
 * Treasure Client: an empty screen opened while the Right Shift screen or the mod menu is
 * up. It freezes the game (no movement or attacks, the mouse is free, singleplayer pauses)
 * without showing the pause menu. The overlay draws everything on top of it.
 */
public class GuiTreasureFreeze extends GuiScreen {

	protected void keyTyped(char typedChar, int keyCode) throws IOException {
		if (keyCode == 1) {
			// Escape reached the game: close and tell the overlay (it closes its screen too)
			this.mc.displayGuiScreen((GuiScreen) null);
			EagRuntime.setStorage("tcpause", new byte[] { 4 });
		}
	}

	public void drawScreen(int mouseX, int mouseY, float partialTicks) {
		// nothing: the world stays visible behind the overlay
	}

	/**
	 * 1.7 Looks: while the Look editor shows your game live, singleplayer keeps running (so the
	 * swing, the animations and the sky move) instead of pausing. You still can't move or attack.
	 */
	public static boolean live;
	private static int liveTick;

	public boolean doesGuiPauseGame() {
		return !live;
	}

	/** Every other game tick: the Look editor's live flag and its Swing button (tclook, tclookact). */
	public static void liveTick(net.minecraft.client.Minecraft mc) {
		if (++liveTick < 2) {
			return;
		}
		liveTick = 0;
		try {
			byte[] l = EagRuntime.getStorage("tclook");
			live = l != null && l.length > 0 && l[0] == 1 && mc.currentScreen instanceof GuiTreasureFreeze;
			if (!live) {
				return;
			}
			byte[] a = EagRuntime.getStorage("tclookact");
			if (a != null && a.length > 0 && a[0] == 1) {
				EagRuntime.setStorage("tclookact", new byte[] { 0 });
				net.minecraft.client.entity.EntityPlayerSP p = mc.player;
				if (p != null) {
					// a swing on your screen only (no packet: the server never sees it)
					p.swingProgressInt = -1;
					p.isSwingInProgress = true;
					p.swingingHand = net.minecraft.util.EnumHand.MAIN_HAND;
				}
			}
		} catch (Throwable t) {
			live = false;
		}
	}
}
