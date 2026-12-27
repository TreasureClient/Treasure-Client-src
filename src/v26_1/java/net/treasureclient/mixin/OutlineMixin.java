package net.treasureclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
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

/** Block Outline: colour and thickness passed to renderHitOutline, plus the fill and the glow (26.1, 26.1.2). */
@Mixin(LevelRenderer.class)
public abstract class OutlineMixin {
    @Shadow
    private void renderHitOutline(PoseStack pose, VertexConsumer vc, double camX, double camY, double camZ,
                                  BlockOutlineRenderState state, int color, float width) {}

    /**
     * Block Outline takes over Minecraft's outline: its own colour and thickness, with the glow (the same
     * outline wider and fainter) drawn first so it sits under the real lines.
     */
    @Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
    private void treasureclient$outline(PoseStack pose, VertexConsumer vc, double camX, double camY, double camZ,
                                     BlockOutlineRenderState state, int color, float width, CallbackInfo ci) {
        if (!Outline.takesOver(color, width)) return;
        Outline.inside = true;
        try {
            if (Outline.glow()) renderHitOutline(pose, vc, camX, camY, camZ, state, Outline.glowColor(), Outline.glowWidth(width));
            renderHitOutline(pose, vc, camX, camY, camZ, state, Outline.color(), Outline.width(width));
        } finally {
            Outline.inside = false;
        }
        ci.cancel();
    }

    /** Fill: the see-through sides, drawn before the lines take the buffer. */
    @Inject(method = "renderBlockOutline", at = @At("HEAD"))
    private void treasureclient$fill(MultiBufferSource.BufferSource buffers, PoseStack pose, boolean translucent,
                                     LevelRenderState level, CallbackInfo ci) {
        BlockOutlineRenderState o = level.blockOutlineRenderState;
        if (o == null || o.isTranslucent() != translucent || !Outline.wantsFill()) return;
        Vec3 cam = level.cameraRenderState.pos;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.debugQuads());
        Outline.fill(pose.last(), vc, o.shape(), o.pos().getX() - cam.x, o.pos().getY() - cam.y, o.pos().getZ() - cam.z);
    }
}
