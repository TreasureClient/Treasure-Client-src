package net.treasureclient.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.treasureclient.core.Config;
import net.treasureclient.core.Mods;

/**
 * Block Outline: colour and thickness of the box around the block you look at, plus the 1.7 block
 * highlight extras (all off by default, the same as the browser client):
 * Fill (see-through sides), Glow (a soft wide halo drawn under the lines) and Pulse (it gently breathes).
 */
public final class Outline {
    private Outline() {}

    /** Minecraft's extra black pass for High Contrast Block Outline: left alone. */
    private static final int CONTRAST = 0xFF000000;

    /** True while our own calls of Minecraft's outline method run (they draw as asked, untouched). */
    public static boolean inside;

    private static boolean on() {
        return Config.get().on("boOn");
    }

    /** The chosen opacity (0..1), breathing between 55% and 100% of it when Pulse is on. */
    private static float alpha() {
        Config cfg = Config.get();
        float a = Math.max(10, Math.min(100, cfg.num("boAlpha", 40))) / 100f;
        if (cfg.flag("boPulse", false)) a *= 0.775f + 0.225f * (float) Math.sin(System.currentTimeMillis() / 1000.0 * Math.PI);
        return a;
    }

    /** True if Block Outline should change this outline (not High Contrast's black pass, not our own calls). */
    public static boolean takesOver(int color, float width) {
        return !inside && on() && !(color == CONTRAST && width == 7f);
    }

    public static boolean glow() {
        return Config.get().flag("boGlow", false);
    }

    public static int color() {
        return Math.round(255 * alpha()) << 24 | Mods.color("boColor");
    }

    /** vanilla = the thickness Minecraft asked for (its own "2"). */
    public static float width(float vanilla) {
        return vanilla * Math.max(1, Math.min(6, Config.get().num("boWidth", 2))) / 2f;
    }

    /** The glow: the same outline, fainter and much wider, drawn first so it sits under the lines. */
    public static int glowColor() {
        return Math.round(255 * alpha() * 0.3f) << 24 | Mods.color("boColor");
    }

    public static float glowWidth(float vanilla) {
        return width(vanilla) * 3f + 2f;
    }

    public static boolean wantsFill() {
        return on() && Config.get().flag("boFill", false);
    }

    /**
     * The see-through sides: every box of the block's shape, a hair bigger so they don't flicker against
     * the block. (ox, oy, oz) = where the block's corner is, in the pose's space.
     */
    public static void fill(PoseStack.Pose pose, VertexConsumer vc, VoxelShape shape, double ox, double oy, double oz) {
        int col = Math.round(255 * alpha() * 0.35f) << 24 | Mods.color("boColor");
        final double e = 0.002;
        for (AABB b : shape.toAabbs()) {
            float x0 = (float) (ox + b.minX - e), y0 = (float) (oy + b.minY - e), z0 = (float) (oz + b.minZ - e);
            float x1 = (float) (ox + b.maxX + e), y1 = (float) (oy + b.maxY + e), z1 = (float) (oz + b.maxZ + e);
            // each side wound to face outwards
            quad(pose, vc, col, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1); // bottom
            quad(pose, vc, col, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0); // top
            quad(pose, vc, col, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0); // north
            quad(pose, vc, col, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1); // south
            quad(pose, vc, col, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0); // west
            quad(pose, vc, col, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1); // east
        }
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, int col, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vc.addVertex(p, ax, ay, az).setColor(col);
        vc.addVertex(p, bx, by, bz).setColor(col);
        vc.addVertex(p, cx, cy, cz).setColor(col);
        vc.addVertex(p, dx, dy, dz).setColor(col);
    }
}
