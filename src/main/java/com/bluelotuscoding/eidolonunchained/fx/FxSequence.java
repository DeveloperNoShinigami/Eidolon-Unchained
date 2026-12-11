package com.bluelotuscoding.eidolonunchained.fx;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A {@code bluelotus:fx-sequence/1} file (the minecraft-art skill's cast.sequence.json) with its anchors, read the way
 * the offline compositor scripts/vfx/cast_frames.cjs reads it: layers light / decal / billboard / emitter, curves
 * [[frame, value], ...] (linear, held at the ends), {@code "@name"} anchors and {@code "along"} per-spawn copies. The
 * server uses the light layers, the client everything. Positions stay in model units (16 = 1 block).
 */
public final class FxSequence {
    public enum Type { LIGHT, DECAL, BILLBOARD, EMITTER }

    /** cast_frames curveAt: a number, or [[frame, value], ...] linear between keys and held past both ends. */
    public static final class Curve {
        public final float[] f, v;

        public Curve(float[] f, float[] v) {
            this.f = f;
            this.v = v;
        }

        public float at(float x) {
            if (x <= f[0]) return v[0];
            for (int i = 1; i < f.length; i++)
                if (x <= f[i]) {
                    float d = f[i] - f[i - 1];
                    return v[i - 1] + (v[i] - v[i - 1]) * (d == 0 ? 1 : (x - f[i - 1]) / d);
                }
            return v[v.length - 1];
        }

        public float last() {
            return f[f.length - 1];
        }

        Curve shift(float df) {
            float[] g = f.clone();
            for (int i = 0; i < g.length; i++) g[i] += df;
            return new Curve(g, v);
        }

        Curve times(float k) {
            float[] w = v.clone();
            for (int i = 0; i < w.length; i++) w[i] *= k;
            return new Curve(f, w);
        }

        static Curve of(JsonElement e) {
            if (e == null || e.isJsonNull()) return null;
            if (e.isJsonPrimitive()) return new Curve(new float[]{0}, new float[]{e.getAsFloat()});
            JsonArray a = e.getAsJsonArray();
            float[] f = new float[a.size()], v = new float[a.size()];
            for (int i = 0; i < a.size(); i++) {
                f[i] = a.get(i).getAsJsonArray().get(0).getAsFloat();
                v[i] = a.get(i).getAsJsonArray().get(1).getAsFloat();
            }
            return new Curve(f, v);
        }

        static boolean isCurve(JsonElement e) {
            return e != null && e.isJsonArray() && !e.getAsJsonArray().isEmpty() && e.getAsJsonArray().get(0).isJsonArray();
        }
    }

    /** One row entry of a list anchor ({@code path_spawns} etc.): named points (p, tip, mid, dir...), its frame and scale. */
    public record Entry(Map<String, float[]> points, float f, float scale) {
        public float[] p() {
            return points.get("p");
        }

        public float[] dir() {
            return points.get("dir");
        }
    }

    /** One layer after the "along" expansion. Unused fields are null / 0. */
    public static final class Layer {
        public Type type;
        public String parent, tex, emitter, source;
        public boolean add;
        public float[] at, dir;
        public Curve level, alpha, fade, size, grow;
        /** Billboards: "open" scales the height only (0 shut .. 1 open, an eye opening); "tint" [r, g, b] 0..1. */
        public Curve open;
        public float[] tint;
        public float zBias, from, to;
    }

    public final float fps;
    public final int frames;
    /** The light's colour ("lightColor": "#rrggbb", 0..1 each), null = the effect's glowmask average. */
    public final float[] lightColor;
    private final JsonArray rawLayers;
    /** Anchor name -> float[3] (a point) or List&lt;Entry&gt; (a row). */
    public final Map<String, Object> anchors;
    /** The layers with the file's own anchors (no overrides). */
    public final List<Layer> layers;
    /** Frames each point anchor's layers move by (a {@link #clip} retimes anchors it pulled back to the hit). */
    private final Map<String, Float> shiftOf;

    /**
     * One row of the sequence's {@code "length"} table (a stop-on-hit effect baked at its longest): spike slots kept, the
     * factor on each kept slot's bone scale and animated offset, and this length's anchors and damage areas.
     */
    public record LengthEntry(float length, int slots, float[] boneScale, FxSequence seq, List<FxHits.Spawn> damage) {
    }

    /** Sorted by length; empty when the sequence has no length table. */
    private final List<LengthEntry> table;

    public FxSequence(JsonObject seq, JsonObject anchorFile) {
        fps = seq.has("fps") ? seq.get("fps").getAsFloat() : 24;
        frames = seq.has("frames") ? seq.get("frames").getAsInt() : 25;
        lightColor = seq.has("lightColor") ? rgb(seq.get("lightColor").getAsString()) : null;
        rawLayers = seq.has("layers") ? seq.getAsJsonArray("layers") : new JsonArray();
        shiftOf = Map.of();
        // the anchors: their own file (anchors.json), else the sequence's own "anchors" block
        JsonObject a = anchorFile != null ? anchorFile.has("anchors") ? anchorFile.getAsJsonObject("anchors") : anchorFile
                : seq.has("anchors") && seq.get("anchors").isJsonObject() ? seq.getAsJsonObject("anchors") : new JsonObject();
        anchors = anchors(a);
        layers = expand(Map.of());
        table = new ArrayList<>();
        if (seq.has("length") && seq.getAsJsonObject("length").has("table"))
            for (JsonElement el : seq.getAsJsonObject("length").getAsJsonArray("table")) {
                JsonObject o = el.getAsJsonObject();
                var ks = o.getAsJsonArray("boneScale");
                float[] k = new float[ks.size()];
                for (int i = 0; i < k.length; i++) k[i] = ks.get(i).getAsFloat();
                JsonObject dmg = new JsonObject();
                if (o.has("damage")) dmg.add("spawns", o.get("damage"));
                table.add(new LengthEntry(o.get("length").getAsFloat(), o.get("slots").getAsInt(), k,
                        new FxSequence(this, anchors(o.getAsJsonObject("anchors")), Map.of()), FxHits.read(dmg)));
            }
        table.sort(java.util.Comparator.comparingDouble(LengthEntry::length));
    }

    /** The length table's entry for a hit {@code blocks} out (model blocks): the longest at or below it, else the shortest; null without a table. */
    public LengthEntry lengthEntry(float blocks) {
        if (table.isEmpty()) return null;
        LengthEntry best = table.get(0);
        for (LengthEntry e : table) if (e.length() <= blocks + 1e-4f) best = e;
        return best;
    }

    private static Map<String, Object> anchors(JsonObject a) {
        Map<String, Object> anchors = new HashMap<>();
        for (var e : a.entrySet()) {
            if (e.getValue().isJsonArray() && e.getValue().getAsJsonArray().size() == 3 && e.getValue().getAsJsonArray().get(0).isJsonPrimitive()) {
                anchors.put(e.getKey(), vec(e.getValue()));
            } else if (e.getValue().isJsonArray()) {
                List<Entry> row = new ArrayList<>();
                for (JsonElement el : e.getValue().getAsJsonArray()) {
                    if (el.isJsonArray()) { row.add(new Entry(Map.of("p", vec(el)), 0, 1)); continue; }
                    JsonObject o = el.getAsJsonObject();
                    Map<String, float[]> pts = new HashMap<>();
                    for (var k : o.entrySet()) if (k.getValue().isJsonArray()) pts.put(k.getKey(), vec(k.getValue()));
                    row.add(new Entry(pts, o.has("f") ? o.get("f").getAsFloat() : 0, o.has("scale") ? o.get("scale").getAsFloat() : 1));
                }
                anchors.put(e.getKey(), row);
            }
        }
        return anchors;
    }

    private FxSequence(FxSequence src, Map<String, Object> anchors, Map<String, Float> shiftOf) {
        fps = src.fps;
        frames = src.frames;
        lightColor = src.lightColor;
        rawLayers = src.rawLayers;
        this.anchors = anchors;
        this.shiftOf = shiftOf;
        table = List.of();
        layers = expand(Map.of());
    }

    /**
     * Stop on hit: the effect cut at {@code maxZ} model units along +Z (the aim). Row entries past it go (with them their
     * copies of every along layer: spikes, decals, lights, particles), and a point anchor past it (an end burst such as
     * the shatter) moves back onto the hit, retimed to the frame the longest row reaches the hit instead of its own z.
     */
    public FxSequence clip(float maxZ) {
        List<Entry> path = null;
        for (Object o : anchors.values())
            if (o instanceof List<?> row && !row.isEmpty()) {
                @SuppressWarnings("unchecked") List<Entry> r = (List<Entry>) row;
                if (path == null || zMax(r) > zMax(path) || zMax(r) == zMax(path) && r.size() > path.size()) path = r;
            }
        Map<String, Object> cut = new HashMap<>();
        Map<String, Float> shift = new HashMap<>();
        for (var e : anchors.entrySet()) {
            if (e.getValue() instanceof float[] p) {
                if (p[2] > maxZ && !e.getKey().endsWith("_dir")) {
                    cut.put(e.getKey(), new float[]{p[0], p[1], maxZ});
                    if (path != null) shift.put(e.getKey(), frameAt(path, maxZ) - frameAt(path, p[2]));
                } else cut.put(e.getKey(), p);
            } else {
                List<Entry> keep = new ArrayList<>();
                for (Object o : (List<?>) e.getValue()) if (((Entry) o).p()[2] <= maxZ) keep.add((Entry) o);
                cut.put(e.getKey(), keep);
            }
        }
        return new FxSequence(this, cut, shift);
    }

    private static float zMax(List<Entry> row) {
        float m = -Float.MAX_VALUE;
        for (Entry e : row) m = Math.max(m, e.p()[2]);
        return m;
    }

    /** The frame a row reaches depth z (linear between its entries by z, held at its ends). */
    private static float frameAt(List<Entry> row, float z) {
        List<Entry> r = new ArrayList<>(row);
        r.sort(java.util.Comparator.comparingDouble(e -> e.p()[2]));
        if (z <= r.get(0).p()[2]) return r.get(0).f();
        for (int i = 1; i < r.size(); i++) {
            Entry a = r.get(i - 1), b = r.get(i);
            if (z <= b.p()[2]) {
                float d = b.p()[2] - a.p()[2];
                return a.f() + (b.f() - a.f()) * (d == 0 ? 1 : (z - a.p()[2]) / d);
            }
        }
        return r.get(r.size() - 1).f();
    }

    /** The layers with some point anchors replaced (model units); cast_frames expandAlong. */
    public List<Layer> expand(Map<String, float[]> overrides) {
        List<Layer> out = new ArrayList<>();
        for (JsonElement el : rawLayers) {
            JsonObject l = el.getAsJsonObject();
            String along = str(l, "along");
            if (along == null) {
                out.add(layer(l, null, overrides));
                continue;
            }
            if (!(anchors.get(along.substring(1)) instanceof List<?> row)) {
                EidolonUnchained.LOGGER.warn("fx: no row anchor {} for an along layer", along);
                continue;
            }
            for (Object o : row) out.add(layer(l, (Entry) o, overrides));
        }
        return out;
    }

    private Layer layer(JsonObject l, Entry e, Map<String, float[]> overrides) {
        Layer y = new Layer();
        y.type = Type.valueOf(str(l, "type").toUpperCase());
        y.parent = str(l, "parent");
        y.tex = str(l, "tex");
        y.emitter = str(l, "emitter");
        y.source = str(l, "source");
        y.add = "add".equals(str(l, "blend")) || "additive".equals(str(l, "blend"));
        y.zBias = l.has("zBias") ? l.get("zBias").getAsFloat() : 0;
        String atName = e == null && l.has("at") && l.get("at").isJsonPrimitive() ? l.get("at").getAsString().substring(1) : null;
        float df = e != null ? e.f() : atName != null ? shiftOf.getOrDefault(atName, 0f) : 0;
        y.from = (l.has("from") ? l.get("from").getAsFloat() : 0) + df;
        y.to = (l.has("to") ? l.get("to").getAsFloat() : y.from - df) + df;
        y.level = shifted(l, "level", df);
        y.alpha = shifted(l, "alpha", df);
        y.size = shifted(l, "size", df);
        y.grow = shifted(l, "grow", df);
        y.open = shifted(l, "open", df);
        y.tint = l.has("tint") ? vec(l.get("tint")) : null;
        y.fade = Curve.of(l.get("fade"));                       // stays in clip frames, so every copy ends together
        if (e != null) {
            String point = str(l, "point");
            y.at = e.points().get(point == null ? "p" : point);
            if (l.has("scaleSize") && l.get("scaleSize").getAsBoolean() && y.size != null) y.size = y.size.times(e.scale());
        } else {
            y.at = point(l.get("at"), overrides);
        }
        y.dir = l.has("dir") ? point(l.get("dir"), overrides) : e != null ? e.dir() : null;
        return y;
    }

    private static Curve shifted(JsonObject l, String k, float df) {
        Curve c = Curve.of(l.get(k));
        return c != null && df != 0 && Curve.isCurve(l.get(k)) ? c.shift(df) : c;
    }

    private float[] point(JsonElement el, Map<String, float[]> overrides) {
        if (el == null || el.isJsonNull()) return null;
        if (el.isJsonArray()) return vec(el);
        String name = el.getAsString().substring(1);
        float[] o = overrides.get(name);
        if (o != null) return o;
        return anchors.get(name) instanceof float[] p ? p : null;
    }

    /** The last frame any layer's curve or emitter window reaches (lights and spawns may run past the clip). */
    public float lastFrame(List<Layer> ls) {
        float last = frames - 1;
        for (Layer l : ls) {
            float end = Math.max(l.to, 0);
            for (Curve c : new Curve[]{l.level, l.alpha, l.size, l.grow}) if (c != null && c.f.length > 1) end = Math.max(end, c.last());
            if (l.fade != null && l.fade.f.length > 1) end = Math.min(end, l.fade.last());   // faded out by then
            last = Math.max(last, end);
        }
        return last;
    }

    private static float[] rgb(String hex) {
        int v = Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16);
        return new float[]{(v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f};
    }

    static float[] vec(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    // ---- reading files ----

    /**
     * An asset file as JSON. The client reads its resource packs; a server (which has no assets) reads the KubeJS
     * {@code kubejs/assets} folder, then the mod jar whose id is the namespace. Null when missing.
     */
    public static JsonObject json(ResourceLocation rl) {
        if (rl == null) return null;
        try (InputStream in = open(rl)) {
            if (in == null) {
                EidolonUnchained.LOGGER.warn("fx: missing file {}", rl);
                return null;
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception ex) {
            EidolonUnchained.LOGGER.warn("fx: cannot read {}: {}", rl, ex.toString());
            return null;
        }
    }

    private static InputStream open(ResourceLocation rl) throws java.io.IOException {
        if (FMLEnvironment.dist.isClient()) {
            InputStream in = com.bluelotuscoding.eidolonunchained.client.FxClient.openResource(rl);
            if (in != null) return in;
        }
        var file = dev.latvian.mods.kubejs.KubeJSPaths.ASSETS.resolve(rl.getNamespace()).resolve(rl.getPath());
        if (Files.isRegularFile(file)) return Files.newInputStream(file);
        var mod = ModList.get().getModFileById(rl.getNamespace());
        if (mod != null) {
            var p = mod.getFile().findResource("assets", rl.getNamespace(), rl.getPath());
            if (Files.isRegularFile(p)) return Files.newInputStream(p);
        }
        return null;
    }

    /** The offline compositor's PRNG (kit math.cjs rng, mulberry32), so a seed spawns the same particles as cast_frames. */
    public static final class Rng {
        private int a;

        public Rng(int seed) {
            a = seed;
        }

        public double next() {
            a += 0x6D2B79F5;
            int t = a;
            t = (t ^ (t >>> 15)) * (t | 1);
            t ^= t + (t ^ (t >>> 7)) * (t | 61);
            return ((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296.0;
        }
    }
}
