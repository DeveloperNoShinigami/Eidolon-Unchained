package com.bluelotuscoding.eidolonunchained.fx;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.FxEffects;
import com.bluelotuscoding.eidolonunchained.api.ScriptedSpell;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A chant's charge and carrier (effect-logic 3.13), a {@code bluelotus:fx-ball/1} file declared with
 * {@code fx(id).ball(rl)}: it floats in front of the casting hand while the signs go in and grows one eased step per sign
 * ({@link #size}), and on the cast leaves on the cast animation's {@code release} event ({@link #releaseTick}) and arcs
 * down into the ground {@link #dip} blocks ahead in {@link #flightTicks}, where the effect's {@code dip} row starts.
 * This is the one timing source for the server (damage, effect delay), the world client and previews.
 */
public record FxBall(String glow, String core, float[] color, float[] sizes, float ease, float pulseAmp, float pulsePeriod,
                     float reach, float[] hold, int feed, int collapse, float speed, float dip, float arc) {

    public static FxBall read(JsonObject o) {
        float[] pulse = floats(o.get("pulse"), new float[]{0, 1});
        return new FxBall(str(o, "glow", "halo_soft"), str(o, "core", "flash"), floats(o.get("color"), new float[]{1, 1, 1}),
                floats(o.get("sizes"), new float[]{0.3f}), num(o, "ease", 4), pulse[0], Math.max(1, pulse[1]), num(o, "reach", 0.5f),
                floats(o.get("hold"), new float[]{0.25f, 1.3f, 1.2f}), (int) num(o, "feed", 4), (int) num(o, "collapse", 3),
                Math.max(0.05f, num(o, "speed", 0.5f)), num(o, "dip", 1), num(o, "arc", 0.3f));
    }

    /**
     * Size in blocks with {@code signs} signs in, {@code since} ticks after the last one went in: an ease-out step from the
     * previous sign's size to this one over {@code ease} ticks, then a soft pulse. 0 signs = no ball; more signs than
     * sizes keep the last size.
     */
    public float size(int signs, float since) {
        if (signs <= 0) return 0;
        float to = sizes[Math.min(signs, sizes.length) - 1], from = signs == 1 ? 0 : sizes[Math.min(signs - 1, sizes.length) - 1];
        float u = Math.min(1, Math.max(0, since / Math.max(0.001f, ease))), e = 1 - (1 - u) * (1 - u) * (1 - u);
        return (from + (to - from) * e) * (1 + pulseAmp * (float) Math.sin(since * 2 * Math.PI / pulsePeriod));
    }

    /** Ticks from release to the dip: the arc from the nominal hold point (right, up, forward) to the dip point at {@code speed}. */
    public int flightTicks() {
        double dx = hold[0], dy = hold[1], dz = hold[2] - dip;
        double straight = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double path = Math.sqrt(straight * straight + 4 * arc * arc);         // the bowed path, near enough for a short arc
        return Math.max(1, (int) Math.ceil(path / speed - 1e-4));
    }

    /** Where the ball is {@code u} (0..1) of the way from {@code from} to {@code to}: a straight line lifted by the arc. */
    public double[] flight(double[] from, double[] to, float u) {
        double lift = 4 * arc * u * (1 - u);
        return new double[]{from[0] + (to[0] - from[0]) * u, from[1] + (to[1] - from[1]) * u + lift, from[2] + (to[2] - from[2]) * u};
    }

    // ---- the chain's timing, shared by the server, the world client and previews ----

    private static final Map<String, Integer> RELEASE = new ConcurrentHashMap<>();

    public static void clearCache() {
        RELEASE.clear();
    }

    /**
     * The tick of the {@code release} event in a Player Animator animation file (Bedrock {@code "timeline": {"0.2":
     * "release"}}; Player Animator ignores the key, so it rides in the same file the body plays): the animation named by
     * {@code animId}'s path in any {@code assets/<namespace>/player_animation/*.json}. 0 when there is none.
     */
    public static int releaseTick(String animId) {
        if (animId == null || animId.isEmpty()) return 0;
        return RELEASE.computeIfAbsent(animId, FxBall::findRelease);
    }

    private static int findRelease(String animId) {
        var rl = ResourceLocation.tryParse(animId);
        if (rl == null) return 0;
        for (JsonObject file : animationFiles(rl.getNamespace())) {
            if (!file.has("animations")) continue;
            for (var e : file.getAsJsonObject("animations").entrySet()) {
                if (!e.getKey().toLowerCase(java.util.Locale.ROOT).equals(rl.getPath()) || !e.getValue().isJsonObject()) continue;
                var anim = e.getValue().getAsJsonObject();
                if (!anim.has("timeline")) return 0;
                for (var k : anim.getAsJsonObject("timeline").entrySet())
                    // the tick Player Animator puts a key at that time on: it truncates (int) (seconds * 20)
                    if (k.getValue().toString().contains("release")) return (int) (Float.parseFloat(k.getKey()) * 20f);
                return 0;
            }
        }
        EidolonUnchained.LOGGER.warn("fx: no animation {} with a release event in assets/{}/player_animation/", animId, rl.getNamespace());
        return 0;
    }

    private static java.util.List<JsonObject> animationFiles(String ns) {
        var out = new java.util.ArrayList<JsonObject>();
        if (FMLEnvironment.dist.isClient()) out.addAll(com.bluelotuscoding.eidolonunchained.client.FxClient.jsonFiles(ns, "player_animation"));
        if (!out.isEmpty()) return out;
        // a server reads the KubeJS assets folder, then the mod jar of that namespace
        var dirs = new java.util.ArrayList<Path>();
        dirs.add(dev.latvian.mods.kubejs.KubeJSPaths.ASSETS.resolve(ns).resolve("player_animation"));
        var mod = ModList.get().getModFileById(ns);
        if (mod != null) dirs.add(mod.getFile().findResource("assets", ns, "player_animation"));
        for (Path d : dirs) {
            if (!Files.isDirectory(d)) continue;
            try (var files = Files.list(d)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".json")).toList())
                    try (var r = new InputStreamReader(Files.newInputStream(f), StandardCharsets.UTF_8)) {
                        out.add(JsonParser.parseReader(r).getAsJsonObject());
                    } catch (Exception ex) {
                        EidolonUnchained.LOGGER.warn("fx: cannot read {}: {}", f, ex.toString());
                    }
            } catch (java.io.IOException ignored) {
            }
        }
        return out;
    }

    /** The tick the effect's {@code dip} row starts (its first entry's frame), 0 when the sequence has none. */
    public static float dipTick(FxSequence seq) {
        if (seq == null || !(seq.anchors.get("dip") instanceof java.util.List<?> row) || row.isEmpty()) return 0;
        return ((FxSequence.Entry) row.get(0)).f() * 20 / seq.fps;
    }

    /** Ticks from the cast to the dip: the cast animation's release event plus the ball's flight. */
    public static int dipAfterCast(String castAnimation, FxBall ball) {
        return releaseTick(castAnimation) + (ball == null ? 0 : ball.flightTicks());
    }

    /**
     * The delay to play a chant's castFx with (opts.delay for playFx and fxHits) so its dip row starts where and when the
     * ball lands: release + flight - the sequence's dip tick, at least 0. 0 for a chant without castFx or a ball.
     */
    public static int castDelay(ResourceLocation chant) {
        var spell = elucent.eidolon.registries.Spells.find(chant);
        String fx = ScriptedSpell.castFx(spell);
        var def = fx.isEmpty() ? null : FxEffects.DEFS.get(new ResourceLocation(fx));
        if (def == null || def.ball() == null) return 0;
        return Math.max(0, Math.round(dipAfterCast(ScriptedSpell.animation(spell, true), def.ball()) - dipTick(def.sequence())));
    }

    private static String str(JsonObject o, String k, String d) {
        return o.has(k) ? o.get(k).getAsString() : d;
    }

    private static float num(JsonObject o, String k, float d) {
        return o.has(k) ? o.get(k).getAsFloat() : d;
    }

    private static float[] floats(JsonElement e, float[] d) {
        if (e == null || !e.isJsonArray()) return d;
        var a = e.getAsJsonArray();
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }
}
