package com.bluelotuscoding.eidolonunchained.effigy;

import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.common.tile.EffigyTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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

    /** How far around the player a scripted effigy wakes when its god is prayed to or speaks. */
    public static final int PRESENCE_RANGE = 8;

    /** The god is prayed to ({@code talkTicks} 0) or speaks to the player (the lines take {@code talkTicks} to type): the scripted effigies near them that hear the god wake. */
    public static void attend(ServerPlayer player, ResourceLocation god, int talkTicks) {
        var box = new AABB(player.blockPosition()).inflate(PRESENCE_RANGE);
        for (var tile : Ritual.getTilesWithinAABB(ScriptedEffigyTile.class, player.level(), box)) if (accepts(tile, god)) tile.attend(player, god, talkTicks);
    }

    /** As {@link #attend}, for the one effigy at {@code anchor} (the one a prayer was made at), if its chunk is loaded, the player is in its dimension, and it is a scripted one that hears the god. */
    public static void attendAt(ServerPlayer player, ResourceLocation god, net.minecraft.core.GlobalPos anchor, int talkTicks) {
        var level = player.server.getLevel(anchor.dimension());
        // a late line (a demand timeout, an AI reply): never load a chunk for it, and not for a player who has left that dimension
        if (level == null || level != player.level() || !level.isLoaded(anchor.pos())) return;
        if (level.getBlockEntity(anchor.pos()) instanceof ScriptedEffigyTile tile && accepts(tile, god)) tile.attend(player, god, talkTicks);
    }

    /** A prayer to the god at {@code pos}: only the effigy prayed at (Eidolon's pick) wakes, and only if it is a scripted one that hears the god. */
    public static void pray(ServerPlayer player, ResourceLocation god, BlockPos pos) {
        if (nearestEffigy(player.level(), pos) instanceof ScriptedEffigyTile tile && accepts(tile, god)) tile.attend(player, god, 0);
    }

    /** Whether prayers to {@code deity} count at {@code effigy}. */
    public static boolean accepts(EffigyTileEntity effigy, ResourceLocation deity) {
        var only = deityOf(effigy);
        return only == null || only.equals(deity);
    }
}
