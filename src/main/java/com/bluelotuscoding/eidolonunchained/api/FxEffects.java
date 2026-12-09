package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.fx.FxHits;
import com.bluelotuscoding.eidolonunchained.fx.FxLights;
import com.bluelotuscoding.eidolonunchained.fx.FxSequence;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.bluelotuscoding.eidolonunchained.network.FxPlayPacket;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Three-layer effects made with the minecraft-art skill (GeckoLib model + fx.json, 2D quads, particles, light), played
 * from scripts. {@code EidolonUnchained.fx(id)} names the files (startup), {@code EidolonUnchained.playFx(...)} plays it:
 * the server places the sequence's light pools and tells every client tracking the chunk, which draws the rest.
 */
public final class FxEffects {
    public static final Map<ResourceLocation, Def> DEFS = new ConcurrentHashMap<>();

    private FxEffects() {
    }

    /** The files of one effect. Every path is a resource location of an asset file. */
    public static final class Def {
        public final ResourceLocation id;
        public ResourceLocation geo, animation, alpha, texture, glowmask, sequence, anchors, presets, damage, ballFile;
        public String clip, textures, sprites;
        /** Parsed once (the server's copy; the client keeps its own in FxClient). */
        public volatile FxSequence parsed;
        public volatile List<FxHits.Spawn> spawns;
        public volatile Object client;
        public volatile com.bluelotuscoding.eidolonunchained.fx.FxBall ballParsed;

        Def(ResourceLocation id) {
            this.id = id;
        }

        @Info("The layer-1 GeckoLib model: geo file, e.g. 'mypack:geo/fx/ice.geo.json' (under geo/ so GeckoLib bakes it)")
        public Def geo(String rl) { geo = Ids.of(rl, "fx geo"); return this; }

        @Info("The model's clip file (bedrock animation json); the first clip in it plays unless .clip(name) picks one")
        public Def animation(String rl) { animation = Ids.of(rl, "fx animation"); return this; }

        @Info("Which clip of the animation file plays, e.g. 'animation.fx_ice_cast.cast'")
        public Def clip(String name) { clip = name; return this; }

        @Info("The <id>.fx.json sidecar: per-bone alpha curves and blend per root bone")
        public Def alpha(String rl) { alpha = Ids.of(rl, "fx alpha"); return this; }

        @Info("The model's texture png")
        public Def texture(String rl) { texture = Ids.of(rl, "fx texture"); return this; }

        @Info("The model's premultiplied glowmask png, drawn additive and full bright")
        public Def glowmask(String rl) { glowmask = Ids.of(rl, "fx glowmask"); return this; }

        @Info("The cast.sequence.json timing the 2D layers, particles and light (bluelotus:fx-sequence/1)")
        public Def sequence(String rl) { sequence = Ids.of(rl, "fx sequence"); return this; }

        @Info("The build's anchors() written as JSON ({anchors: {name: [x,y,z] | [{p, f, scale, dir, ...}]}}, model units)")
        public Def anchors(String rl) { anchors = Ids.of(rl, "fx anchors"); return this; }

        @Info("The particles.preset.json (bluelotus:particles/1)")
        public Def presets(String rl) { presets = Ids.of(rl, "fx presets"); return this; }

        @Info("Folder of the 2D layer textures: a layer's tex 'frost' is '<folder>/frost.png', e.g. 'mypack:textures/fx/ice/'")
        public Def textures(String folder) { textures = folder.endsWith("/") ? folder : folder + "/"; return this; }

        @Info("Particle sprite prefix on the particle atlas: preset texture 'fx:spark_0' is '<prefix>spark_0', the file "
                + "assets/<ns>/textures/particle/<path>spark_0.png, e.g. 'mypack:fx/ice/'")
        public Def sprites(String prefix) { sprites = prefix; return this; }

        @Info("The build's damage.json (bluelotus:fx-damage/1: per spawn frame or tick, pos, radius, height in model units), read by EidolonUnchained.fxHits")
        public Def damage(String rl) { damage = Ids.of(rl, "fx damage"); return this; }

        @Info("The chant ball (bluelotus:fx-ball/1): the charge a chant with .castFx(this id) builds at the casting hand and its cast carries to where the effect starts")
        public Def ball(String rl) { ballFile = Ids.of(rl, "fx ball"); ballParsed = null; return this; }

        /** Where the cast plays it: blocks along the aim at most (-1 = not stated), and whether its origin is the aimed point instead of the caster's feet. */
        public float range = -1;
        public boolean aim;

        @Info("Played at the caster's feet, reaching at most this many blocks along the aim (e.g. a ground row stopped by fxRay): codex pages show it at that length")
        public Def range(double blocks) { range = (float) blocks; aim = false; return this; }

        @Info("Played where the cast lands, at most this many blocks along the aim (its origin is that point, e.g. a strike or a mark on the target): codex pages show it that far ahead of the caster")
        public Def aim(double blocks) { range = (float) blocks; aim = true; return this; }

        /** The parsed ball file, null without one. */
        public com.bluelotuscoding.eidolonunchained.fx.FxBall ball() {
            var b = ballParsed;
            if (b == null && ballFile != null) {
                var json = FxSequence.json(ballFile);
                if (json != null) ballParsed = b = com.bluelotuscoding.eidolonunchained.fx.FxBall.read(json);
            }
            return b;
        }

        public List<FxHits.Spawn> spawns() {
            List<FxHits.Spawn> s = spawns;
            if (s == null && damage != null) spawns = s = FxHits.read(FxSequence.json(damage));
            return s == null ? List.of() : s;
        }

        public FxSequence sequence() {
            FxSequence s = parsed;
            if (s == null && sequence != null) {
                var seq = FxSequence.json(sequence);
                if (seq != null) parsed = s = new FxSequence(seq, anchors == null ? null : FxSequence.json(anchors));
            }
            return s;
        }
    }

    public static Def fx(String id) {
        var rl = Ids.of(id, "fx id");
        var def = new Def(rl);
        DEFS.put(rl, def);
        return def;
    }

    /** Forget every declaration; EUKubeJSPlugin calls it as each startup script load begins. */
    public static void reset() {
        DEFS.clear();
        com.bluelotuscoding.eidolonunchained.fx.FxBall.clearCache();
    }

    /**
     * Model space (units, 16 = 1 block) to world, without the position: model +Z (the kit's aim axis) along the look of
     * this yaw and pitch, +X to its left, then scale. The skill's offline camera sits on model +Z looking back, so an
     * effect meant to face a viewer is played with the viewer's yaw + 180.
     */
    public static Matrix4f turn(float yaw, float pitch, float scale) {
        return new Matrix4f().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch)).scale(scale / 16f);
    }

    /**
     * Play effect {@code id} at {@code pos} with model +Z along yaw / pitch (see {@link #turn}). opts: scale (1), seed (0 =
     * the offline frames' particles), anchors: {name: [x, y, z]} world positions replacing point anchors (e.g. impact on
     * the target), length: blocks along +Z where it stops (a hit, see {@link #ray}; rows past it are cut, end bursts move
     * onto it), delay: ticks before it starts (pass the same to {@link #hits}). On the server it places the light and sends it to every client tracking that chunk; on a client it plays there only.
     */
    public static boolean play(Level level, String id, Vec3 pos, float yaw, float pitch, Map<String, Object> opts) {
        var def = DEFS.get(Ids.of(id, "fx id"));
        if (def == null) {
            EidolonUnchained.LOGGER.warn("fx: no effect {} (declare it with EidolonUnchained.fx in a startup script)", id);
            return false;
        }
        float scale = (float) num(opts, "scale", 1);
        int seed = (int) num(opts, "seed", 0);
        Map<String, float[]> over = new HashMap<>();
        if (opts != null && opts.get("anchors") instanceof Map<?, ?> m) {
            Matrix4f inv = turn(yaw, pitch, scale).invert();
            for (var e : m.entrySet()) {
                if (!(e.getValue() instanceof List<?> l) || l.size() < 3) continue;
                Vector3f v = inv.transformDirection(new Vector3f((float) (dbl(l.get(0)) - pos.x), (float) (dbl(l.get(1)) - pos.y), (float) (dbl(l.get(2)) - pos.z)));
                over.put(String.valueOf(e.getKey()), new float[]{v.x, v.y, v.z});
            }
        }
        float length = (float) num(opts, "length", -1);
        int delay = Math.max(0, (int) num(opts, "delay", 0));
        var packet = new FxPlayPacket(def.id, pos.x, pos.y, pos.z, yaw, pitch, scale, seed, length, delay, over, level.getGameTime());
        if (level.isClientSide) {
            FxPlayPacket.playHere(packet);
            return true;
        }
        if (level instanceof ServerLevel sl) {
            var seq = def.sequence();
            if (seq != null && length >= 0) seq = cut(seq, length, scale);
            if (seq != null) FxLights.start(sl, seq, over, pos, turn(yaw, pitch, scale), delay);
            EUNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> sl.getChunkAt(net.minecraft.core.BlockPos.containing(pos))), packet);
        }
        return true;
    }

    /**
     * The sequence for a hit {@code length} blocks out: its length table's entry (the longest at or below the hit) when
     * it has one, else the baked rows cut at {@link #clipZ}.
     */
    public static FxSequence cut(FxSequence seq, float length, float scale) {
        var e = seq.lengthEntry(length / scale);
        return e != null ? e.seq() : seq.clip(clipZ(length, scale));
    }

    /** How far past the hit a stopped effect still runs (blocks) when the sequence has no length table. */
    public static final float REACH = 0.4f;

    /** The impact's strike radius (model units): more than a length table step (4), so it reaches what the row stopped on. */
    public static final float IMPACT_RADIUS = 6;

    /** The cut along model +Z, in model units, for a hit {@code length} blocks out. */
    public static float clipZ(float length, float scale) {
        return (length + REACH) * 16 / scale;
    }

    /**
     * Stop on hit: blocks from {@code from}'s feet along its flat aim (yaw only) to the first solid block or living entity
     * (not {@code from}), at knee height, up to {@code max}. A ground effect passes the result as opts.length.
     */
    public static double ray(net.minecraft.world.entity.Entity from, double max) {
        return (double) cast(from, max)[0];
    }

    /** {@link #ray}'s distance and the creature it stopped on (null for a block or nothing). */
    private static Object[] cast(net.minecraft.world.entity.Entity from, double max) {
        var level = from.level();
        double yaw = Math.toRadians(from.getYRot());
        Vec3 dir = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 start = from.position().add(0, 0.4, 0), end = start.add(dir.scale(max));
        double best = max;
        net.minecraft.world.entity.Entity on = null;
        var block = level.clip(new net.minecraft.world.level.ClipContext(start, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, from));
        if (block.getType() != net.minecraft.world.phys.HitResult.Type.MISS) best = Math.min(best, block.getLocation().distanceTo(start));
        var box = from.getBoundingBox().expandTowards(dir.scale(max)).inflate(1);
        for (var e : level.getEntities(from, box, e -> e instanceof net.minecraft.world.entity.LivingEntity && e.isAlive() && !e.isSpectator())) {
            var hit = e.getBoundingBox().clip(start, end);
            if (hit.isPresent() && hit.get().distanceTo(start) < best) { best = hit.get().distanceTo(start); on = e; }
        }
        return new Object[]{best, on};
    }

    /**
     * Where an aimed effect lands: on the creature {@link #ray} stops on (its feet, at its own height), else {@link #ray}
     * blocks along {@code from}'s flat aim from its feet.
     */
    public static Vec3 aimPoint(net.minecraft.world.entity.Entity from, double max) {
        var hit = cast(from, max);
        if (hit[1] instanceof net.minecraft.world.entity.Entity e) return e.position();
        double yaw = Math.toRadians(from.getYRot()), d = (double) hit[0];
        return from.position().add(-Math.sin(yaw) * d, 0, Math.cos(yaw) * d);
    }

    /**
     * Damage timing from the effect's damage.json: {@code onHit(entity)} runs once per entity per cast, on each spawn's
     * tick, for living entities inside that spawn's radius and height (not {@code caster}). opts: scale (1), length
     * (blocks; spawns past it never hit). Server only.
     */
    public static boolean hits(Level level, String id, net.minecraft.world.entity.Entity caster, Vec3 pos, float yaw, Map<String, Object> opts,
                               java.util.function.Consumer<net.minecraft.world.entity.Entity> onHit) {
        var def = DEFS.get(Ids.of(id, "fx id"));
        if (def == null || !(level instanceof ServerLevel sl)) return false;
        float scale = (float) num(opts, "scale", 1);
        double length = num(opts, "length", -1);
        int delay = Math.max(0, (int) num(opts, "delay", 0));
        FxHits.start(sl, hitSpawns(def, length, scale), caster, pos, turn(yaw, 0, scale), scale, Float.MAX_VALUE, delay, onHit);
        return true;
    }

    /**
     * The damage spawns {@link #hits} runs for {@code length} blocks (below 0: all of them); the codex page shows the same.
     * A row cut by a length table also strikes at its impact (effect-logic 3.11: stop at the first hit and hit it): the
     * table's entry is the one at or below the hit, so its last spike can fall short of what stopped it; the impact sits on
     * the entry's end, within a table step of the hit, and {@link #IMPACT_RADIUS} covers that step.
     */
    public static List<FxHits.Spawn> hitSpawns(Def def, double length, float scale) {
        var e = length < 0 || def.sequence() == null ? null : def.sequence().lengthEntry((float) length / scale);
        if (e != null) {
            List<FxHits.Spawn> out = new java.util.ArrayList<>(e.damage());
            if (e.seq().anchors.get("impact") instanceof List<?> imp && !imp.isEmpty() && imp.get(0) instanceof FxSequence.Entry at && at.p() != null)
                out.add(new FxHits.Spawn(at.f() * 20 / def.sequence().fps, at.p()[0], 0, at.p()[2], IMPACT_RADIUS, 16, 0,
                        def.spawns().isEmpty() ? 0 : def.spawns().get(0).damage()));
            out.sort(java.util.Comparator.comparingDouble(FxHits.Spawn::tick));
            return out;
        }
        if (length < 0) return def.spawns();
        float maxZ = clipZ((float) length, scale);
        List<FxHits.Spawn> keep = new java.util.ArrayList<>();
        for (var s : def.spawns()) if (s.z() <= maxZ) keep.add(s);
        return keep;
    }

    private static double num(Map<String, Object> opts, String k, double def) {
        return opts != null && opts.get(k) instanceof Number n ? n.doubleValue() : def;
    }

    private static double dbl(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }
}
