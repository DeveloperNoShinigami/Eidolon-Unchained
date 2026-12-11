package com.bluelotuscoding.eidolonunchained.fx;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The server half of an effect's damage: a {@code bluelotus:fx-damage/1} file (per spawn: tick, pos, radius, height in
 * model units, +Z the aim) run against the level, each entity hit once per cast.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class FxHits {
    /**
     * {@code fire}: seconds the spawn sets what it hits on fire (0: none); the codex page burns its target the same.
     * {@code damage} (the spawn's, else the file's; 0: not given): what the script's hit deals, so the codex page's training
     * dummy wobbles as much as the game's. Display only: the script's callback deals the real damage.
     */
    public record Spawn(float tick, float x, float y, float z, float radius, float height, float fire, float damage) {
    }

    private record Run(ServerLevel level, List<Spawn> spawns, Entity caster, Vec3 pos, Matrix4f turn, float scale, Consumer<Entity> onHit,
                       Set<Entity> hit, long start, int[] next) {
    }

    private static final List<Run> RUNS = new ArrayList<>();

    private FxHits() {
    }

    public static List<Spawn> read(JsonObject json) {
        List<Spawn> out = new ArrayList<>();
        if (json == null || !json.has("spawns")) return out;
        float fileDamage = json.has("damage") ? json.get("damage").getAsFloat() : 0;
        for (var el : json.getAsJsonArray("spawns")) {
            var o = el.getAsJsonObject();
            float tick = o.has("tick") ? o.get("tick").getAsFloat() : o.get("frame").getAsFloat() * 20 / 24f;
            float[] p = FxSequence.vec(o.get("pos"));
            out.add(new Spawn(tick, p[0], p[1], p[2], o.get("radius").getAsFloat(), o.has("height") ? o.get("height").getAsFloat() : 16,
                    o.has("fire") ? o.get("fire").getAsFloat() : 0, o.has("damage") ? o.get("damage").getAsFloat() : fileDamage));
        }
        out.sort(java.util.Comparator.comparingDouble(Spawn::tick));
        return out;
    }

    /** Spawns past {@code maxZ} (model units along the aim) are dropped: the effect stopped on a hit before them. */
    public static void start(ServerLevel level, List<Spawn> spawns, Entity caster, Vec3 pos, Matrix4f turn, float scale, float maxZ, int delay, Consumer<Entity> onHit) {
        List<Spawn> keep = new ArrayList<>();
        for (Spawn s : spawns) if (s.z() <= maxZ) keep.add(s);
        var r = new Run(level, keep, caster, pos, turn, scale, onHit, new HashSet<>(), level.getGameTime() + delay, new int[1]);
        // tick-0 spawns strike now: a player's cast runs after the level's tick, so waiting for its end would land them a tick late
        while (delay <= 0 && r.next[0] < keep.size() && keep.get(r.next[0]).tick() <= 0) strike(r, keep.get(r.next[0]++));
        if (r.next[0] < keep.size()) RUNS.add(r);
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || RUNS.isEmpty()) return;
        for (int i = RUNS.size() - 1; i >= 0; i--) {
            Run r = RUNS.get(i);
            if (r.level != level) continue;
            long age = level.getGameTime() - r.start;
            while (r.next[0] < r.spawns.size() && r.spawns.get(r.next[0]).tick() <= age) strike(r, r.spawns.get(r.next[0]++));
            if (r.next[0] >= r.spawns.size()) RUNS.remove(i);
        }
    }

    private static void strike(Run r, Spawn s) {
        Vector3f c = r.turn.transformPosition(new Vector3f(s.x(), s.y(), s.z()));
        double cx = r.pos.x + c.x, cy = r.pos.y + c.y, cz = r.pos.z + c.z, rad = s.radius() * r.scale / 16, h = s.height() * r.scale / 16;
        var area = new AABB(cx - rad, cy, cz - rad, cx + rad, cy + h, cz + rad);
        for (Entity e : r.level.getEntities(r.caster, area, e -> e instanceof LivingEntity && e.isAlive())) {
            // a cylinder: the nearest point of the entity's box within the spike's radius on the ground plane
            var b = e.getBoundingBox();
            double dx = Math.max(Math.max(b.minX - cx, cx - b.maxX), 0), dz = Math.max(Math.max(b.minZ - cz, cz - b.maxZ), 0);
            if (dx * dx + dz * dz > rad * rad || !r.hit.add(e)) continue;
            try {
                r.onHit.accept(e);
                if (s.fire() > 0) e.setSecondsOnFire((int) Math.ceil(s.fire()));
            } catch (RuntimeException ex) {
                EidolonUnchained.LOGGER.warn("fx hit callback failed: {}", ex.toString());
            }
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        RUNS.removeIf(r -> r.level == event.getLevel());
    }
}
