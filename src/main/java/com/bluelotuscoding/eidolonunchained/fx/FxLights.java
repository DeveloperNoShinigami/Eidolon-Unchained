package com.bluelotuscoding.eidolonunchained.fx;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The sequence's light layers as real block light: a vanilla LIGHT block per pool, placed server-side only into air,
 * its level following the layer's curve (times its fade) and always removed again: when the pool's curve ends, on chunk
 * unload (taken out of the chunk before it is saved, which is then relit on load) and on level unload / server stop.
 * Overlapping pools on one block keep the higher level. No dynamic-lights dependency.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class FxLights {
    private record Pool(BlockPos pos, FxSequence.Curve level, FxSequence.Curve fade) {
    }

    private record Run(ServerLevel level, List<Pool> pools, float fps, float last, long start) {
    }

    private static final List<Run> RUNS = new ArrayList<>();
    /** Light blocks this class placed, per level, with their level. */
    public static final Map<ServerLevel, Map<BlockPos, Integer>> PLACED = new HashMap<>();

    private FxLights() {
    }

    public static void start(ServerLevel level, FxSequence seq, Map<String, float[]> overrides, Vec3 origin, Matrix4f turn, int delay) {
        var layers = overrides.isEmpty() ? seq.layers : seq.expand(overrides);
        List<Pool> pools = new ArrayList<>();
        for (var l : layers) {
            if (l.type != FxSequence.Type.LIGHT || l.at == null || l.level == null) continue;
            Vector3f w = turn.transformPosition(new Vector3f(l.at[0], l.at[1], l.at[2]));
            pools.add(new Pool(BlockPos.containing(origin.x + w.x, origin.y + w.y, origin.z + w.z), l.level, l.fade));
        }
        if (!pools.isEmpty()) RUNS.add(new Run(level, pools, seq.fps, seq.lastFrame(layers), level.getGameTime() + delay));
    }

    /** Live effect runs in this level (tests). */
    public static int running(ServerLevel level) {
        int n = 0;
        for (Run r : RUNS) if (r.level == level) n++;
        return n;
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var placed = PLACED.get(level);
        if (RUNS.isEmpty() && placed == null) return;
        Map<BlockPos, Integer> want = new HashMap<>();
        for (Iterator<Run> it = RUNS.iterator(); it.hasNext(); ) {
            Run r = it.next();
            if (r.level != level) continue;
            float f = (level.getGameTime() - r.start) * r.fps / 20f;
            if (f > r.last + 1) { it.remove(); continue; }
            if (f < 0) continue;                              // delayed: not started yet
            for (Pool p : r.pools) {
                int lv = Math.round(Math.min(15, p.level.at(f) * (p.fade == null ? 1 : p.fade.at(f))));
                if (lv > 0) want.merge(p.pos, lv, Math::max);
            }
        }
        if (placed == null) placed = new HashMap<>();
        // take away what is no longer wanted (only if it is still our light block)
        for (Iterator<Map.Entry<BlockPos, Integer>> it = placed.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (want.containsKey(e.getKey())) continue;
            if (level.isLoaded(e.getKey()) && level.getBlockState(e.getKey()).is(Blocks.LIGHT)) level.setBlock(e.getKey(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            it.remove();
        }
        for (var e : want.entrySet()) {
            BlockPos pos = e.getKey();
            if (!level.isLoaded(pos)) continue;
            BlockState now = level.getBlockState(pos);
            Integer mine = placed.get(pos);
            if (mine != null && !now.is(Blocks.LIGHT)) { placed.remove(pos); continue; }  // something else took the spot
            if (mine == null && !now.isAir()) continue;                                   // only into air
            if (mine != null && mine.intValue() == e.getValue()) continue;
            level.setBlock(pos, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, e.getValue()), Block.UPDATE_CLIENTS);
            placed.put(pos, e.getValue());
        }
        if (placed.isEmpty()) PLACED.remove(level);
        else PLACED.put(level, placed);
    }

    /** The chunk is about to be saved: take our light out of it directly (the level no longer holds it) and have it relit on load. */
    @SubscribeEvent
    public static void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) unloadChunk(level, event.getChunk());
    }

    public static void unloadChunk(ServerLevel level, ChunkAccess chunk) {
        var placed = PLACED.get(level);
        if (placed == null) return;
        var cp = chunk.getPos();
        boolean changed = false;
        for (Iterator<BlockPos> it = placed.keySet().iterator(); it.hasNext(); ) {
            BlockPos pos = it.next();
            if (pos.getX() >> 4 != cp.x || pos.getZ() >> 4 != cp.z) continue;
            if (chunk.getBlockState(pos).is(Blocks.LIGHT)) {
                chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), false);
                changed = true;
            }
            it.remove();
        }
        if (changed) {
            chunk.setLightCorrect(false);   // saved without its light data, so the load relights it (no ghost glow)
            chunk.setUnsaved(true);
        }
        // the pools of a run whose chunk went away are not placed again while it is unloaded (isLoaded check above)
    }

    @SubscribeEvent
    public static void levelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) clear(level);
    }

    /** Parse every effect's sequence and damage file as the server starts, not on the server thread at its first cast. */
    @SubscribeEvent
    public static void serverStarted(net.minecraftforge.event.server.ServerStartedEvent event) {
        for (var def : com.bluelotuscoding.eidolonunchained.api.FxEffects.DEFS.values()) {
            try {
                def.sequence();
                def.spawns();
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.warn("fx {}: not parsed: {}", def.id, e.toString());
            }
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        for (var level : new ArrayList<>(PLACED.keySet())) clear(level);
        RUNS.clear();
    }

    /** Remove every light block placed in this level and stop its runs. */
    public static void clear(ServerLevel level) {
        RUNS.removeIf(r -> r.level == level);
        var placed = PLACED.remove(level);
        if (placed == null) return;
        for (BlockPos pos : placed.keySet())
            if (level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.LIGHT)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
