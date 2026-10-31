package com.bluelotuscoding.eidolonunchained.mixin;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import elucent.eidolon.common.tile.CenserTileEntity;
import elucent.eidolon.registries.IncenseRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A censer saved while burning a scripted incense the pack has since removed: Eidolon's {@code load} looks the incense
 * up with no null check and fails. The burning incense is dropped from the tag instead, so the censer loads empty.
 * {@code load} overrides a vanilla method, so this one injection is remapped (refmap); the class is Eidolon's.
 */
@Mixin(value = CenserTileEntity.class, remap = false)
public abstract class CenserTileEntityMixin {
    @Inject(method = "load", at = @At("HEAD"), remap = true)
    private void eidolonunchained$dropRemovedIncense(CompoundTag tag, CallbackInfo ci) {
        if (!tag.contains("incenseContext")) return;
        var name = ResourceLocation.tryParse(tag.getCompound("incenseContext").getString("incenseRegistryName"));
        try {
            if (name != null && IncenseRegistry.getIncenseRitual(name) != null) return;
        } catch (NullPointerException e) {
            // not registered (any more)
        }
        EidolonUnchained.LOGGER.warn("Censer at {}: incense '{}' is no longer registered; it goes out", tag.getInt("x") + "," + tag.getInt("y") + "," + tag.getInt("z"), name);
        tag.remove("incenseContext");
    }
}
