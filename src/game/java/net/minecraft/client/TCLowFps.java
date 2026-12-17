package net.minecraft.client;

import net.lax1dude.eaglercraft.EagRuntime;
import net.minecraft.util.text.TextComponentString;

/**
 * Treasure Client: explains low FPS. Every second of play (in a world, no menu or chat open) it
 * notes the frame rate and what each frame was spent on: one of the frame rate settings
 * (Dynamic FPS, FPS Reducer, Pause When Unfocused, the frame limit), or how long each frame took
 * and where (game logic, drawing, browser/GPU, and the biggest parts), with the device speed and
 * the server messages waiting.
 * <ul>
 * <li>When FPS stays under 20 for 2 seconds it says so in chat (at most once a minute).</li>
 * <li>".why" in chat shows the slowest second of the last 20 seconds of play, so it works even
 * after opening chat, which itself changes the frame rate.</li>
 * </ul>
 */
public final class TCLowFps {

	public static final int NONE = 0, BACKGROUND = 1, IDLE = 2, PAUSED = 3, FRAME_LIMIT = 4;
	/** Which frame rate limit the last frame used (Minecraft.updateDisplay / runGameLoop). */
	public static int limiter;

	private static int lowSeconds;
	private static long lastSaid = Long.MIN_VALUE / 2;
	// this second's frames
	private static long secFrames, secTotal, secLogicNs, secDrawNs, secMax;
	private static int[] limiterFrames = new int[5];
	// the last 20 seconds of play: fps, when, and what it was spent on
	private static final int KEEP = 20;
	private static final int[] histFps = new int[KEEP];
	private static final long[] histAt = new long[KEEP];
	private static final String[] histWhy = new String[KEEP];
	private static int histPos;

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

	/** Every frame (Minecraft.runGameLoop): which limit it used. */
	public static void countLimiter() {
		if (limiter >= 0 && limiter < limiterFrames.length) ++limiterFrames[limiter];
	}

	/** Once a second, with that second's frame count. */
	public static void second(Minecraft mc, int fps) {
		String parts = TCLagMonitor.takeSecondParts();
		try {
			second0(mc, fps, parts);
		} catch (Throwable t) {
		}
		secFrames = secTotal = secLogicNs = secDrawNs = secMax = 0L;
		java.util.Arrays.fill(limiterFrames, 0);
	}

	private static void second0(Minecraft mc, int fps, String parts) {
		if (mc.world == null || mc.player == null || mc.currentScreen != null) {
			lowSeconds = 0;
			return;
		}
		long now = EagRuntime.steadyTimeMillis();
		String why = describe(mc, parts);
		histFps[histPos] = fps;
		histAt[histPos] = now;
		histWhy[histPos] = why;
		histPos = (histPos + 1) % KEEP;
		if (fps >= 20) {
			lowSeconds = 0;
			return;
		}
		if (++lowSeconds < 2 || now - lastSaid < 60000L) {
			return;
		}
		lastSaid = now;
		mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
				"\u00a7e[Treasure Client] \u00a7fLow FPS (" + fps + " for " + lowSeconds + "s): \u00a77" + why
						+ " \u00a78(type .why for more)"));
	}

	private static String describe(Minecraft mc, String parts) {
		int most = NONE;
		for (int i = 1; i < limiterFrames.length; i++) if (limiterFrames[i] > limiterFrames[most]) most = i;
		String setting = null;
		switch (most) {
		case BACKGROUND:
			setting = "Dynamic FPS thought the window wasn't in use";
			break;
		case IDLE:
			setting = "FPS Reducer thought you were AFK";
			break;
		case PAUSED:
			setting = "Pause When Unfocused paused the game";
			break;
		case FRAME_LIMIT:
			setting = "Max Framerate " + mc.gameSettings.limitFramerate;
			break;
		}
		long n = Math.max(1L, secFrames);
		long avg = secTotal / n, logic = secLogicNs / n / 1000000L, draw = secDrawNs / n / 1000000L;
		long browser = Math.max(0L, avg - logic - draw);
		String big = browser >= logic && browser >= draw ? "the browser/GPU" : (logic >= draw ? "game logic" : "drawing");
		int waiting = packetsWaiting();
		return "frame " + avg + "ms (logic " + logic + ", drawing " + draw + ", browser/GPU " + browser + ", worst " + secMax
				+ "ms), mostly " + big + (parts.isEmpty() ? "" : " [" + parts + "]")
				+ (setting != null ? "; limit: " + setting : "") + "; speed " + TCHeat.speed() + "%"
				+ (waiting >= 0 ? ", messages waiting " + waiting : "") + ", window focused "
				+ net.lax1dude.eaglercraft.Display.isActive() + ".";
	}

	/** ".why": the slowest seconds of the last 20 seconds of play. */
	public static void printWhy(Minecraft mc) {
		long now = EagRuntime.steadyTimeMillis();
		int[] order = new int[KEEP];
		int c = 0;
		for (int i = 0; i < KEEP; i++) {
			if (histWhy[i] != null && now - histAt[i] <= 25000L) order[c++] = i;
		}
		if (c == 0) {
			mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
					"\u00a7e[Treasure Client] \u00a77No play in the last 20 seconds to report (it counts seconds in a world with no menu or chat open)."));
			return;
		}
		// slowest first, at most 3
		for (int a = 0; a < c; a++) for (int b = a + 1; b < c; b++) {
			if (histFps[order[b]] < histFps[order[a]]) { int t = order[a]; order[a] = order[b]; order[b] = t; }
		}
		mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
				"\u00a7e[Treasure Client] \u00a7fSlowest seconds of the last 20 s of play:"));
		for (int k = 0; k < Math.min(3, c); k++) {
			int i = order[k];
			mc.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(
					"\u00a7f" + histFps[i] + " fps, " + ((now - histAt[i]) / 1000L) + "s ago: \u00a77" + histWhy[i]));
		}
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
