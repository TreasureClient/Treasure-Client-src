package net.treasureclient.feature;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.treasureclient.core.Config;
import net.treasureclient.core.Mods;
import org.joml.Matrix4f;

/**
 * Sword Outline (1.7, off by default): a coloured outline around the sword in your own hand (first person).
 *
 * How: the sword is drawn a few extra times behind the real one, nudged up, down and to the sides by the
 * outline's thickness, in one flat colour. The flat colour comes from Minecraft's small "overlay" texture
 * (the one that flashes mobs red): only two of its rows are ever used, so we paint an unused row in the
 * outline colour and draw the copies with it. The copies are pushed back by growing them from the camera,
 * which keeps them exactly where the sword is on screen, so the real sword covers them except at its edges.
 */
public final class SwordOutline {
    private SwordOutline() {}

    /** The overlay row we paint (vanilla only reads rows 3 and 10). */
    private static final int ROW = 15;
    public static final int OVERLAY = OverlayTexture.pack(0, ROW);
    /** Full brightness, so the outline keeps its colour in the dark. */
    private static final int BRIGHT = 0xF000F0;

    /** Set by HandMixin while the first-person hands are drawn. */
    public static boolean inHand;
    /** True while our extra copies are drawn. */
    public static boolean inside;
    private static int applied = -1;

    private static boolean outlined(ItemStack s) {
        if (s == null || s.isEmpty()) return false;
        if (s.is(ItemTags.SWORDS)) return true;
        return Config.get().flag("swAxes", false) && (s.is(ItemTags.AXES) || s.is(Items.MACE));
    }

    /** Should the item being drawn now get an outline? */
    public static boolean wants() {
        return inHand && !inside && Config.get().on("swOn") && HitColor.texture != null && outlined(OldAnim.drawing);
    }

    /** Paints the overlay row in the chosen colour (alpha 0 = the colour replaces the item's own). */
    public static void tick() {
        if (HitColor.texture == null || !Config.get().on("swOn")) return;
        int want = Mods.color("swColor") & 0xFFFFFF; // alpha 0
        if (want == applied) return;
        NativeImage img = HitColor.texture.getPixels();
        if (img == null) return;
        for (int x = 0; x < 16; x++) img.setPixel(x, ROW, want);
        HitColor.texture.upload();
        applied = want;
    }

    public interface Draw {
        void draw(PoseStack pose, int light, int overlay);
    }

    /** Draws the outline copies (call before the real item). */
    public static void drawCopies(PoseStack pose, Draw draw) {
        int px = Math.max(1, Math.min(4, Config.get().num("swWidth", 2)));
        int h = Math.max(1, Minecraft.getInstance().getWindow().getHeight());
        final float grow = 1.05f;
        // a screen pixel in view space at the held item's distance (about 0.7 blocks, 70 degree hand view)
        float d = px * grow * 1.0f / h;
        float diag = d * 0.7071f;
        float[][] offs = {{d, 0}, {-d, 0}, {0, d}, {0, -d}, {diag, diag}, {-diag, diag}, {diag, -diag}, {-diag, -diag}};
        inside = true;
        try {
            for (float[] o : offs) {
                pose.pushPose();
                Matrix4f m = pose.last().pose();
                m.scaleLocal(grow);
                m.translateLocal(o[0], o[1], 0);
                draw.draw(pose, BRIGHT, OVERLAY);
                pose.popPose();
            }
        } finally {
            inside = false;
        }
    }
}
