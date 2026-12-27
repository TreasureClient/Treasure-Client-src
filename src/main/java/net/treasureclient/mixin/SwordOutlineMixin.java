package net.treasureclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.treasureclient.feature.SwordOutline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sword Outline: the flat-colour copies behind the sword in your hand (the same in 1.21.11 and 26.x). */
@Mixin(ItemStackRenderState.class)
public class SwordOutlineMixin {
    @Inject(method = "submit", at = @At("HEAD"))
    private void treasureclient$outline(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, CallbackInfo ci) {
        if (!SwordOutline.wants()) return;
        ItemStackRenderState self = (ItemStackRenderState) (Object) this;
        SwordOutline.drawCopies(pose, (p, l, o) -> self.submit(p, collector, l, o, outline));
    }
}
