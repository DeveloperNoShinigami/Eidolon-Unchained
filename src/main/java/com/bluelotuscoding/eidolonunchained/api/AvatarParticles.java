package com.bluelotuscoding.eidolonunchained.api;

import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code EidolonUnchained.avatarParticles('mypack:god_avatar').emit('lantern_wisp', {particle: 'wisp', color: [73, 198, 217]})}
 * - Eidolon particles that follow a GeckoLib entity's animated model (EntityJS avatars included). {@code where} is a
 * locator in the entity's geo file, or a bone name (its pivot). Only entity types a script names here get the client
 * handler's attention: with no script, nothing runs.
 */
public final class AvatarParticles {
    /** One emitter; the client handler reads these fields. */
    public record Emitter(String where, String particle, float[] color, float[] color2, double rate, float scale, int life,
                          float alpha, double spread, double[] velocity, double drift, double ring) {
    }

    public static final Map<ResourceLocation, List<Emitter>> BY_ENTITY = new ConcurrentHashMap<>();

    private final List<Emitter> emitters;

    AvatarParticles(ResourceLocation entityType) {
        this.emitters = BY_ENTITY.computeIfAbsent(entityType, k -> new ArrayList<>());   // repeated declarations in one load add up
    }

    /** Forget every declaration; EUKubeJSPlugin calls it as each startup script load begins (first load and reloads). */
    public static void reset() {
        BY_ENTITY.clear();
    }

    @Info("Emit from a locator or bone: {particle: 'wisp'|'flame'|'sparkle'|'smoke'|'bubble', color: [r,g,b], color2: [r,g,b] (fades to), "
            + "rate (per tick, fractions allowed; default 0.3), scale (0.25), life (ticks, 20), alpha (0.6), spread (random offset in blocks, 0.05), "
            + "velocity: [x,y,z] (blocks/tick, default [0, 0.01, 0]), drift (random velocity, 0.005), ring (radius in model pixels: random points on a circle "
            + "around the spot in the bone's own X-Y plane, e.g. a halo; default 0)}")
    public AvatarParticles emit(String where, Map<String, Object> opts) {
        float[] color = rgb(opts.get("color"), new float[]{1f, 1f, 1f});
        emitters.add(new Emitter(where, str(opts.get("particle"), "wisp"), color, rgb(opts.get("color2"), color),
                num(opts.get("rate"), 0.3), (float) num(opts.get("scale"), 0.25), (int) num(opts.get("life"), 20),
                (float) num(opts.get("alpha"), 0.6), num(opts.get("spread"), 0.05), vec(opts.get("velocity"), new double[]{0, 0.01, 0}),
                num(opts.get("drift"), 0.005), num(opts.get("ring"), 0)));
        return this;
    }

    private static String str(Object o, String def) {
        return o == null ? def : o.toString();
    }

    private static double num(Object o, double def) {
        return o instanceof Number n ? n.doubleValue() : def;
    }

    private static double[] vec(Object o, double[] def) {
        if (!(o instanceof List<?> l) || l.size() < 3) return def;
        return new double[]{num(l.get(0), 0), num(l.get(1), 0), num(l.get(2), 0)};
    }

    private static float[] rgb(Object o, float[] def) {
        double[] v = vec(o, null);
        return v == null ? def : new float[]{(float) v[0] / 255f, (float) v[1] / 255f, (float) v[2] / 255f};
    }
}
