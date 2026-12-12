package net.treasureclient.mixin;

import net.minecraft.client.KeyMapping;
import net.treasureclient.hud.Trackers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers when each control was pressed: so Keystrokes shows very quick clicks, and for Click Fix the order of left and right. */
@Mixin(KeyMapping.class)
public class KeyPressMixin {
    @Inject(method = "setDown", at = @At("HEAD"))
    private void treasureclient$pressed(boolean down, CallbackInfo ci) {
        if (!down) return;
        KeyMapping key = (KeyMapping) (Object) this;
        Trackers.pressed(key);
        net.minecraft.client.Options o = net.minecraft.client.Minecraft.getInstance().options;
        if (o != null && (key == o.keyAttack || key == o.keyUse)) net.treasureclient.feature.ClickFix.pressed(key == o.keyAttack);
    }
}
