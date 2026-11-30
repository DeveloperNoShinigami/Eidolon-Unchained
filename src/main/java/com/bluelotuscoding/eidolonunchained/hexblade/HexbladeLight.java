package com.bluelotuscoding.eidolonunchained.hexblade;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The light of an awakened hexblade: while a holder (a player, a mob, or the blade lying as an item) keeps one awake,
 * a vanilla {@code minecraft:light} block (level {@value #LEVEL}) sits in an air block at the holder's head, else feet,
 * else above the head, so the blade and the ground around it are lit as by a torch. No dependency: the same trick the Seer's lantern uses.
 * <p>
 * Nothing is left behind. {@link #keep} is called every tick the blade is awake and held; a light nobody kept this tick
 * is removed at the end of that tick (blade asleep, dropped into a chest, holder gone, dead, logged out, or its chunk no longer ticking).
 * Moving clears the old block and places the new one. A light block is only ever placed in plain air and only removed if
 * it is still a light block, so no other block is replaced or deleted. Every light placed is also recorded in the level's saved data;
 * a record whose chunk was unloaded, or that a crash or kill left behind, is swept as soon as its chunk is loaded.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class HexbladeLight {
    public static final int LEVEL = 13;
    private static final String DATA = EidolonUnchained.MOD_ID + "_hexblade_lights";

    private record Lit(ServerLevel level, BlockPos pos, boolean caveAir, long seen) {
    }

    // ponytail: per awakened holder per tick = one map lookup and three block-state reads; light updates only when the holder
    // changes block. Fine for dozens of holders; a spatial throttle is the upgrade if hundreds of mobs ever wield one.
    private static final Map<UUID, Lit> LIT = new HashMap<>();

    private HexbladeLight() {
    }

    /** Server thread, every tick the holder keeps an awakened blade in hand (or the item entity holds it): light them. */
    public static void keep(Entity holder) {
        if (!(holder.level() instanceof ServerLevel level) || !holder.isAlive()) return;
        long now = level.getServer().getTickCount();
        BlockPos eye = BlockPos.containing(holder.getEyePosition()), feet = holder.blockPosition(), above = eye.above();
        var lit = LIT.get(holder.getUUID());
        if (lit != null && lit.level() == level && level.getBlockState(lit.pos()).is(Blocks.LIGHT)
                && (lit.pos().equals(eye) || lit.pos().equals(feet) || lit.pos().equals(above))) {
            LIT.put(holder.getUUID(), new Lit(level, lit.pos(), lit.caveAir(), now));
            return;
        }
        if (lit != null) clear(lit);
        LIT.remove(holder.getUUID());
        for (BlockPos spot : new BlockPos[]{eye, feet, above}) {
            var there = level.getBlockState(spot);
            if (!there.isAir() || !level.setBlock(spot, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LEVEL), 2)) continue;
            records(level).spots.add(spot.asLong());
            records(level).setDirty();
            LIT.put(holder.getUUID(), new Lit(level, spot, there.is(Blocks.CAVE_AIR), now));
            return;
        }
    }

    /** Puts back what the light replaced (air, cave air, or water that flowed in); a chunk that is not loaded keeps its record for the sweep. */
    private static void clear(Lit lit) {
        if (lit.level().hasChunkAt(lit.pos())) release(lit.level(), lit.pos(), lit.caveAir());
    }

    private static void release(ServerLevel level, BlockPos pos, boolean caveAir) {
        var s = level.getBlockState(pos);
        if (s.is(Blocks.LIGHT)) {
            level.setBlock(pos, (s.getValue(LightBlock.WATERLOGGED) ? Blocks.WATER : caveAir ? Blocks.CAVE_AIR : Blocks.AIR).defaultBlockState(), 3);
        }
        var r = records(level);
        if (r.spots.remove(pos.asLong())) r.setDirty();
    }

    private static void drop(UUID holder) {
        var lit = LIT.remove(holder);
        if (lit != null) clear(lit);
    }

    /** Light records of loaded chunks that no holder keeps: strays from a stopped server, a crash, or an unloaded chunk. */
    private static void sweep(Iterable<ServerLevel> levels) {
        for (ServerLevel level : levels) {
            var r = records(level);
            if (r.spots.isEmpty()) continue;
            for (long l : r.spots.toLongArray()) {
                var pos = BlockPos.of(l);
                if (!level.hasChunkAt(pos) || LIT.values().stream().anyMatch(x -> x.level() == level && x.pos().equals(pos))) continue;
                release(level, pos, false);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        long now = server.getTickCount();
        LIT.values().removeIf(lit -> {
            if (lit.seen() >= now) return false;
            clear(lit);
            return true;
        });
        if (now % 100 == 0) sweep(server.getAllLevels());
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ChunkPos chunk = event.getChunk().getPos();
        LIT.values().removeIf(lit -> {
            if (lit.level() != level || !new ChunkPos(lit.pos()).equals(chunk)) return false;
            if (event.getChunk().getBlockState(lit.pos()).is(Blocks.LIGHT)) event.getChunk().setBlockState(lit.pos(), Blocks.AIR.defaultBlockState(), false);
            var r = records(level);
            if (r.spots.remove(lit.pos().asLong())) r.setDirty();
            return true;
        });
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        LIT.values().forEach(HexbladeLight::clear);
        LIT.clear();
        sweep(event.getServer().getAllLevels());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        drop(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        drop(event.getEntity().getUUID());
    }

    /** Test hook: is this holder lit right now, and where. */
    public static BlockPos lightOf(UUID holder) {
        var lit = LIT.get(holder);
        return lit == null ? null : lit.pos();
    }

    private static Records records(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Records::load, Records::new, DATA);
    }

    private static final class Records extends SavedData {
        final LongOpenHashSet spots = new LongOpenHashSet();

        static Records load(CompoundTag tag) {
            var r = new Records();
            for (long l : tag.getLongArray("spots")) r.spots.add(l);
            return r;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putLongArray("spots", spots.toLongArray());
            return tag;
        }
    }
}
