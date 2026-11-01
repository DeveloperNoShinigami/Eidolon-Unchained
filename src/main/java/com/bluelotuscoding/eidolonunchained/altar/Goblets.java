package com.bluelotuscoding.eidolonunchained.altar;

import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.common.tile.GobletTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

/**
 * Eidolon's goblet: a slain creature's blood fills the nearest goblet (its entity type is stored), and Eidolon's
 * sacrifice prayers empty it. Chants ({@code .goblet()}), rituals ({@code .requireGoblet()}) and the condition
 * {@code C.goblet(filled)} use the same reach as Eidolon's prayers: 4 blocks.
 */
public final class Goblets {
    public static final int RADIUS = 4;

    private Goblets() {}

    /** The nearest goblet within 4 blocks that is filled (or empty), or null. */
    public static @Nullable GobletTileEntity nearest(Level level, BlockPos pos, boolean filled) {
        // the same box as Eidolon's PrayerSpell.getGoblet
        var goblets = Ritual.getTilesWithinAABB(GobletTileEntity.class, level, new AABB(pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS + 1, RADIUS + 1, RADIUS + 1)));
        return goblets.stream().filter(g -> (g.getEntityType() != null) == filled)
                .min(Comparator.comparingDouble(g -> g.getBlockPos().distSqr(pos))).orElse(null);
    }

    public static @Nullable GobletTileEntity filled(Level level, BlockPos pos) {
        return nearest(level, pos, true);
    }

    /** Empties the nearest filled goblet; false when there is none. */
    public static boolean drain(Level level, BlockPos pos) {
        var g = filled(level, pos);
        if (g == null) return false;
        g.setEntityType(null);
        return true;
    }
}
