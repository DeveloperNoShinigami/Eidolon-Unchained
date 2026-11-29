package com.bluelotuscoding.eidolonunchained.mixin;

import com.bluelotuscoding.eidolonunchained.effigy.EffigyGuard;
import elucent.eidolon.common.incense.PrayerIncense;
import elucent.eidolon.common.tile.CenserTileEntity;
import elucent.eidolon.common.deity.Deities;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eidolon's prayer incense always prays to the Light at the nearest effigy. An effigy that hears only another god
 * refuses it, as it refuses prayer spells (a scripted effigy's {@code .deity}). Nothing else changes.
 */
@Mixin(value = PrayerIncense.class, remap = false)
public abstract class PrayerIncenseMixin {
    @Inject(method = "start", at = @At("HEAD"), cancellable = true)
    private void eidolonunchained$onlyItsGod(Player player, CenserTileEntity censer, CallbackInfoReturnable<Boolean> cir) {
        if (player == null || censer.getLevel() == null) return;
        if (EffigyGuard.refuses(player, censer.getLevel(), censer.getBlockPos(), Deities.LIGHT_DEITY.getId())) cir.setReturnValue(false);
    }
}
