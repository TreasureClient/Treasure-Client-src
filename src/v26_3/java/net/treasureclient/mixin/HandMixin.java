package net.treasureclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.treasureclient.feature.OldAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Shield + 1.7 Animations: which item each hand is drawing, then a nudge after the arm is placed. */
@Mixin(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer.class)
public class HandMixin {
    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack treasureclient$item(ItemStack stack) {
        OldAnim.drawing = stack;
        return stack;
    }

    @ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), argsOnly = true)
    private InteractionHand treasureclient$hand(InteractionHand hand) {
        OldAnim.drawingHand = hand;
        return hand;
    }

    /** Sword Outline: only the item in your own first-person hand gets the outline. */
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void treasureclient$handStart(CallbackInfo ci) {
        net.treasureclient.feature.SwordOutline.inHand = true;
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void treasureclient$handEnd(CallbackInfo ci) {
        net.treasureclient.feature.SwordOutline.inHand = false;
    }

    @Inject(method = "applyItemArmTransform", at = @At("TAIL"))
    private void treasureclient$arm(PoseStack pose, HumanoidArm arm, float equip, CallbackInfo ci) {
        OldAnim.afterArmTransform(pose, arm);
    }
}
