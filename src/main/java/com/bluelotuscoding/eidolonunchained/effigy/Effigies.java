package com.bluelotuscoding.eidolonunchained.effigy;

import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.common.tile.EffigyTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/**
 * Eidolon prays, sacrifices and burns prayer incense only at an {@link EffigyTileEntity} within 4 blocks. Scripted
 * effigies ({@code 'eidolonunchained:effigy'} blocks) are real effigy tiles, so all of that works; this class is the
 * shared lookup for code built on top of prayer (the dialogue system asks "which effigy, which god?" through it).
 */
public final class Effigies {
    /** Eidolon's reach: PrayerSpell.getEffigy and PrayerIncense search 4 blocks each way. */
    public static final int RADIUS = 4;

    private Effigies() {
    }

    /** The effigy Eidolon's prayers would use at {@code pos} (nearest within 4 blocks, any kind of effigy), or null. */
    public static @Nullable EffigyTileEntity nearestEffigy(Level level, BlockPos pos) {
        // the same box and pick as Eidolon's PrayerSpell.getEffigy
        var box = new AABB(pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS + 1, RADIUS + 1, RADIUS + 1));
        return Ritual.getTilesWithinAABB(EffigyTileEntity.class, level, box).stream()
                .min(Comparator.comparingDouble(e -> e.getBlockPos().distSqr(pos))).orElse(null);
    }

    /** The only god this effigy hears, or null when it hears any god (Eidolon's own effigies, and scripted ones without {@code .deity}). */
    public static @Nullable ResourceLocation deityOf(EffigyTileEntity effigy) {
        return effigy.getBlockState().getBlock() instanceof ScriptedEffigyBlock block ? block.deity : null;
    }

    /** Whether prayers to {@code deity} count at {@code effigy}. */
    public static boolean accepts(EffigyTileEntity effigy, ResourceLocation deity) {
        var only = deityOf(effigy);
        return only == null || only.equals(deity);
    }
}
