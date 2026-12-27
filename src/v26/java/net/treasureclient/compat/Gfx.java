package net.treasureclient.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/** Minecraft 26.x drawing (GuiGraphicsExtractor). The same methods exist in src/v1_21 for 1.21.11. */
public final class Gfx {
    private Gfx() {}

    private static GuiGraphicsExtractor g;

    public static void set(GuiGraphicsExtractor graphics) {
        g = graphics;
    }

    public static Matrix3x2fStack pose() {
        return g.pose();
    }

    public static void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    /** Inverts what's behind (like Minecraft's crosshair): white on dark, dark on light. */
    public static void fillInvert(int x0, int y0, int x1, int y1) {
        g.fill(RenderPipelines.GUI_INVERT, x0, y0, x1, y1, 0xFFFFFFFF);
    }

    public static void gradient(int x0, int y0, int x1, int y1, int top, int bottom) {
        g.fillGradient(x0, y0, x1, y1, top, bottom);
    }

    public static void blit(Identifier tex, int x, int y, float u, float v, int w, int h, int uw, int vh, int texW, int texH, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, uw, vh, texW, texH, argb);
    }

    public static void text(Component c, int x, int y, int argb) {
        g.text(Minecraft.getInstance().font, c, x, y, argb, false);
    }

    public static void text(Component c, int x, int y, int argb, boolean shadow) {
        g.text(Minecraft.getInstance().font, c, x, y, argb, shadow);
    }

    /** One of Minecraft's GUI sprites (textures/gui/sprites/...). */
    public static void sprite(Identifier id, int x, int y, int w, int h) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h);
    }

    public static void scissor(int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    public static void unscissor() {
        g.disableScissor();
    }

    /** An item's icon (16 x 16 in the current units). */
    public static void item(net.minecraft.world.item.ItemStack stack, int x, int y) {
        g.item(stack, x, y);
    }
}
