package com.bluelotuscoding.eidolonunchained.mixin;

import com.bluelotuscoding.eidolonunchained.thrall.Thralls;
import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.common.ritual.SummonRitual;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eidolon's summoning ritual spawns its mobs with {@code finalizeSpawn(MOB_SUMMONED)} and no hook. EU brackets the call:
 * {@link Thralls} collects what is finalized in between and enthralls it to the player at the brazier (config
 * {@code thralls.summonRitualsEnthrall}). Eidolon's own names, so no remapping.
 */
@Mixin(value = SummonRitual.class, remap = false)
public abstract class SummonRitualMixin {
    @Inject(method = "start", at = @At("HEAD"))
    private void eidolonunchained$begin(Level level, BlockPos pos, CallbackInfoReturnable<Ritual.RitualResult> cir) {
        Thralls.beginRitualSummon();
    }

    @Inject(method = "start", at = @At("RETURN"))
    private void eidolonunchained$end(Level level, BlockPos pos, CallbackInfoReturnable<Ritual.RitualResult> cir) {
        Thralls.endRitualSummon(level, pos);
    }
}
