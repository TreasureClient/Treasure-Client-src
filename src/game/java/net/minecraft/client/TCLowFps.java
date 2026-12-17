package net.minecraft.client;

import net.lax1dude.eaglercraft.EagRuntime;
import net.minecraft.util.text.TextComponentString;

/**
 * Treasure Client: when the frame rate stays under 15 for 3 seconds while you play, says in chat
 * what is holding it down, so a slow moment explains itself without .lag or screenshots:
 * one of the frame rate settings (Dynamic FPS, FPS Reducer, Pause When Unfocused, the frame
 * limit), or how long each frame takes and where (game logic, drawing, browser/GPU), with the
 * device speed and the server messages waiting. At most once a minute.
 */
public final class TCLowFps {

	public static final int NONE = 0, BACKGROUND = 1, IDLE = 2, PAUSED = 3, FRAME_LIMIT = 4;
	/** Which frame rate limit the last frame used (Minecraft.updateDisplay / runGameLoop). */
	public static int limiter;

	private static int lowSeconds;
	private static String parts = "";
	private static long lastSaid = -60000L;
	// this second's frames
	private static long secFrames, secTotal, secLogicNs, secDrawNs, secMax;
	private static int[] limiterSeconds = new int[5];

	private TCLowFps() {
	}

	/** Every frame that .lag sees: its length in ms and the game's own logic and drawing time. */
	public static void frame(long totalMs, long logicNs, long drawNs) {
		if (totalMs < 0L || totalMs > 60000L) {
			return;
		}
		++secFrames;
		secTotal += totalMs;
		secLogicNs += logicNs;
		secDrawNs += drawNs;
		if (totalMs > secMax) secMax = totalMs;
	}

	/** Once a second, with that second's frame count. */
	public static void second(Minecraft mc, int fps) {
		parts = TCLagMonitor.takeSecondParts();
		try {
			second0(mc, fps);
		} catch (Throwable t) {
		}
		secFrames = secTotal = secLogicNs = secDrawNs = secMax = 0L;
	}

	private static void second0(Minecraft mc, int fps) {
		if (mc.world == null || mc.player == null || fps >= 15) {
			lowSeconds = 0;
			java.util.Arrays.fill(limiterSeconds, 0);
			return;
		}
		if (limiter >= 0 && limiter < limiterSeconds.length) ++limiterSeconds[limiter];
		if (++lowSeconds < 3) {
			return;
		}
		long now = EagRuntime.steadyTimeMillis();
		if (now - lastSaid < 60000L) {
			return;
		}
		lastSaid = now;
		int most = NONE;
		for (int i = 1; i < limiterSeconds.length; i++) if (limiterSeconds[i] > limiterSeconds[most]) most = i;
		String why;
		switch (most) {
		case BACKGROUND:
			why = "Dynamic FPS thought the window wasn't in use (window focused: "
					+ net.lax1dude.eaglercraft.Display.isActive() + "). Click the game or press a key.";
			break;
		case IDLE:
			why = "FPS Reducer thought you were AFK.";
			break;
		case PAUSED:
			why = "Pause When Unfocused paused the game (window focused: "
					+ net.lax1dude.eaglercraft.Display.isActive() + ").";
			break;
		case FRAME_LIMIT:
			why = "your Max Framerate setting is " + mc.gameSettings.limitFramerate + ".";
			break;
		default:
			long n = Math.max(1L, secFrames);
			long avg = secTotal / n, logic = secLogicNs / n / 1000000L, draw = secDrawNs / n / 1000000L;
			long browser = Math.max(0L, avg - logic - draw);
			String big = browser >= logic && browser >= draw ? "the browser/GPU (graphics chip, memory cleanup or heat)"
					: (logic >= draw ? "game logic (server messages, mobs, the world)" : "drawing the world");
			why = "each frame takes " + avg + "ms (game logic " + logic + ", drawing " + draw + ", browser/GPU " + browser
					+ ", worst " + secMax + "ms). Most of it is " + big + (parts.isEmpty() ? "" : " [" + parts + "]")
					+ ". Device speed " + TCHeat.speed() + "%"
					+ (packetsWaiting() >= 0 ? ", server messages waiting " + packetsWaiting() : "") + ".";
		}
		mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
				"\u00a7e[Treasure Client] \u00a7fLow FPS (" + fps + " for " + lowSeconds + "s): \u00a77" + why));
	}

	private static int packetsWaiting() {
		try {
			Minecraft mc = Minecraft.getMinecraft();
			if (mc.player != null && mc.player.connection != null && mc.player.connection
					.getNetworkManager() instanceof net.lax1dude.eaglercraft.socket.WebSocketNetworkManager) {
				return ((net.lax1dude.eaglercraft.socket.WebSocketNetworkManager) mc.player.connection
						.getNetworkManager()).tcBacklogSize();
			}
		} catch (Throwable t) {
		}
		return -1;
	}
}
