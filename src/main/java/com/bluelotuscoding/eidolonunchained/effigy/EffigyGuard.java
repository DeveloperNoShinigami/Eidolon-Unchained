package com.bluelotuscoding.eidolonunchained.effigy;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.mixin.PrayerSpellAccessor;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.common.spell.PrayerSpell;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * An effigy with a {@code .deity} hears only that god. Every prayer of Eidolon (the prayers, the sacrifices, zombify,
 * and the prayers scripts build) is a {@link PrayerSpell} and passes {@code SpellCastEvent.Pre}, which is cancelled here
 * when the nearest effigy belongs to another god. The prayer incense is not a spell: {@code PrayerIncenseMixin} asks
 * {@link #refuses} too.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class EffigyGuard {
    private EffigyGuard() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCast(SpellCastEvent.Pre event) {
        if (!(event.spell instanceof PrayerSpell prayer)) return;
        if (refuses(event.player, event.world, event.pos, ((PrayerSpellAccessor) prayer).eidolonunchained$deity().getId())) event.setCanceled(true);
    }

    /** True (and the player is told, on the action bar) when the effigy nearest {@code pos} hears only another god than {@code deity}. */
    public static boolean refuses(Player player, Level level, BlockPos pos, ResourceLocation deity) {
        var effigy = Effigies.nearestEffigy(level, pos);
        if (effigy == null || Effigies.accepts(effigy, deity)) return false;
        player.displayClientMessage(Component.translatable("eidolonunchained.effigy.other_god"), true);
        return true;
    }
}
