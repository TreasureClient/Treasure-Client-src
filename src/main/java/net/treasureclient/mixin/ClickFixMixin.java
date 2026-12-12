package net.treasureclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.treasureclient.core.Config;
import net.treasureclient.feature.ClickFix;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Click Fix: a right click during a left click waits one tick instead of being thrown away. */
@Mixin(Minecraft.class)
public class ClickFixMixin {
    private static boolean tc$fixOn(Minecraft mc) {
        return mc.player != null && mc.gameMode != null && Config.get().on("clickFix");
    }

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void treasureclient$begin(CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (!tc$fixOn(mc)) {
            ClickFix.reset();
            return;
        }
        KeyClicksAccessor use = (KeyClicksAccessor) mc.options.keyUse, attack = (KeyClicksAccessor) mc.options.keyAttack;
        boolean canSwap = !mc.player.isUsingItem() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        ClickFix.begin(use.tc$clicks(), attack.tc$clicks(), canSwap);
        use.tc$setClicks(ClickFix.useClicks);
        attack.tc$setClicks(ClickFix.attackClicks);
    }

    // the first call is the one for real clicks (the second repeats while the button is held)
    @WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 0))
    private void treasureclient$use(Minecraft mc, Operation<Void> original) {
        if (!tc$fixOn(mc) || ClickFix.use(mc.gameMode.isDestroying(), mc.options.keyAttack.isDown(), mc.player.getInventory().getSelectedSlot()))
            original.call(mc);
    }

    @ModifyArg(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
    private boolean treasureclient$mine(boolean down) {
        Minecraft mc = (Minecraft) (Object) this;
        return tc$fixOn(mc) ? ClickFix.mine(down, mc.options.keyUse.isDown(), mc.gameMode.isDestroying()) : down;
    }
}
