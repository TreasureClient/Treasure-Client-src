package net.treasureclient.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.treasureclient.compat.Gfx;
import net.treasureclient.compat.V;
import net.treasureclient.core.Config;

/**
 * Saturation Display: a see-through gold overlay on each drumstick of the food bar that still has
 * saturation (the hidden food you burn before hunger drops). It covers exactly the drumstick's meat,
 * the same pixels as Minecraft's own food icons: a whole drumstick for 2 points, the half icon for 1.
 */
public final class Saturation {
    private Saturation() {}

    private static final int GOLD = 0xB8FFC42E;

    /** Minecraft's hud/food_full and hud/food_half sprites (9 x 9): per row, the first and last filled column (-1 = none). */
    private static final int[][] FULL = {{-1, -1}, {2, 3}, {1, 4}, {1, 5}, {2, 5}, {3, 5}, {6, 6}, {7, 7}, {-1, -1}};
    private static final int[][] HALF = {{-1, -1}, {3, 3}, {2, 4}, {3, 5}, {3, 5}, {4, 5}, {6, 6}, {7, 7}, {-1, -1}};

    public static void draw() {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || V.hudHidden() || !Config.get().on("satDisplay")) return;
        if (mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return; // no food bar in creative/spectator
        if (p.getVehicle() instanceof LivingEntity) return; // the mount's hearts take the food bar's place
        float sat = p.getFoodData().getSaturationLevel();
        if (sat <= 0) return; // (with no saturation the bar may shake; then there's nothing to draw anyway)
        var win = mc.getWindow();
        int right = win.getGuiScaledWidth() / 2 + 91, y = win.getGuiScaledHeight() - 39;
        for (int i = 0; i < 10; i++) {
            float v = sat - i * 2;
            if (v < 0.5f) break;
            int x = right - i * 8 - 9;
            int[][] mask = v >= 1.5f ? FULL : HALF;
            for (int r = 0; r < 9; r++) {
                if (mask[r][0] < 0) continue;
                Gfx.fill(x + mask[r][0], y + r, x + mask[r][1] + 1, y + r + 1, GOLD);
            }
        }
    }
}
