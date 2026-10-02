package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.api.altar.AltarEntry;
import elucent.eidolon.registries.AltarEntries;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Eidolon keeps its altar block map package-private and has no register method; scripted altar entries go in here. */
@Mixin(value = AltarEntries.class, remap = false)
public interface AltarEntriesAccessor {
    @Accessor("entries")
    static Map<Block, AltarEntry> getEntries() {
        throw new AssertionError();
    }
}
