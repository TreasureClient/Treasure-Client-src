package net.treasureclient.mixin;

import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The world's picture, which Minecraft's world entry already loads (shown in the Singleplayer list). */
@Mixin(WorldSelectionList.WorldListEntry.class)
public interface WorldEntryAccessor {
    @Accessor("icon")
    FaviconTexture tc$icon();
}
