package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.api.deity.Deity;
import elucent.eidolon.common.spell.PrayerSpell;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Eidolon's prayer spells keep their god package-private; a scripted effigy asks it to refuse other gods' prayers. */
@Mixin(value = PrayerSpell.class, remap = false)
public interface PrayerSpellAccessor {
    @Accessor("deity")
    Deity eidolonunchained$deity();
}
