package net.treasureclient.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Click Fix: how many clicks of a control are waiting to be handled. */
@Mixin(KeyMapping.class)
public interface KeyClicksAccessor {
    @Accessor("clickCount")
    int tc$clicks();

    @Accessor("clickCount")
    void tc$setClicks(int n);
}
