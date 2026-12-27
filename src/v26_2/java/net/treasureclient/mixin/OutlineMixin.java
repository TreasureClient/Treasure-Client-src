package net.treasureclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;
import net.treasureclient.feature.Outline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Block Outline: colour and thickness passed to submitHitOutline, plus the fill and the glow (26.2, 26.3). */
@Mixin(LevelRenderer.class)
public abstract class OutlineMixin {
    @Shadow
    private void submitHitOutline(PoseStack pose, SubmitNodeCollector collector, RenderType type, BlockOutlineRenderState state,
                                  int color, float width, boolean translucent) {}

    /**
     * Block Outline takes over Minecraft's outline: its own colour and thickness, with the glow (the same
     * outline wider and fainter) drawn first so it sits under the real lines.
     */
    @Inject(method = "submitHitOutline", at = @At("HEAD"), cancellable = true)
    private void treasureclient$outline(PoseStack pose, SubmitNodeCollector collector, RenderType type, BlockOutlineRenderState state,
                                     int color, float width, boolean translucent, CallbackInfo ci) {
        if (!Outline.takesOver(color, width)) return;
        Outline.inside = true;
        try {
            if (Outline.glow()) submitHitOutline(pose, collector, type, state, Outline.glowColor(), Outline.glowWidth(width), translucent);
            submitHitOutline(pose, collector, type, state, Outline.color(), Outline.width(width), translucent);
        } finally {
            Outline.inside = false;
        }
        ci.cancel();
    }

    /** Fill: the see-through sides. */
    @Inject(method = "submitBlockOutline", at = @At("HEAD"))
    private void treasureclient$fill(PoseStack pose, SubmitNodeCollector collector, LevelRenderState level, CallbackInfo ci) {
        BlockOutlineRenderState o = level.blockOutlineRenderState;
        if (o == null || !Outline.wantsFill()) return;
        Vec3 cam = level.cameraRenderState.pos;
        double ox = o.pos().getX() - cam.x, oy = o.pos().getY() - cam.y, oz = o.pos().getZ() - cam.z;
        var shape = o.shape();
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (p, vc) -> Outline.fill(p, vc, shape, ox, oy, oz));
    }
}
