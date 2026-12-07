package net.treasureclient.feature;

import net.treasureclient.compat.V;
import net.minecraft.client.Minecraft;
import net.treasureclient.TreasureClient;
import net.treasureclient.core.Config;

/**
 * Zoom: hold the Zoom key (C by default) to zoom in. Strength (zoomLevel, 10-80, default 30) works the
 * same as in the browser client: higher = closer. The view is narrowed to 9/Strength of its normal
 * width, so 30 is about 3.3x closer, 80 about 9x and 10 just a little.
 *
 * 1.6: the zoom used to be worked out from the field of view handed in, and Minecraft asks for the
 * field of view more than once a frame with different values (the world, your hand). With Smooth zoom
 * those pulled the one zoom amount back and forth, so the view went in and out a bit. Strength was a
 * field of view in degrees, so a bigger number zoomed less.
 */
public final class Zoom {
    private Zoom() {}

    private static float current = 1f;
    private static long last = System.nanoTime();

    /** How much of the normal view is left while zoomed (1 = no zoom). */
    public static float factor(int strength) {
        return 9f / Math.max(10, Math.min(80, strength));
    }

    public static float apply(float fov) {
        Config c = Config.get();
        boolean held = c.on("zoom") && TreasureClient.ZOOM_KEY.isDown() && V.screen() == null;
        float target = held ? factor(c.num("zoomLevel", 30)) : 1f;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f); // the second ask in the same frame moves it ~0
        last = now;
        if (c.flag("smoothZoom", false)) {
            current += (target - current) * Math.min(1f, dt * 12f);
            if (Math.abs(target - current) < 0.001f) current = target;
        } else {
            current = target;
        }
        return fov * current;
    }
}
