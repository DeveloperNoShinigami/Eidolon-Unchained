package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.FxEffects;
import com.bluelotuscoding.eidolonunchained.fx.FxSequence;
import com.bluelotuscoding.eidolonunchained.network.FxPlayPacket;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The client effect player: transient instances of {@link FxEffects} effects (not entities, nothing saved). Each draws
 * the GeckoLib model (its own pose from the clip keys, per-bone alpha and blend from fx.json, the glowmask additive),
 * ground decals and camera-facing billboards, and spawns preset particles, every layer timed by the sequence's curves
 * like scripts/vfx/cast_frames.cjs. Parsed once per effect; distance LOD, frustum culling, per-effect and global
 * particle caps; the per-frame paths reuse preallocated matrices and buffers.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class FxClient {
    /** Live fx particles allowed in the client across all effects. */
    public static final int GLOBAL_CAP = 1500;
    /** Checks only: when >= 0 every instance draws this sequence frame (particles keep their own clock). */
    public static float debugFrame = -1;
    /** Debug: log what each instance drew, once per tick (bones, decals, billboards, live particles). */
    public static boolean debugLog;
    private static int drewBones, drewDecals, drewBoards, loggedAge = -1;
    public static final List<Inst> INSTANCES = new ArrayList<>();

    private static final BufferBuilder BUILDER = new BufferBuilder(1 << 16);
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(BUILDER);
    private static final Matrix4f ROOT = new Matrix4f(), TMP = new Matrix4f();
    private static final Matrix3f NM = new Matrix3f(), VIEW_N = new Matrix3f();
    private static final Vector3f V = new Vector3f(), N = new Vector3f();
    private static final Vector4f P = new Vector4f();
    private static final BlockPos.MutableBlockPos MPOS = new BlockPos.MutableBlockPos();
    private static final float[] CH = new float[9];
    private static ClientLevel lastLevel;

    private FxClient() {
    }

    // ---------------------------------------------------------------- parsed effect (once per effect)

    /** One preset particle. blend 0 additive, 1 alpha, 2 cut-out; frames 0 random, 1 age, 2 loop. */
    public static final class Part {
        String[] textures;
        TextureAtlasSprite[] sprites;
        ResourceLocation[] spriteIds;
        int frames, frameTicks = 4, blend;
        boolean fullBright, collide;
        float[] life, size, speed, spin, sizeCurve, alphaCurve;
        float gravity, drag = 1;
        /** Blade-locked only: above 0 the quad lies along the blade, this many times longer than wide (a streak). */
        float stretch;
        /** Blade-locked only: 1 = tinted by the blade's god's core energy colour, 2 = its edge colour, 3 = the edge colour at full brightness (white sprites), 0 = as painted. */
        int tint;

        TextureAtlasSprite[] sprites() {
            if (sprites == null) {
                var atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
                sprites = new TextureAtlasSprite[spriteIds.length];
                for (int i = 0; i < spriteIds.length; i++) {
                    sprites[i] = atlas.getSprite(spriteIds[i]);
                    if (sprites[i].contents().name().getPath().equals("missingno"))
                        EidolonUnchained.LOGGER.warn("fx: particle sprite {} is not on the particle atlas (textures/particle/...png)", spriteIds[i]);
                }
            }
            return sprites;
        }
    }

    static final class Em {
        Part part;
        int burst, cap, shape; // shape 0 sphere, 1 disc, 2 points, 3 blade (a hexblade's .bladeFx)
        float rate, radius, cone = 60;
        float[] up;
        String source, direction;
        // blade: t (along, 0 guard..1 tip) and u (across, 0 left..1 right edge) ranges; edges: u on the two edge lines;
        // flow: t gained per tick; depth: blocks off the face, either side; growing: only while the blade grows
        float[] bt = {0, 1}, bu = {0, 1};
        boolean edges, growing;
        boolean segments;   // t only at the spine segments (the edge_l<k>/edge_r<k> pairs), not anywhere along the blade
        float flow, depth, bias;   // bias: blocks toward the camera when drawn (an outline over the core)
        float drift;   // u gained per tick away from the blade's middle (motes leaving the edges)
    }

    /** A keyed channel of the clip: times in frames, values xyz. */
    private record Chan(float[] t, float[] v) {
        void at(float f, float[] out, int o) {
            int n = t.length;
            if (f <= t[0] || n == 1) { out[o] = v[0]; out[o + 1] = v[1]; out[o + 2] = v[2]; return; }
            for (int i = 1; i < n; i++)
                if (f <= t[i]) {
                    float d = t[i] - t[i - 1], k = d == 0 ? 1 : (f - t[i - 1]) / d;
                    for (int j = 0; j < 3; j++) out[o + j] = v[(i - 1) * 3 + j] + (v[i * 3 + j] - v[(i - 1) * 3 + j]) * k;
                    return;
                }
            out[o] = v[(n - 1) * 3]; out[o + 1] = v[(n - 1) * 3 + 1]; out[o + 2] = v[(n - 1) * 3 + 2];
        }
    }

    /** A cube's quads flattened: per quad 4 x (x, y, z, u, v) and a normal; its own turn about its pivot, if any. */
    private record Cube(float[] v, float[] n, Matrix4f local) {
    }

    static final class Def {
        FxEffects.Def src;
        FxSequence seq;
        float fps = 24;
        // model
        int bones;
        int[] parent;
        float[] pivot, rot0;
        Chan[] rot, pos, scl;
        Cube[][] cubes;
        int[][] alphaOf;
        FxSequence.Curve[] alpha;
        float[] alphaNow, boneAlpha;
        boolean[] boneOn;
        int[] boneLight;
        /** The length table's spike slot of each bone (<name>_m<i>... / _s<i>..., -1 = none) and whether it is a _tip child. */
        int[] slot;
        boolean[] tip;
        RenderType[] boneType;
        boolean[] boneAdd;
        RenderType glow;
        List<RenderType> types = new ArrayList<>();
        Matrix4f[] mats;
        float modelRadius;
        // 2D and particles
        final Map<String, ResourceLocation> tex = new HashMap<>();
        final Map<String, Em> emitters = new HashMap<>();
        float[] lodDist = {16, 32, 48}, lodScale = {1, 0.5f, 0};
        int perEffectCap = 80;
        float radius;
        /** The light's colour (0..1): the sequence's lightColor, else the glowmask's average. */
        float[] light = {1, 1, 1};
        /** A blade body as one closed solid (see {@link #solid}): per quad 4 x (x, y, z, u, v) then its normal. */
        float[] solid;
        /** The model has a bone named {@code taper}: the blade body follows each cube row's width (see {@link #solid}). */
        boolean taper;
    }

    private static Def def(FxEffects.Def src) {
        if (src.client instanceof Def d) return d;
        Def d = new Def();
        d.src = src;
        d.seq = src.sequence();
        if (d.seq != null) d.fps = d.seq.fps;
        try {
            loadModel(d, src);
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.warn("fx {}: model not loaded: {}", src.id, e.toString());
            d.bones = 0;
        }
        loadPresets(d, src);
        // bounds: the model's reach and every anchor, plus a margin for particles
        float r = d.modelRadius;
        if (d.seq != null) for (Object a : d.seq.anchors.values()) {
            if (a instanceof float[] p) r = Math.max(r, len(p) / 16f);
            else for (Object e : (List<?>) a) r = Math.max(r, len(((FxSequence.Entry) e).p()) / 16f);
        }
        d.radius = r + 1.5f;
        d.light = d.seq != null && d.seq.lightColor != null ? d.seq.lightColor : glowAverage(src.glowmask);
        src.client = d;
        return d;
    }

    private static float len(float[] p) {
        return p == null ? 0 : (float) Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
    }

    private static void loadModel(Def d, FxEffects.Def src) {
        if (src.geo == null) return;
        var model = GeckoLibCache.getBakedModels().get(src.geo);
        if (model == null) {
            EidolonUnchained.LOGGER.warn("fx {}: GeckoLib has no geo {} (it must sit under assets/<ns>/geo/)", src.id, src.geo);
            return;
        }
        List<GeoBone> order = new ArrayList<>();
        List<Integer> parents = new ArrayList<>();
        for (GeoBone b : model.topLevelBones()) walk(b, -1, order, parents);
        int n = order.size();
        d.bones = n;
        d.parent = new int[n];
        d.pivot = new float[n * 3];
        d.rot0 = new float[n * 3];
        d.rot = new Chan[n];
        d.pos = new Chan[n];
        d.scl = new Chan[n];
        d.cubes = new Cube[n][];
        d.alphaOf = new int[n][];
        d.boneAlpha = new float[n];
        d.boneOn = new boolean[n];
        d.boneLight = new int[n];
        d.slot = new int[n];
        d.tip = new boolean[n];
        d.boneType = new RenderType[n];
        d.boneAdd = new boolean[n];
        d.mats = new Matrix4f[n];
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) {
            GeoBone b = order.get(i);
            index.put(b.getName(), i);
            if (b.getName().equals("taper")) d.taper = true;
            var sm = SLOT.matcher(b.getName());
            d.slot[i] = sm.find() ? Integer.parseInt(sm.group(1)) : -1;
            d.tip[i] = b.getName().endsWith("_tip");
            d.parent[i] = parents.get(i);
            d.pivot[i * 3] = b.getPivotX() / 16f;
            d.pivot[i * 3 + 1] = b.getPivotY() / 16f;
            d.pivot[i * 3 + 2] = b.getPivotZ() / 16f;
            d.rot0[i * 3] = b.getRotX();
            d.rot0[i * 3 + 1] = b.getRotY();
            d.rot0[i * 3 + 2] = b.getRotZ();
            d.mats[i] = new Matrix4f();
            List<Cube> cs = new ArrayList<>();
            for (GeoCube c : b.getCubes()) {
                var quads = c.quads();
                float[] v = new float[quads.length * 20], nn = new float[quads.length * 3];
                int q = 0;
                for (var quad : quads) {
                    if (quad == null) continue;
                    for (int k = 0; k < 4; k++) {
                        var vx = quad.vertices()[k];
                        v[q * 20 + k * 5] = vx.position().x();
                        v[q * 20 + k * 5 + 1] = vx.position().y();
                        v[q * 20 + k * 5 + 2] = vx.position().z();
                        v[q * 20 + k * 5 + 3] = vx.texU();
                        v[q * 20 + k * 5 + 4] = vx.texV();
                        d.modelRadius = Math.max(d.modelRadius, vx.position().length());
                    }
                    nn[q * 3] = quad.normal().x();
                    nn[q * 3 + 1] = quad.normal().y();
                    nn[q * 3 + 2] = quad.normal().z();
                    q++;
                }
                if (q < quads.length) { v = java.util.Arrays.copyOf(v, q * 20); nn = java.util.Arrays.copyOf(nn, q * 3); }
                var r = c.rotation();
                Matrix4f local = null;
                if (r.x != 0 || r.y != 0 || r.z != 0) {
                    float px = (float) c.pivot().x / 16f, py = (float) c.pivot().y / 16f, pz = (float) c.pivot().z / 16f;
                    local = new Matrix4f().translate(px, py, pz).rotateZYX((float) r.z, (float) r.y, (float) r.x).translate(-px, -py, -pz);
                }
                cs.add(new Cube(v, nn, local));
            }
            d.cubes[i] = cs.toArray(new Cube[0]);
        }
        // the clip
        float fps = d.fps;
        JsonObject anim = FxSequence.json(src.animation);
        if (anim != null && anim.has("animations")) {
            JsonObject clips = anim.getAsJsonObject("animations");
            String clip = src.clip != null && clips.has(src.clip) ? src.clip : clips.keySet().iterator().next();
            JsonObject bones = clips.getAsJsonObject(clip).getAsJsonObject("bones");
            if (bones != null) for (var e : bones.entrySet()) {
                Integer i = index.get(e.getKey());
                if (i == null) continue;
                JsonObject ch = e.getValue().getAsJsonObject();
                d.rot[i] = chan(ch.get("rotation"), fps);
                d.pos[i] = chan(ch.get("position"), fps);
                d.scl[i] = chan(ch.get("scale"), fps);
            }
        }
        // fx.json: per-bone alpha (seconds -> frames) and blend per root
        JsonObject fx = FxSequence.json(src.alpha);
        Map<String, String> blend = new HashMap<>();
        List<String> alphaNames = new ArrayList<>();
        List<FxSequence.Curve> alphaCurves = new ArrayList<>();
        if (fx != null) {
            if (fx.has("blend")) for (var e : fx.getAsJsonObject("blend").entrySet()) blend.put(e.getKey(), e.getValue().getAsString());
            if (fx.has("animations")) {
                JsonObject clips = fx.getAsJsonObject("animations");
                String clip = src.clip != null && clips.has(src.clip) ? src.clip : clips.keySet().iterator().next();
                JsonObject al = clips.getAsJsonObject(clip).getAsJsonObject("alpha");
                if (al != null) for (var e : al.entrySet()) {
                    var a = e.getValue().getAsJsonArray();
                    float[] t = new float[a.size()], v = new float[a.size()];
                    for (int k = 0; k < a.size(); k++) {
                        t[k] = a.get(k).getAsJsonArray().get(0).getAsFloat() * fps;
                        v[k] = a.get(k).getAsJsonArray().get(1).getAsFloat();
                    }
                    alphaNames.add(e.getKey());
                    alphaCurves.add(new FxSequence.Curve(t, v));
                }
            }
        }
        d.alpha = alphaCurves.toArray(new FxSequence.Curve[0]);
        d.alphaNow = new float[d.alpha.length];
        ResourceLocation tex = src.texture;
        Map<String, RenderType> byBlend = new HashMap<>();
        for (int i = 0; i < n; i++) {
            List<Integer> chain = new ArrayList<>();
            String bl = null;
            for (int b = i; b >= 0; b = d.parent[b]) {
                String name = order.get(b).getName();
                int k = alphaNames.indexOf(name);
                if (k >= 0) chain.add(k);
                if (blend.containsKey(name)) bl = blend.get(name);   // the nearest root that names one
            }
            d.alphaOf[i] = chain.stream().mapToInt(Integer::intValue).toArray();
            String b2 = bl == null ? "translucent_emissive" : bl;
            d.boneAdd[i] = b2.equals("additive") || b2.equals("add") || b2.equals("eyes");
            d.boneType[i] = tex == null ? null : byBlend.computeIfAbsent(b2, k -> type(k, tex));
        }
        d.types.addAll(byBlend.values());
        d.glow = src.glowmask == null ? null : RenderType.eyes(glowTexture(src.glowmask));
    }

    /**
     * The glowmask is premultiplied and drawn ONE, ONE (eyes), which ignores alpha; exporters leave colour under
     * alpha 0 (UV bleed), which would add a lit rectangle over every transparent texel. Load a copy once with that
     * colour cleared, so only texels the offline compositor glows (alpha > 0) add light.
     */
    private static ResourceLocation glowTexture(ResourceLocation rl) {
        var out = new ResourceLocation(rl.getNamespace(), rl.getPath().replace(".png", "") + "_fxglow");
        try (var in = openResource(rl)) {
            if (in == null) return rl;
            var img = com.mojang.blaze3d.platform.NativeImage.read(in);
            for (int y = 0; y < img.getHeight(); y++)
                for (int x = 0; x < img.getWidth(); x++)
                    if ((img.getPixelRGBA(x, y) >>> 24) == 0) img.setPixelRGBA(x, y, 0);
            Minecraft.getInstance().getTextureManager().register(out, new net.minecraft.client.renderer.texture.DynamicTexture(img));
            return out;
        } catch (java.io.IOException e) {
            EidolonUnchained.LOGGER.warn("fx glowmask {} not cleaned: {}", rl, e.toString());
            return rl;
        }
    }

    private static RenderType type(String blend, ResourceLocation tex) {
        return switch (blend) {
            case "additive", "add", "eyes" -> RenderType.eyes(tex);
            case "cutout" -> RenderType.entityCutoutNoCull(tex);
            case "emissive" -> RenderType.entityTranslucentEmissive(tex);    // a body that lights itself, opt-in
            default -> RenderType.entityTranslucent(tex);   // translucent / translucent_emissive: world-lit body; the glowmask carries the emission
        };
    }

    private static final java.util.regex.Pattern SLOT = java.util.regex.Pattern.compile("^[^_]+_(?:m|s)(\\d+)");

    private static void walk(GeoBone b, int parent, List<GeoBone> order, List<Integer> parents) {
        int me = order.size();
        order.add(b);
        parents.add(parent);
        for (GeoBone c : b.getChildBones()) walk(c, me, order, parents);
    }

    private static Chan chan(JsonElement el, float fps) {
        if (el == null) return null;
        if (el.isJsonArray()) {
            float[] v = vec3(el);
            return new Chan(new float[]{0}, v);
        }
        List<Map.Entry<String, JsonElement>> keys = new ArrayList<>(el.getAsJsonObject().entrySet());
        keys.sort(Comparator.comparingDouble(k -> Double.parseDouble(k.getKey())));
        float[] t = new float[keys.size()], v = new float[keys.size() * 3];
        for (int i = 0; i < keys.size(); i++) {
            t[i] = Float.parseFloat(keys.get(i).getKey()) * fps;
            JsonElement val = keys.get(i).getValue();
            if (val.isJsonObject()) val = val.getAsJsonObject().has("post") ? val.getAsJsonObject().get("post") : val.getAsJsonObject().get("vector");
            float[] x = vec3(val);
            System.arraycopy(x, 0, v, i * 3, 3);
        }
        return new Chan(t, v);
    }

    private static float[] vec3(JsonElement e) {
        var a = e.getAsJsonArray();
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            var x = a.get(Math.min(i, a.size() - 1));
            try { out[i] = x.getAsFloat(); } catch (NumberFormatException ex) { out[i] = 0; }   // molang is not supported
        }
        return out;
    }

    private static void loadPresets(Def d, FxEffects.Def src) {
        if (src.textures != null && d.seq != null)
            for (var l : d.seq.layers) if (l.tex != null) d.tex.computeIfAbsent(l.tex, t -> new ResourceLocation(src.textures + t + ".png"));
        var ball = src.ball();         // the chant ball draws from the same folder; preloaded with the rest
        if (ball != null && src.textures != null)
            for (String t : new String[]{ball.glow(), ball.core()}) d.tex.computeIfAbsent(t, x -> new ResourceLocation(src.textures + x + ".png"));
        JsonObject pre = FxSequence.json(src.presets);
        if (pre == null) return;
        Map<String, Part> parts = new HashMap<>();
        if (pre.has("particles")) for (var e : pre.getAsJsonObject("particles").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            Part p = new Part();
            var texs = o.getAsJsonArray("textures");
            p.textures = new String[texs.size()];
            p.spriteIds = new ResourceLocation[texs.size()];
            for (int i = 0; i < texs.size(); i++) {
                String t = texs.get(i).getAsString();
                p.textures[i] = t;
                String name = t.substring(t.indexOf(':') + 1);
                // the effect's own sprites ('fx:name' under its sprites prefix); anything else is a sprite id as is ('minecraft:soul_0')
                p.spriteIds[i] = new ResourceLocation(src.sprites != null && t.startsWith("fx:") ? src.sprites + name : t);
            }
            String fr = str(o, "frames", "random");
            p.frames = fr.equals("age") ? 1 : fr.equals("loop") ? 2 : 0;
            p.frameTicks = o.has("frameTicks") ? o.get("frameTicks").getAsInt() : 4;
            String bl = str(o, "blend", "additive");
            p.blend = bl.equals("additive") || bl.equals("add") ? 0 : bl.equals("alpha") ? 1 : 2;
            p.fullBright = !o.has("fullBright") || o.get("fullBright").getAsBoolean();
            p.collide = o.has("collide") && o.get("collide").getAsBoolean();
            p.life = arr(o, "life", new float[]{10, 10});
            p.size = arr(o, "size", new float[]{0.1f, 0.1f});
            p.speed = arr(o, "speed", new float[]{0, 0});
            p.spin = arr(o, "spin", null);
            p.sizeCurve = arr(o, "sizeCurve", null);
            p.alphaCurve = arr(o, "alphaCurve", null);
            p.gravity = o.has("gravity") ? o.get("gravity").getAsFloat() : 0;
            p.drag = o.has("drag") ? o.get("drag").getAsFloat() : 1;
            p.stretch = o.has("stretch") ? o.get("stretch").getAsFloat() : 0;
            p.tint = switch (str(o, "tint", "")) { case "core" -> 1; case "edge" -> 2; case "bright" -> 3; default -> 0; };
            parts.put(e.getKey(), p);
        }
        if (pre.has("emitters")) for (var e : pre.getAsJsonObject("emitters").entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            Em m = new Em();
            m.part = parts.get(str(o, "particle", ""));
            if (m.part == null) { EidolonUnchained.LOGGER.warn("fx {}: emitter {} names no particle", src.id, e.getKey()); continue; }
            m.burst = o.has("burst") ? o.get("burst").getAsInt() : 0;
            m.rate = o.has("rate") ? o.get("rate").getAsFloat() : 0;
            m.cap = o.has("cap") ? o.get("cap").getAsInt() : 16;
            JsonObject sh = o.has("shape") ? o.getAsJsonObject("shape") : new JsonObject();
            String st = str(sh, "type", "sphere");
            m.shape = st.equals("blade") ? 3 : st.equals("points") ? 2 : st.equals("disc") ? 1 : 0;
            m.bt = arr(sh, "t", m.bt);
            m.bu = arr(sh, "u", m.bu);
            m.edges = sh.has("edges") && sh.get("edges").getAsBoolean();
            m.growing = sh.has("growing") && sh.get("growing").getAsBoolean();
            m.segments = sh.has("segments") && sh.get("segments").getAsBoolean();
            m.flow = sh.has("flow") ? sh.get("flow").getAsFloat() : 0;
            m.depth = sh.has("depth") ? sh.get("depth").getAsFloat() : 0;
            m.bias = sh.has("bias") ? sh.get("bias").getAsFloat() : 0;
            m.drift = sh.has("drift") ? sh.get("drift").getAsFloat() : 0;
            m.radius = sh.has("radius") ? sh.get("radius").getAsFloat() : 0;
            m.source = str(sh, "source", null);
            m.direction = str(o, "direction", null);
            m.cone = o.has("cone") ? o.get("cone").getAsFloat() : 60;
            m.up = arr(o, "up", null);
            d.emitters.put(e.getKey(), m);
        }
        if (pre.has("budget")) {
            JsonObject b = pre.getAsJsonObject("budget");
            if (b.has("perEffectCap")) d.perEffectCap = b.get("perEffectCap").getAsInt();
            if (b.has("lod")) {
                var lod = b.getAsJsonArray("lod");
                d.lodDist = new float[lod.size()];
                d.lodScale = new float[lod.size()];
                for (int i = 0; i < lod.size(); i++) {
                    d.lodDist[i] = lod.get(i).getAsJsonObject().get("distance").getAsFloat();
                    d.lodScale[i] = lod.get(i).getAsJsonObject().get("scale").getAsFloat();
                }
            }
        }
    }

    /**
     * One tick of a hexblade's {@code .bladeFx} blade: every emitter of fx {@code id} with shape type {@code blade} spawns
     * particles locked to the blade's live frame ({@link BladeFrame}), {@code rate} per tick per block of blade. Inside
     * the edges a particle is never wider than its distance to the nearer edge, so the outline stays straight and the
     * point sharp; outside them (u below 0 or above 1) it is an aura and keeps its preset size.
     */
    public static void bladeTick(ResourceLocation id, long blade, net.minecraft.util.RandomSource rnd, com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.Pair c) {
        var src = FxEffects.DEFS.get(id);
        BladeFrame f = BladeFrame.FRAMES.get(blade);
        var mc = Minecraft.getInstance();
        if (src == null || f == null || mc.level == null || f.total < 0.02) return;
        Def d = def(src);
        for (Em m : d.emitters.values()) {
            if (m.shape != 3 || (m.growing && !f.growing)) continue;
            float want = m.rate * (float) f.total;
            int n = (int) want + (rnd.nextFloat() < want - (int) want ? 1 : 0);
            Part p = m.part;
            for (int i = 0; i < n && FxParticle.LIVE < GLOBAL_CAP; i++) {
                float t = m.bt[0] + (m.bt[1] - m.bt[0]) * rnd.nextFloat();
                if (m.segments) {   // a spine segment's pair, or a station along the leaf past it at the same spacing; skipped when outside t
                    int pairs = f.at.length - 1;   // the last pair is the tip
                    if (pairs < 2) break;
                    double last = f.at[pairs - 1], step = last / (pairs - 1);
                    if (step < 1e-4) break;
                    int k = rnd.nextInt(pairs + (int) ((f.total - last) / step));
                    t = (float) ((k < pairs ? f.at[k] : last + (k - pairs + 1) * step) / f.total);
                    if (t < m.bt[0] || t > m.bt[1]) continue;
                }
                float u = m.edges ? (rnd.nextBoolean() ? m.bu[0] : m.bu[1]) : m.bu[0] + (m.bu[1] - m.bu[0]) * rnd.nextFloat();
                float size = p.size[0] + (p.size[1] - p.size[0]) * rnd.nextFloat();
                float life = p.life[0] + (p.life[1] - p.life[0]) * rnd.nextFloat();
                // the narrowest the blade gets under it while it flows toward the tip
                double w = Math.min(f.width(t), f.width(t + m.flow * life));
                if (u >= 0 && u <= 1) size = (float) Math.min(size, Math.max(0.006, w * Math.max(Math.min(u, 1 - u), 0.12)));
                float spin = p.spin == null ? 0 : p.spin[0] + (p.spin[1] - p.spin[0]) * rnd.nextFloat();
                Vec3 at = f.point(t, u, 0);
                var fp = new FxParticle(mc.level, at.x, at.y, at.z, 0, 0, 0, p, life, size, 1, rnd.nextInt(64), spin, null);
                if (p.tint == 1) fp.setColor(c.coreR(), c.coreG(), c.coreB());
                else if (p.tint == 2) fp.setColor(c.edgeR(), c.edgeG(), c.edgeB());
                else if (p.tint == 3) {   // the edge colour raised to full brightness, same hue: an outline that reads on a deep colour
                    float mx = Math.max(1e-3f, Math.max(c.edgeR(), Math.max(c.edgeG(), c.edgeB())));
                    fp.setColor(c.edgeR() / mx, c.edgeG() / mx, c.edgeB() / mx);
                }
                mc.particleEngine.add(fp.lock(blade, t, u, (rnd.nextFloat() * 2 - 1) * m.depth, m.flow, m.bias, u < 0.5f ? -m.drift : m.drift));
            }
        }
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    private static float[] arr(JsonObject o, String k, float[] def) {
        if (!o.has(k) || !o.get(k).isJsonArray()) return def;
        var a = o.getAsJsonArray(k);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    /** FxSequence reads assets through the client's resource packs while there is a client. */
    public static InputStream openResource(ResourceLocation rl) throws java.io.IOException {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null) return null;
        var r = mc.getResourceManager().getResource(rl);
        return r.isPresent() ? r.get().open() : null;
    }

    /** Every {@code assets/<ns>/<folder>/*.json} in the client's resource packs, parsed (FxBall finds animation files with it). */
    public static List<JsonObject> jsonFiles(String ns, String folder) {
        var mc = Minecraft.getInstance();
        List<JsonObject> out = new ArrayList<>();
        if (mc == null || mc.getResourceManager() == null) return out;
        for (var e : mc.getResourceManager().listResources(folder, rl -> rl.getNamespace().equals(ns) && rl.getPath().endsWith(".json")).entrySet())
            try (var in = new java.io.InputStreamReader(e.getValue().open(), java.nio.charset.StandardCharsets.UTF_8)) {
                out.add(com.google.gson.JsonParser.parseReader(in).getAsJsonObject());
            } catch (Exception ex) {
                EidolonUnchained.LOGGER.warn("fx: cannot read {}: {}", e.getKey(), ex.toString());
            }
        return out;
    }

    /**
     * One additive camera-facing quad of effect {@code fx}'s 2D texture {@code tex} (its textures folder), tinted r g b
     * (premultiplied by the caller), centred on {@code cx cy cz} (camera-relative blocks), {@code half} blocks across.
     * The chant ball and its sign motes draw with it; call {@link #flush} after a batch.
     */
    public static void glow(ResourceLocation fx, String tex, float cx, float cy, float cz, float half, float r, float g, float b,
                            Matrix4f view, Quaternionf facing) {
        var src = FxEffects.DEFS.get(fx);
        if (src == null || half <= 0) return;
        var t = def(src).tex.computeIfAbsent(tex, x -> src.textures == null ? null : new ResourceLocation(src.textures + x + ".png"));
        if (t == null) return;
        VertexConsumer vc = BUFFERS.getBuffer(RenderType.eyes(t));
        for (int k = 0; k < 4; k++) {
            V.set(CORNER[k][0], CORNER[k][1], 0).rotate(facing).mul(half);
            view.transform(P.set(cx + V.x, cy + V.y, cz + V.z, 1));
            vc.vertex(P.x, P.y, P.z, r, g, b, 1, CORNER_UV[k][0], CORNER_UV[k][1], OverlayTexture.NO_OVERLAY, 0xF000F0, 0, 0, 1);
        }
    }

    public static void flush() {
        BUFFERS.endBatch();
    }

    // ---------------------------------------------------------------- instances

    /** A particle to spawn: when (ticks from the start), where and how it leaves (world offsets from the effect's origin, blocks). */
    private record Plan(float born, Part part, float x, float y, float z, float vx, float vy, float vz, float life, float size, int pick,
                        float spin, int k) {
    }

    public static final class Inst {
        final Def d;
        final double x, y, z;
        final float scale;
        final Matrix4f model = new Matrix4f(), turn;
        final List<FxSequence.Layer> layers;
        final FxSequence seq;
        /** Stop on hit: model units along +Z past which bones are hidden (MAX_VALUE = none). */
        final float maxZ;
        /** The length table's per-slot factor on bone scale and animated offset (null = no table, play as baked). */
        final float[] boneScale;
        final Plan[] plans;
        final AABB box;
        final float endTicks;
        int age, next, live;
        boolean visible = true;
        /** A page's copy of which plans the world would spawn (the live cap), worked out once. */
        boolean[] pageKeep;
        float lod = 1;

        Inst(Def d, FxPlayPacket p, long now) {
            this.d = d;
            this.x = p.x();
            this.y = p.y();
            this.z = p.z();
            this.scale = p.scale();
            this.turn = FxEffects.turn(p.yaw(), p.pitch(), p.scale());
            this.model.rotateY((float) Math.toRadians(-p.yaw())).rotateX((float) Math.toRadians(p.pitch())).scale(p.scale());
            var le = d.seq == null || p.length() < 0 ? null : d.seq.lengthEntry(p.length() / p.scale());
            this.boneScale = le == null ? null : le.boneScale();
            this.maxZ = p.length() < 0 || le != null ? Float.MAX_VALUE : FxEffects.clipZ(p.length(), p.scale());
            this.seq = d.seq == null || p.length() < 0 ? d.seq : le != null ? le.seq() : d.seq.clip(maxZ);
            this.layers = seq == null ? List.of() : p.anchors().isEmpty() ? seq.layers : seq.expand(p.anchors());
            this.plans = plan(p.seed());
            float r = d.radius * scale;
            this.box = new AABB(x - r, y - r, z - r, x + r, y + r, z + r);
            float lastFrame = seq == null ? 24 : seq.lastFrame(layers);
            this.endTicks = lastFrame * 20f / d.fps;
            this.age = p.startAge(now);    // waits (nothing drawn, no particles born) until it reaches 0, from the tick the server played it
        }

        /** Every particle of every emitter layer, drawn from the offline compositor's PRNG in its order (cast_frames simulate). */
        private Plan[] plan(int seed) {
            List<Plan> out = new ArrayList<>();
            int idx = 0;
            float tpf = 20f / d.fps;
            for (var l : layers) {
                if (l.type != FxSequence.Type.EMITTER) continue;
                int layerIndex = idx++;
                Em em = d.emitters.get(l.emitter);
                if (em == null) continue;
                var rnd = new FxSequence.Rng(1000 + layerIndex + seed);
                List<Float> born = new ArrayList<>();
                for (int i = 0; i < Math.min(em.burst, em.cap); i++) born.add(l.from);
                if (em.rate > 0) for (float t = 0; t <= (l.to - l.from) * tpf && born.size() < em.cap; t += 1 / em.rate) born.add(l.from + t / tpf);
                List<?> pts = em.shape == 2 && seq.anchors.get(l.source != null ? l.source : em.source) instanceof List<?> row ? row : null;
                if (pts != null && pts.isEmpty()) continue;         // the row was cut away by a hit
                Part pt = em.part;
                int k = 0;
                for (float b : born) {
                    float[] p0, T = l.dir;
                    if (pts != null) {
                        var e = (FxSequence.Entry) pts.get((int) (rnd.next() * pts.size()));
                        p0 = e.p().clone();
                        if (e.dir() != null) T = e.dir();
                    } else {
                        float[] at = l.at == null ? new float[3] : l.at;
                        double rad = em.radius * 16 * Math.sqrt(rnd.next()), ang = rnd.next() * 2 * Math.PI;
                        p0 = new float[]{(float) (at[0] + Math.cos(ang) * rad), (float) (at[1] + (em.shape == 0 ? (rnd.next() - 0.5) * rad : 0)), (float) (at[2] + Math.sin(ang) * rad)};
                    }
                    float life = lerp(pt.life, rnd.next()), size = lerp(pt.size, rnd.next());
                    double[] dir = norm(rnd.next() - 0.5, rnd.next() - 0.3, rnd.next() - 0.5);
                    double[] axis = null;
                    if ("tangent".equals(em.direction) && T != null) axis = norm(T[0], T[1], T[2]);
                    else if ("outward".equals(em.direction) && l.at != null) axis = norm(p0[0] - l.at[0], Math.abs(p0[1] - l.at[1]) + 4, p0[2] - l.at[2]);
                    else if ("up".equals(em.direction)) axis = new double[]{0, 1, 0};
                    if (axis != null) {
                        double[] bAx = axis;
                        if (em.up != null) {
                            double[] fl = norm(axis[0], 0, axis[2]);
                            double el = (em.up[0] + (em.up[1] - em.up[0]) * rnd.next()) * Math.PI / 180;
                            bAx = new double[]{fl[0] * Math.cos(el), Math.sin(el), fl[2] * Math.cos(el)};
                        }
                        double half = em.cone / 2 * Math.PI / 180;
                        double ax = rnd.next() - 0.5, ay = rnd.next() - 0.5, az = rnd.next() - 0.5;
                        double bx = rnd.next() - 0.5, by = rnd.next() - 0.5, bz = rnd.next() - 0.5;
                        double dot = bx * bAx[0] + by * bAx[1] + bz * bAx[2];
                        double[] side = norm(ax - bAx[0] * dot, ay - bAx[1] * dot, az - bAx[2] * dot);
                        double tn = Math.tan(half * Math.sqrt(rnd.next()));
                        dir = norm(bAx[0] + side[0] * tn, bAx[1] + side[1] * tn, bAx[2] + side[2] * tn);
                    }
                    float speed = lerp(pt.speed, rnd.next());
                    int pick = (int) (rnd.next() * 64);
                    float spin = pt.spin == null ? 0 : (float) Math.toRadians(pt.spin[0] + (pt.spin[1] - pt.spin[0]) * ((pick * 37 % 64) / 63f));
                    Vector3f w = turn.transformPosition(new Vector3f(p0[0], p0[1], p0[2]));
                    Vector3f v = turn.transformDirection(new Vector3f((float) dir[0], (float) dir[1], (float) dir[2])).mul(16 * speed);
                    out.add(new Plan(b * tpf, pt, w.x, w.y, w.z, v.x, v.y, v.z, life, size, pick, spin, k++));
                }
            }
            out.sort(Comparator.comparingDouble(Plan::born));
            return out.toArray(new Plan[0]);
        }
    }

    private static float lerp(float[] r, double t) {
        return (float) (r[0] + (r[1] - r[0]) * t);
    }

    private static double[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return l < 1e-9 ? new double[]{0, 1, 0} : new double[]{x / l, y / l, z / l};
    }

    private static boolean preloadDue;

    /**
     * Parse every declared effect and load its textures now (world join, after a resource reload), so the first cast does
     * not build the model, read the JSON and upload textures on the render thread mid-game.
     */
    private static void preload() {
        // the chant's client classes, loaded now rather than by the first sign's render (a class load there is a long frame)
        for (String c : List.of("fx.ChantTimeline", "fx.ChantTimeline$Sync", "client.ChantClient$Rings", "client.ChantClient$Ball",
                "client.ChantClient$Ending", "client.ChantRingRenderer", "client.ChantRingRenderer$View", "client.ChantRingRenderer$Caster",
                ChantClient.PLAYER_ANIMATOR ? "client.ChantPlayerAnimations" : "fx.FxBall")) {
            try {
                Class.forName("com.bluelotuscoding.eidolonunchained." + c, true, FxClient.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                EidolonUnchained.LOGGER.warn("fx: preload of {} failed: {}", c, e.toString());
            }
        }
        if (ChantClient.PLAYER_ANIMATOR) ChantPlayerAnimations.warm();
        var tm = Minecraft.getInstance().getTextureManager();
        for (var src : FxEffects.DEFS.values()) {
            try {
                Def d = def(src);
                if (src.texture != null) tm.getTexture(src.texture);
                for (var t : d.tex.values()) tm.getTexture(t);
                for (var m : d.emitters.values()) m.part.sprites();
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.warn("fx {}: preload failed: {}", src.id, e.toString());
            }
        }
        warmDue = true;
    }

    private static boolean warmDue;
    private static com.mojang.blaze3d.pipeline.TextureTarget warmTarget;

    /**
     * The first world frame after {@link #preload}: every effect drawn once through the world's own paths (decals, model,
     * billboards at each frame, one particle of each preset, the coloured light) into a 16 px target nobody sees, so the
     * driver builds every texture, shader and blend state now and the first real cast pays nothing for them.
     */
    private static void warm(RenderLevelStageEvent event) {
        warmDue = false;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long t0 = System.nanoTime();
        if (warmTarget == null) warmTarget = new com.mojang.blaze3d.pipeline.TextureTarget(16, 16, true, Minecraft.ON_OSX);
        warmTarget.bindWrite(true);
        Camera camera = event.getCamera();
        var cam = camera.getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        VIEW_N.set(event.getPoseStack().last().normal());
        var look = camera.getLookVector();
        float ox = look.x() * 3, oy = look.y() * 3, oz = look.z() * 3;     // 3 blocks ahead
        List<double[]> pools = new ArrayList<>();
        List<FxParticle> parts = new ArrayList<>();
        for (var src : FxEffects.DEFS.values()) {
            try {
                Inst in = preview(src.id, -1);
                for (float f = 0, end = frames(in); f <= end; f += 2) {
                    decals(in, f, view, ox, oy, oz, null);
                    if (in.d.bones > 0) model(in, f, view, ox, oy, oz, null);
                    billboards(in, f, view, camera.rotation(), look, ox, oy, oz);
                    BUFFERS.endBatch();
                    lightPools(in, f, cam.x + ox, cam.y + oy, cam.z + oz, pools);
                }
                for (var em : in.d.emitters.values())
                    parts.add(new FxParticle(mc.level, cam.x + ox, cam.y + oy, cam.z + oz, 0, 0, 0, em.part, 20, 0.2f, 1, 0, 0, in));
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.warn("fx {}: warm-up draw failed: {}", src.id, e.toString());
            }
        }
        // the particle engine's own path: its shader and each sheet's begin and end
        var mv = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        mv.pushPose();
        mv.mulPoseMatrix(view);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        var tess = com.mojang.blaze3d.vertex.Tesselator.getInstance();
        for (var p : parts) {
            com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getParticleShader);
            var type = p.getRenderType();
            type.begin(tess.getBuilder(), mc.getTextureManager());
            p.render(tess.getBuilder(), camera, 0);
            type.end(tess);
            p.remove();
        }
        mc.gameRenderer.lightTexture().turnOffLightLayer();
        com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        mv.popPose();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        if (pools.size() > 16) pools.subList(16, pools.size()).clear();       // the states, not the sum
        tint(pools, view, cam.x, cam.y, cam.z, mc.level, 0);
        mc.getMainRenderTarget().bindWrite(true);
        EidolonUnchained.LOGGER.info("fx: warmed {} effects ({} particle sheets) in {} ms", FxEffects.DEFS.size(), parts.size(),
                (System.nanoTime() - t0) / 1_000_000);
    }

    public static void play(FxPlayPacket p) {
        var src = FxEffects.DEFS.get(p.id());
        if (src == null || Minecraft.getInstance().level == null) {
            EidolonUnchained.LOGGER.warn("fx: unknown effect {} on this client", p.id());
            return;
        }
        INSTANCES.add(new Inst(def(src), p, Minecraft.getInstance().level.getGameTime()));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level != lastLevel) {      // the particle engine dropped its particles with the old level
            lastLevel = mc.level;
            INSTANCES.clear();
            FxParticle.LIVE = 0;
            preloadDue = true;
        }
        if (preloadDue && mc.level != null) {
            preloadDue = false;
            preload();
        }
        if (mc.level == null || mc.isPaused() || INSTANCES.isEmpty()) return;
        var cam = mc.gameRenderer.getMainCamera().getPosition();
        for (int i = INSTANCES.size() - 1; i >= 0; i--) {
            Inst in = INSTANCES.get(i);
            // distance LOD from the preset budget: particle share by distance, none past the last step
            double dist = Math.sqrt(cam.distanceToSqr(in.x, in.y, in.z));
            in.lod = 0;
            for (int k = 0; k < in.d.lodDist.length; k++) if (dist <= in.d.lodDist[k]) { in.lod = in.d.lodScale[k]; break; }
            // the particles born during this tick
            while (in.next < in.plans.length && in.plans[in.next].born() < in.age + 1) {
                Plan p = in.plans[in.next++];
                float s = in.lod;
                boolean keep = s >= 1 || (int) Math.floor((p.k() + 1) * s) > (int) Math.floor(p.k() * s);
                if (!keep || !in.visible || in.live >= in.d.perEffectCap || FxParticle.LIVE >= GLOBAL_CAP) continue;
                mc.particleEngine.add(new FxParticle(mc.level, in.x + p.x(), in.y + p.y(), in.z + p.z(), p.vx(), p.vy(), p.vz(), p.part(),
                        p.life(), p.size(), in.scale, p.pick(), p.spin(), in));
            }
            if (++in.age > in.endTicks + 1 && in.next >= in.plans.length) INSTANCES.remove(i);
        }
    }

    private static float frame(Inst in, float pt) {
        return debugFrame >= 0 ? debugFrame : (in.age + pt) * in.d.fps / 20f;
    }

    // ---------------------------------------------------------------- drawing

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (warmDue && stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) warm(event);
        if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // the coloured light, after the entities and balls are drawn (their pools recorded) and before translucent blocks
            if (INSTANCES.isEmpty() && POOLS.isEmpty()) return;
            var cam = event.getCamera().getPosition();
            List<double[]> pools = new ArrayList<>(POOLS);
            POOLS.clear();
            for (Inst in : INSTANCES) {
                float f = frame(in, event.getPartialTick());
                if (in.visible && f >= 0) lightPools(in, f, in.x, in.y, in.z, pools);
            }
            tint(pools, event.getPoseStack().last().pose(), cam.x, cam.y, cam.z, Minecraft.getInstance().level, 0);
            return;
        }
        boolean early = stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (INSTANCES.isEmpty() || !early && stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        Camera camera = event.getCamera();
        var cam = camera.getPosition();
        float pt = event.getPartialTick();
        Matrix4f view = event.getPoseStack().last().pose();
        VIEW_N.set(event.getPoseStack().last().normal());
        for (int i = 0; i < INSTANCES.size(); i++) {
            Inst in = INSTANCES.get(i);
            if (early) in.visible = event.getFrustum() == null || event.getFrustum().isVisible(in.box);
            float f = frame(in, pt);
            if (!in.visible || f < 0) continue;
            float ox = (float) (in.x - cam.x), oy = (float) (in.y - cam.y), oz = (float) (in.z - cam.z);
            if (early) {
                drewBones = drewDecals = drewBoards = 0;
                if (in.lod > 0) decals(in, f, view, ox, oy, oz, mc.level);
                if (in.d.bones > 0) model(in, f, view, ox, oy, oz, mc.level);
            } else {
                if (in.lod > 0) billboards(in, f, view, camera.rotation(), camera.getLookVector(), ox, oy, oz);
                if (debugLog && i == 0 && in.age != loggedAge) {
                    loggedAge = in.age;
                    EidolonUnchained.LOGGER.info("[fx] {} age {} frame {}: bones {}/{}, decals {}, billboards {}, particles {} (this effect {}), lod {}",
                            in.d.src.id, in.age, String.format("%.1f", f), drewBones, in.d.bones, drewDecals, drewBoards, FxParticle.LIVE, in.live, in.lod);
                }
            }
        }
        BUFFERS.endBatch();
    }

    private static float fade(FxSequence.Layer l, float f) {
        return l.fade == null ? 1 : l.fade.at(f);
    }

    private static void decals(Inst in, float f, Matrix4f view, float ox, float oy, float oz, ClientLevel level) {
        int n = 0;
        for (int i = 0; i < in.layers.size(); i++) {
            var l = in.layers.get(i);
            if (l.type != FxSequence.Type.DECAL || l.at == null || l.alpha == null) continue;
            float a = l.alpha.at(f) * fade(l, f);
            if (a <= 0.003f) continue;
            var tex = in.d.tex.get(l.tex);
            if (tex == null) continue;
            float sz = (l.grow == null ? 1 : l.grow.at(f)) * (l.size == null ? 16 : l.size.at(f)), h = sz / 2;
            in.turn.transformPosition(l.at[0], l.at[1], l.at[2], V);
            MPOS.set(in.x + V.x, in.y + V.y + 0.5, in.z + V.z);
            int light = level == null ? 0xF000F0 : LevelRenderer.getLightColor(level, MPOS);
            float lift = 0.02f + 0.002f * (n++ % 8);
            drewDecals++;
            // "blend": "add" glows (cracks of light on the ground, never a dark disc at night); else lit translucent
            VertexConsumer b = BUFFERS.getBuffer(l.add ? RenderType.eyes(tex) : RenderType.entityTranslucent(tex));
            float c = l.add ? a : 1, al = l.add ? 1 : a;
            VIEW_N.transform(0, 1, 0, N);
            // corners in model space on the anchor's height, u along model x, v along model z (cast_frames ground decal)
            decalVertex(b, in, view, l.at[0] - h, l.at[1], l.at[2] - h, 0, 0, c, al, light, ox, oy + lift, oz);
            decalVertex(b, in, view, l.at[0] - h, l.at[1], l.at[2] + h, 0, 1, c, al, light, ox, oy + lift, oz);
            decalVertex(b, in, view, l.at[0] + h, l.at[1], l.at[2] + h, 1, 1, c, al, light, ox, oy + lift, oz);
            decalVertex(b, in, view, l.at[0] + h, l.at[1], l.at[2] - h, 1, 0, c, al, light, ox, oy + lift, oz);
        }
    }

    private static void decalVertex(VertexConsumer b, Inst in, Matrix4f view, float mx, float my, float mz, float u, float v, float c, float a, int light,
                                    float ox, float oy, float oz) {
        in.turn.transformPosition(mx, my, mz, V);
        view.transform(P.set(ox + V.x, oy + V.y, oz + V.z, 1));
        b.vertex(P.x, P.y, P.z, c, c, c, a, u, v, OverlayTexture.NO_OVERLAY, light, N.x, N.y, N.z);
    }

    private static final Quaternionf Q = new Quaternionf();
    private static final float[][] CORNER = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
    private static final float[][] CORNER_UV = {{1, 1}, {1, 0}, {0, 0}, {0, 1}};

    private static void billboards(Inst in, float f, Matrix4f view, Quaternionf facing, Vector3f look, float ox, float oy, float oz) {
        Q.set(facing);
        for (int i = 0; i < in.layers.size(); i++) {
            var l = in.layers.get(i);
            if (l.type != FxSequence.Type.BILLBOARD || l.at == null || l.alpha == null) continue;
            float a = l.alpha.at(f) * fade(l, f);
            if (a <= 0.01f) continue;
            var tex = in.d.tex.get(l.tex);
            if (tex == null || l.size == null) continue;
            float half = l.size.at(f) * in.scale / 32f;
            in.turn.transformPosition(l.at[0], l.at[1], l.at[2], V);
            float push = -l.zBias * in.scale / 16f;      // zBias < 0 sits behind the models, as the compositor's depth bias
            // a big bias (a sign that must clear the holder's body when seen from behind) stops a block short of the
            // camera: in first person the sign stays where it is instead of filling the screen
            float dist = (float) Math.sqrt((ox + V.x) * (ox + V.x) + (oy + V.y) * (oy + V.y) + (oz + V.z) * (oz + V.z));
            push = Math.max(push, -Math.max(0f, dist - 1f));
            // along the ray to the camera, not the view axis: the sign keeps its spot on screen (off-centre in first person too)
            float toCam = dist > 1e-3f ? 1f + push / dist : 1f;
            float cx = (ox + V.x) * toCam, cy = (oy + V.y) * toCam, cz = (oz + V.z) * toCam;
            drewBoards++;
            VertexConsumer b = BUFFERS.getBuffer(l.add ? RenderType.eyes(tex) : RenderType.entityTranslucentEmissive(tex));
            float r = l.add ? a : 1, al = l.add ? 1 : a;
            float tr = l.tint == null ? r : r * l.tint[0], tg = l.tint == null ? r : r * l.tint[1], tb = l.tint == null ? r : r * l.tint[2];
            float open = l.open == null ? 1 : Math.max(0, l.open.at(f));
            VIEW_N.transform(0, 0, 1, N);
            for (int k = 0; k < 4; k++) {
                V.set(CORNER[k][0], CORNER[k][1] * open, 0).rotate(Q).mul(half);
                view.transform(P.set(cx + V.x, cy + V.y, cz + V.z, 1));
                b.vertex(P.x, P.y, P.z, tr, tg, tb, al, CORNER_UV[k][0], CORNER_UV[k][1], OverlayTexture.NO_OVERLAY, 0xF000F0, N.x, N.y, N.z);
            }
        }
    }

    private static void model(Inst in, float f, Matrix4f view, float ox, float oy, float oz, ClientLevel level) {
        Def d = in.d;
        for (int k = 0; k < d.alpha.length; k++) d.alphaNow[k] = d.alpha[k].at(f);
        ROOT.set(view).translate(ox, oy, oz).mul(in.model);
        for (int i = 0; i < d.bones; i++) {
            int p = d.parent[i];
            float a = 1;
            for (int k : d.alphaOf[i]) a *= d.alphaNow[k];
            d.boneAlpha[i] = a;
            float px = d.pivot[i * 3], py = d.pivot[i * 3 + 1], pz = d.pivot[i * 3 + 2];
            CH[0] = CH[1] = CH[2] = 0; CH[3] = CH[4] = CH[5] = 0; CH[6] = CH[7] = CH[8] = 1;
            if (d.rot[i] != null) d.rot[i].at(f, CH, 0);
            if (d.pos[i] != null) d.pos[i].at(f, CH, 3);
            if (d.scl[i] != null) d.scl[i].at(f, CH, 6);
            int s = d.slot[i];
            if (in.boneScale != null && s >= 0) {
                float k = s < in.boneScale.length ? in.boneScale[s] : 0;
                if (!d.tip[i]) for (int c = 3; c < 9; c++) CH[c] *= k;      // a hidden slot (k 0) scales to nothing
            }
            boolean on = (p < 0 || d.boneOn[p]) && a > 0.004f && pz * 16 <= in.maxZ && Math.abs(CH[6]) > 0.002f && Math.abs(CH[7]) > 0.002f && Math.abs(CH[8]) > 0.002f;
            d.boneOn[i] = on;
            if (!on) continue;
            drewBones++;
            // the body takes the world's light where the bone stands (the glowmask pass alone is full-bright)
            if (level == null || d.boneAdd[i]) d.boneLight[i] = 0xF000F0;
            else {
                in.model.transformPosition(px, py, pz, V);
                MPOS.set(in.x + V.x, in.y + V.y + 0.3, in.z + V.z);
                d.boneLight[i] = LevelRenderer.getLightColor(level, MPOS);
            }
            // GeckoLib: bedrock rotation keys add to the bind pose as (-x, -y, z) degrees; positions move by (-x, y, z) / 16
            float rx = d.rot0[i * 3] - (float) Math.toRadians(CH[0]), ry = d.rot0[i * 3 + 1] - (float) Math.toRadians(CH[1]), rz = d.rot0[i * 3 + 2] + (float) Math.toRadians(CH[2]);
            d.mats[i].set(p < 0 ? ROOT : d.mats[p]).translate(-CH[3] / 16f, CH[4] / 16f, CH[5] / 16f).translate(px, py, pz)
                    .rotateZYX(rz, ry, rx).scale(CH[6], CH[7], CH[8]).translate(-px, -py, -pz);
        }
        for (int t = 0; t < d.types.size(); t++) {
            RenderType type = d.types.get(t);
            VertexConsumer b = BUFFERS.getBuffer(type);
            for (int i = 0; i < d.bones; i++) if (d.boneOn[i] && d.boneType[i] == type) cubes(b, d, i, d.boneAdd[i], d.boneAlpha[i], d.boneLight[i]);
        }
        if (d.glow != null) {
            VertexConsumer b = BUFFERS.getBuffer(d.glow);
            for (int i = 0; i < d.bones; i++) if (d.boneOn[i]) cubes(b, d, i, true, d.boneAlpha[i], 0xF000F0);
        }
    }

    /**
     * A hexblade's fx blade body ({@code .bladeFx}): effect {@code id}'s model drawn at {@code pose} (the item's
     * {@code energy} bone, so it grows and moves with the clip, first person too), full-bright, its texture's v moved by
     * {@code scroll} (a vertically tileable texture flows toward the tip), then its glowmask added on top. Drawn as one
     * closed solid ({@link #solid}), never as the model's cubes: cubes meet in seams that show as lines across the blade.
     */
    public static void bladeBody(ResourceLocation id, Matrix4f pose, MultiBufferSource buf, float scroll) {
        var src = FxEffects.DEFS.get(id);
        if (src == null || src.texture == null) return;
        Def d = def(src);
        if (d.bones == 0) return;
        float[] s = solid(d);
        body(buf.getBuffer(RenderType.entityCutoutNoCull(src.texture)), s, pose, scroll);
        if (d.glow != null) body(buf.getBuffer(d.glow), s, pose, scroll);
    }

    private static void body(VertexConsumer b, float[] s, Matrix4f pose, float scroll) {
        pose.normal(NM);
        for (int o = 0; o < s.length; o += 23) {
            NM.transform(s[o + 20], s[o + 21], s[o + 22], N).normalize();
            for (int k = 0; k < 4; k++) {
                int p = o + k * 5;
                pose.transform(P.set(s[p], s[p + 1], s[p + 2], 1));
                b.vertex(P.x, P.y, P.z, 1, 1, 1, 1, s[p + 3], s[p + 4] + scroll, OverlayTexture.NO_OVERLAY, 0xF000F0, N.x, N.y, N.z);
            }
        }
    }

    /**
     * The blade body as one closed solid measured from the model's (unturned) cubes: an eight-sided section (the
     * front and back flats, the bevels, the thin edge faces) along the blade's straight part, then every side running
     * to one tip, and a cap at the base. Neighbouring faces share their corners exactly, so no seam or step can open.
     * The texture keeps the cubes' mapping: u and v are fitted to x and y from the front faces' own UVs.
     * ponytail: a straight blade with one point; a curved or forked body needs its own profile.
     */
    private static float[] solid(Def d) {
        if (d.solid != null) return d.solid;
        float hw = 0, th = 0, y0 = Float.MAX_VALUE, tip = -Float.MAX_VALUE;
        java.util.List<float[]> flat = new ArrayList<>(), front = new ArrayList<>();   // unturned vertices; front-face ones
        for (int i = 0; i < d.bones; i++)
            for (Cube c : d.cubes[i]) {
                float[] v = c.v(), n = c.n();
                for (int q = 0; q < n.length / 3; q++)
                    for (int k = 0; k < 4; k++) {
                        int o = q * 20 + k * 5;
                        P.set(v[o], v[o + 1], v[o + 2], 1);
                        if (c.local() != null) c.local().transform(P);
                        y0 = Math.min(y0, P.y);
                        tip = Math.max(tip, P.y);
                        if (c.local() != null) continue;
                        float[] x = {P.x, P.y, P.z, v[o + 3], v[o + 4]};
                        flat.add(x);
                        if (Math.abs(n[q * 3 + 2]) > 0.9f) front.add(x);
                        hw = Math.max(hw, Math.abs(P.x));
                        th = Math.max(th, Math.abs(P.z));
                    }
            }
        float et = 0, fw = 0, ys = y0, e = 1e-4f;
        for (float[] x : flat) {
            if (Math.abs(x[0]) >= hw - e) { et = Math.max(et, Math.abs(x[2])); ys = Math.max(ys, x[1]); }
            if (Math.abs(x[2]) >= th - e) fw = Math.max(fw, Math.abs(x[0]));
        }
        // the texture's map: u = u0 + ux * x, v = v0 + vy * y, from the front faces' extreme vertices
        float[] lx = front.get(0), hx = lx, ly = lx, hy = lx;
        for (float[] x : front) { if (x[0] < lx[0]) lx = x; if (x[0] > hx[0]) hx = x; if (x[1] < ly[1]) ly = x; if (x[1] > hy[1]) hy = x; }
        float ux = (hx[3] - lx[3]) / (hx[0] - lx[0]), u0 = lx[3] - ux * lx[0];
        float vy = (hy[4] - ly[4]) / (hy[1] - ly[1]), v0 = ly[4] - vy * ly[1];
        // the profile: (y, half-width) stations. Straight: the full width from y0 to ys. Tapered (a bone named "taper"):
        // one station at the bottom of every cube row (its widest cube) and one at the top row's top, joined by straight
        // sides, so the body narrows smoothly with no step; the point runs from the last station to the tip.
        java.util.TreeMap<Float, Float> st = new java.util.TreeMap<>();
        if (d.taper) {
            float top = y0, topW = hw;
            for (int i = 0; i < d.bones; i++)
                for (Cube c : d.cubes[i]) {
                    if (c.local() != null) continue;
                    float[] v = c.v();
                    float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE, w = 0;
                    for (int p = 0; p < v.length; p += 5) { lo = Math.min(lo, v[p + 1]); hi = Math.max(hi, v[p + 1]); w = Math.max(w, Math.abs(v[p])); }
                    st.merge(lo, w, Math::max);
                    if (hi > top || (hi == top && w > topW)) { top = hi; topW = w; }
                }
            st.put(top, topW);
            ys = top;
        } else {
            st.put(y0, hw);
            st.put(ys, hw);
        }
        float bev = hw - fw;
        List<float[][]> quads = new ArrayList<>();
        List<Float> wOf = new ArrayList<>();   // each quad corner's station half-width, for u (the rim stays on the edge)
        var ys_ = new ArrayList<>(st.keySet());
        for (int s = 0; s + 1 < ys_.size(); s++) {
            float ya = ys_.get(s), yb = ys_.get(s + 1), wa = st.get(ya), wb = st.get(yb);
            for (int k = 0; k < 8; k++) {
                float[] a = ringAt(k, wa, bev, et, th), b = ringAt((k + 1) % 8, wa, bev, et, th);
                float[] c = ringAt((k + 1) % 8, wb, bev, et, th), e2 = ringAt(k, wb, bev, et, th);
                quads.add(new float[][]{{a[0], ya, a[1]}, {b[0], ya, b[1]}, {c[0], yb, c[1]}, {e2[0], yb, e2[1]}});   // the body
                wOf.add(wa); wOf.add(wa); wOf.add(wb); wOf.add(wb);
            }
        }
        float wTop = st.get(ys), wBase = st.firstEntry().getValue();
        for (int k = 0; k < 8; k++) {
            float[] a = ringAt(k, wTop, bev, et, th), b = ringAt((k + 1) % 8, wTop, bev, et, th);
            quads.add(new float[][]{{a[0], ys, a[1]}, {b[0], ys, b[1]}, {0, tip, 0}, {0, tip, 0}});           // the point
            wOf.add(wTop); wOf.add(wTop); wOf.add(wTop); wOf.add(wTop);
            a = ringAt(k, wBase, bev, et, th); b = ringAt((k + 1) % 8, wBase, bev, et, th);
            quads.add(new float[][]{{0, y0, 0}, {b[0], y0, b[1]}, {a[0], y0, a[1]}, {a[0], y0, a[1]}});       // the base cap
            wOf.add(wBase); wOf.add(wBase); wOf.add(wBase); wOf.add(wBase);
        }
        float[] out = new float[quads.size() * 23];
        int o = 0, qi = 0;
        for (float[][] q : quads) {
            float cy = 0;
            for (int k = 0; k < 4; k++) {
                out[o + k * 5] = q[k][0]; out[o + k * 5 + 1] = q[k][1]; out[o + k * 5 + 2] = q[k][2];
                out[o + k * 5 + 3] = u0 + ux * hw * q[k][0] / wOf.get(qi * 4 + k);   // across the local width: edges keep the rim
                out[o + k * 5 + 4] = v0 + vy * q[k][1];
                cy += q[k][1] / 4;
            }
            // outward normal: the first triangle's, turned away from the blade's axis (the base cap's points down)
            var a = new org.joml.Vector3f(q[0][0], q[0][1], q[0][2]);
            var n = new org.joml.Vector3f(q[1][0], q[1][1], q[1][2]).sub(a).cross(new org.joml.Vector3f(q[2][0], q[2][1], q[2][2]).sub(a)).normalize();
            var mid = new org.joml.Vector3f((q[0][0] + q[1][0] + q[2][0]) / 3, (q[0][1] + q[1][1] + q[2][1]) / 3 - cy, (q[0][2] + q[1][2] + q[2][2]) / 3);
            if (q[0][1] == y0 && q[1][1] == y0 && q[2][1] == y0) mid.set(0, -1, 0);
            if (n.dot(mid) < 0) n.negate();
            out[o + 20] = n.x; out[o + 21] = n.y; out[o + 22] = n.z;
            o += 23;
            qi++;
        }
        return d.solid = out;
    }

    /** Corner {@code k} of the eight-sided section at half-width {@code w}: edge faces {@code et} thick, flats {@code th}, bevels {@code bev} wide. */
    private static float[] ringAt(int k, float w, float bev, float et, float th) {
        float f = Math.max(0, w - bev);
        return switch (k) {
            case 0 -> new float[]{w, et};
            case 1 -> new float[]{f, th};
            case 2 -> new float[]{-f, th};
            case 3 -> new float[]{-w, et};
            case 4 -> new float[]{-w, -et};
            case 5 -> new float[]{-f, -th};
            case 6 -> new float[]{f, -th};
            default -> new float[]{w, -et};
        };
    }

    private static void cubes(VertexConsumer b, Def d, int bone, boolean additive, float a, int light) {
        float c = additive ? a : 1, al = additive ? 1 : a;
        for (Cube cube : d.cubes[bone]) {
            Matrix4f m = cube.local() == null ? d.mats[bone] : TMP.set(d.mats[bone]).mul(cube.local());
            m.normal(NM);
            float[] v = cube.v(), n = cube.n();
            for (int q = 0; q < n.length / 3; q++) {
                NM.transform(n[q * 3], n[q * 3 + 1], n[q * 3 + 2], N).normalize();
                for (int k = 0; k < 4; k++) {
                    int o = q * 20 + k * 5;
                    m.transform(P.set(v[o], v[o + 1], v[o + 2], 1));
                    b.vertex(P.x, P.y, P.z, c, c, c, al, v[o + 3], v[o + 4], OverlayTexture.NO_OVERLAY, light, N.x, N.y, N.z);
                }
            }
        }
    }

    // ---------------------------------------------------------------- coloured light

    /**
     * Light pools of this frame besides the effects' own light layers (the chant balls, which move and place no LIGHT
     * block): {x, y, z, level, r, g, b, lit}. The next {@link #tint} pass draws and clears them.
     */
    public static final List<double[]> POOLS = new ArrayList<>();
    private static final float[] WHITE = {1, 1, 1};

    /** A chant ball's light at x y z (world, or a page's blocks), level 0..15, in effect {@code fx}'s light colour. */
    public static void ballLight(@org.jetbrains.annotations.Nullable ResourceLocation fx, double x, double y, double z, float level) {
        var src = fx == null ? null : FxEffects.DEFS.get(fx);
        float[] c = src == null ? WHITE : def(src).light;
        POOLS.add(new double[]{x, y, z, level, c[0], c[1], c[2], 0});
    }

    /**
     * An instance's light layers at frame {@code f} as pools around its origin {@code ox oy oz}: the pools the server
     * lights with LIGHT blocks (FxLights, same layers, same curves), so lit = 1.
     */
    public static void lightPools(Inst in, float f, double ox, double oy, double oz, List<double[]> out) {
        float[] c = in.d.light;
        for (var l : in.layers) {
            if (l.type != FxSequence.Type.LIGHT || l.at == null || l.level == null) continue;
            float lv = Math.min(15, l.level.at(f) * fade(l, f));
            if (lv <= 0.05f) continue;
            in.turn.transformPosition(l.at[0], l.at[1], l.at[2], V);
            out.add(new double[]{ox + V.x, oy + V.y, oz + V.z, lv, c[0], c[1], c[2], 1});
        }
    }

    /** Blocks a pool of this level tints. */
    public static float reach(double level) {
        return 1 + (float) level * 0.4f;
    }

    /**
     * The pools' colour on the real faces under them: for each column in reach, the top face of the first solid block at
     * or below the pool (a page: its ground at {@code groundY}), filtered toward the light's colour (multiplied, so the
     * LIGHT blocks' warm white turns the effect's colour) and lifted by it (added), each corner by its distance to every
     * pool. Positions are world (or page) blocks; {@code cx cy cz} is the view's origin, {@code level} null on a page.
     */
    public static void tint(List<double[]> pools, Matrix4f view, double cx, double cy, double cz, @org.jetbrains.annotations.Nullable ClientLevel level, int groundY) {
        if (pools.isEmpty()) return;
        Map<Long, Integer> faces = new java.util.LinkedHashMap<>();
        for (double[] p : pools) {
            float r = reach(p[3]);
            int x0 = (int) Math.floor(p[0] - r), x1 = (int) Math.floor(p[0] + r), z0 = (int) Math.floor(p[2] - r), z1 = (int) Math.floor(p[2] + r);
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    long key = (long) x << 32 | (z & 0xFFFFFFFFL);
                    if (faces.containsKey(key)) continue;
                    int top = level == null ? groundY : surface(level, x, (int) Math.floor(p[1]) + 1, z);
                    if (top != Integer.MIN_VALUE) faces.put(key, top);
                }
        }
        float[][] col = new float[4][4];
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer b = BUFFERS.getBuffer(pass == 0 ? Tint.MUL : Tint.ADD);
            for (var e : faces.entrySet()) {
                int x = (int) (e.getKey() >> 32), z = (int) (long) e.getKey(), y = e.getValue();
                float most = 0;
                for (int k = 0; k < 4; k++) {
                    double vx = x + (k == 2 || k == 3 ? 1 : 0), vz = z + (k == 1 || k == 2 ? 1 : 0);
                    float w = 0, r = 0, g = 0, bl = 0;
                    for (double[] p : pools) {
                        double d = Math.sqrt((vx - p[0]) * (vx - p[0]) + (y - p[1]) * (y - p[1]) + (vz - p[2]) * (vz - p[2]));
                        float reach = reach(p[3]);
                        if (d >= reach) continue;
                        float u = 1 - (float) d / reach, s = (float) p[3] / 15f * u * u;
                        w += s; r += s * (float) p[4]; g += s * (float) p[5]; bl += s * (float) p[6];
                    }
                    float m = Math.max(1e-4f, Math.max(r, Math.max(g, bl)));
                    col[k][0] = r / m; col[k][1] = g / m; col[k][2] = bl / m; col[k][3] = w;
                    most = Math.max(most, w);
                }
                if (most < 0.004f) continue;
                for (int k = 0; k < 4; k++) {
                    double vx = x + (k == 2 || k == 3 ? 1 : 0), vz = z + (k == 1 || k == 2 ? 1 : 0);
                    float w = col[k][3], cr, cg, cb, ca;
                    if (pass == 0) {               // filter: 1 at no light, toward the colour as the light rises
                        float s = Math.min(0.8f, w * 1.6f);
                        cr = 1 - s * (1 - col[k][0]); cg = 1 - s * (1 - col[k][1]); cb = 1 - s * (1 - col[k][2]); ca = 1;
                    } else {
                        cr = col[k][0]; cg = col[k][1]; cb = col[k][2]; ca = Math.min(0.55f, w * 0.7f);
                    }
                    view.transform(P.set((float) (vx - cx), (float) (y + 0.004 - cy), (float) (vz - cz), 1));
                    b.vertex(P.x, P.y, P.z).color(cr, cg, cb, ca).endVertex();
                }
            }
        }
        BUFFERS.endBatch();
    }

    /** The y of the top face of the first solid block at or below {@code y} in a column (5 blocks down at most), else MIN_VALUE. */
    private static int surface(ClientLevel level, int x, int y, int z) {
        for (int k = 0; k <= 5; k++) {
            MPOS.set(x, y - k, z);
            var s = level.getBlockState(MPOS);
            if (!s.isAir() && s.isFaceSturdy(level, MPOS, net.minecraft.core.Direction.UP)) return y - k + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** The glowmask's average colour (by brightness), its brightest channel 1; white without one. */
    private static float[] glowAverage(@org.jetbrains.annotations.Nullable ResourceLocation rl) {
        if (rl == null) return WHITE;
        try (InputStream in = openResource(rl); var img = in == null ? null : com.mojang.blaze3d.platform.NativeImage.read(in)) {
            if (img == null) return WHITE;
            double r = 0, g = 0, b = 0;
            for (int y = 0; y < img.getHeight(); y++)
                for (int x = 0; x < img.getWidth(); x++) {
                    int c = img.getPixelRGBA(x, y);                    // ABGR
                    int cr = c & 255, cg = c >> 8 & 255, cb = c >> 16 & 255, a = c >>> 24;
                    double w = (cr + cg + cb) / 765.0 * a / 255.0;
                    r += cr * w; g += cg * w; b += cb * w;
                }
            double m = Math.max(r, Math.max(g, b));
            return m <= 0 ? WHITE : new float[]{(float) (r / m), (float) (g / m), (float) (b / m)};
        } catch (Exception e) {
            EidolonUnchained.LOGGER.warn("fx: no light colour from {}: {}", rl, e.toString());
            return WHITE;
        }
    }

    /** Checks: an effect's light colour (0..1). */
    public static float[] lightColor(ResourceLocation id) {
        var src = FxEffects.DEFS.get(id);
        return src == null ? WHITE : def(src).light.clone();
    }

    /** The tint's two passes over the real faces: a colour filter (multiply) and a lift (add); colour only, on top of the face. */
    private static final class Tint {
        static final RenderType MUL = type("eidolonunchained_fx_tint_mul", true), ADD = type("eidolonunchained_fx_tint_add", false);

        private static RenderType type(String name, boolean multiply) {
            return new RenderType(name, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    4096, false, false, () -> {
                com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                if (multiply) com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.DST_COLOR,
                        com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
                else com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                        com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
                com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
                com.mojang.blaze3d.systems.RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
                com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
                com.mojang.blaze3d.systems.RenderSystem.disableCull();
                com.mojang.blaze3d.systems.RenderSystem.polygonOffset(-1, -10);
                com.mojang.blaze3d.systems.RenderSystem.enablePolygonOffset();
            }, () -> {
                com.mojang.blaze3d.systems.RenderSystem.polygonOffset(0, 0);
                com.mojang.blaze3d.systems.RenderSystem.disablePolygonOffset();
                com.mojang.blaze3d.systems.RenderSystem.enableCull();
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
                com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            }) {
            };
        }
    }

    // ---------------------------------------------------------------- outside the world (codex pages)

    /** An instance that is never ticked or added to the world: a page draws it with {@link #drawAt}. Null if {@code id} is unknown. */
    public static Inst preview(ResourceLocation id, float length) {
        var src = FxEffects.DEFS.get(id);
        return src == null ? null : new Inst(def(src), new FxPlayPacket(id, 0, 0, 0, 0, 0, 1, 0, length, 0, Map.of(), 0), 0);
    }

    /**
     * Decals, the model and billboards (no particles, no light) at frame {@code f}; {@code view} takes model blocks to the
     * target space, {@code facing} turns a billboard's quad to face the viewer, {@code look} points away from the viewer.
     */
    public static void drawAt(Inst in, float f, Matrix4f view, Quaternionf facing, Vector3f look) {
        VIEW_N.set(view).normal();
        decals(in, f, view, 0, 0, 0, null);
        if (in.d.bones > 0) model(in, f, view, 0, 0, 0, null);
        billboards(in, f, view, facing, look, 0, 0, 0);
        BUFFERS.endBatch();
    }

    /**
     * Grows {@code b} (min x y z, max x y z, blocks) to hold an instance played {@code dz} blocks along +Z: every layer's
     * place, billboards and decals by their largest size.
     */
    public static void bounds(Inst in, float dz, float[] b) {
        for (var l : in.layers) {
            if (l.at == null) continue;
            in.turn.transformPosition(l.at[0], l.at[1], l.at[2], V);
            float h = 0;
            if (l.size != null && (l.type == FxSequence.Type.BILLBOARD || l.type == FxSequence.Type.DECAL)) {
                for (float s : l.size.v) h = Math.max(h, s);
                float grow = 1;
                if (l.grow != null) for (float s : l.grow.v) grow = Math.max(grow, s);
                h = h * grow * in.scale / 32f;
            }
            b[0] = Math.min(b[0], V.x - h); b[1] = Math.min(b[1], V.y - (l.type == FxSequence.Type.DECAL ? 0 : h)); b[2] = Math.min(b[2], V.z + dz - h);
            b[3] = Math.max(b[3], V.x + h); b[4] = Math.max(b[4], V.y + (l.type == FxSequence.Type.DECAL ? 0 : h)); b[5] = Math.max(b[5], V.z + dz + h);
        }
        b[1] = Math.max(b[1], 0);           // the ground hides anything under it
    }

    /** The frames an instance runs, its 2D layers included. */
    public static float frames(Inst in) {
        return in.endTicks * in.d.fps / 20f;
    }

    public static float fps(Inst in) {
        return in.d.fps;
    }

    /** The ticks after an instance's start its last particle is gone. */
    public static int particleTicks(Inst in) {
        int end = 0;
        for (Plan p : in.plans) end = Math.max(end, (int) Math.floor(p.born()) + Math.max(1, Math.round(p.life())) + 2);
        return end;
    }

    /**
     * A page's particles of {@code in}, {@code ticks} whole game ticks after it started (its age 0) plus {@code pt}: the
     * world's schedule (born on the tick {@link #tick} spawns them and drawn from the next, as the particle engine adds them, the per-effect cap) and each particle's own rules
     * ({@link FxParticle}: move, drag, gravity, landing, flipbook, alpha and size over life), on a flat ground at the
     * effect's height. Drawn camera-facing by {@code facing} through {@code view}.
     */
    public static void particlesAt(Inst in, int ticks, float pt, Matrix4f view, Quaternionf facing) {
        if (in.pageKeep == null) {
            // which plans the world would spawn: none past the effect's live cap at their tick
            in.pageKeep = new boolean[in.plans.length];
            for (int i = 0; i < in.plans.length; i++) {
                int at = (int) Math.floor(in.plans[i].born()), live = 0;
                for (int j = 0; j < i; j++)
                    if (in.pageKeep[j] && at < (int) Math.floor(in.plans[j].born()) + Math.max(1, Math.round(in.plans[j].life())) + 1) live++;
                in.pageKeep[i] = live < in.d.perEffectCap;
            }
        }
        VIEW_N.set(view).normal();
        VIEW_N.transform(0, 0, 1, N);
        double[] s = new double[3], v = new double[3];
        for (int i = 0; i < in.plans.length; i++) {
            Plan p = in.plans[i];
            // spawned at the end of tick floor(born); the particle engine takes it in on the next tick (after ticking the
            // ones it has), so it is first drawn one tick later at age 0 and first moves the tick after
            int m = ticks - 2 - (int) Math.floor(p.born()), life = Math.max(1, Math.round(p.life()));
            if (!in.pageKeep[i] || m < 0 || m > life) continue;
            Part part = p.part();
            float fall = part.gravity * in.scale;
            s[0] = p.x(); s[1] = p.y(); s[2] = p.z();
            v[0] = p.vx(); v[1] = p.vy(); v[2] = p.vz();
            double ox = s[0], oy = s[1], oz = s[2];
            boolean stopped = false;
            for (int k = 0; k < m; k++) {
                ox = s[0]; oy = s[1]; oz = s[2];
                boolean grounded = false;
                if (!stopped) {
                    // Particle.move against the page's ground (y 0) only
                    double dy = v[1];
                    if (part.collide && s[1] >= 0 && s[1] + dy < 0) dy = -s[1];
                    s[0] += v[0]; s[1] += dy; s[2] += v[2];
                    if (Math.abs(v[1]) >= 1e-5f && Math.abs(dy) < 1e-5f) stopped = true;
                    grounded = dy != v[1] && v[1] < 0;
                }
                FxParticle.afterMove(part, fall, part.collide && grounded, v);
            }
            var sprites = part.sprites();
            var spr = sprites[FxParticle.sprite(part, sprites.length, m, life, p.pick())];
            float a = FxParticle.alpha(part, m, life), half = FxParticle.size(part, p.size() * in.scale, m + pt, life);
            if (a <= 0.003f || half <= 0) continue;
            float roll = m == 0 ? 0 : (m - 1 + pt) * p.spin();
            Q.set(facing);
            if (roll != 0) Q.rotateZ(roll);
            float cx = (float) (ox + (s[0] - ox) * pt), cy = (float) (oy + (s[1] - oy) * pt), cz = (float) (oz + (s[2] - oz) * pt);
            if (m == 0) { cx = (float) s[0]; cy = (float) s[1]; cz = (float) s[2]; }
            RenderType type = part.blend == 0 ? RenderType.eyes(TextureAtlas.LOCATION_PARTICLES)
                    : part.blend == 1 ? RenderType.entityTranslucentEmissive(TextureAtlas.LOCATION_PARTICLES) : RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_PARTICLES);
            VertexConsumer b = BUFFERS.getBuffer(type);
            float c = part.blend == 0 ? a : 1, al = part.blend == 0 ? 1 : a;
            float[][] uv = {{spr.getU1(), spr.getV1()}, {spr.getU1(), spr.getV0()}, {spr.getU0(), spr.getV0()}, {spr.getU0(), spr.getV1()}};
            for (int k = 0; k < 4; k++) {
                V.set(CORNER[k][0], CORNER[k][1], 0).rotate(Q).mul(half);
                view.transform(P.set(cx + V.x, cy + V.y, cz + V.z, 1));
                b.vertex(P.x, P.y, P.z, c, c, c, al, uv[k][0], uv[k][1], OverlayTexture.NO_OVERLAY, 0xF000F0, N.x, N.y, N.z);
            }
        }
        BUFFERS.endBatch();
    }

    // ---------------------------------------------------------------- reloads

    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            // a resource reload rebakes GeckoLib models and restitches the particle atlas: parse again on the next client tick
            event.registerReloadListener((ResourceManagerReloadListener) rm -> {
                INSTANCES.clear();
                for (var def : FxEffects.DEFS.values()) {
                    def.client = null;
                    def.parsed = null;
                    def.ballParsed = null;
                }
                com.bluelotuscoding.eidolonunchained.fx.FxBall.clearCache();
                preloadDue = true;
            });
        }
    }
}
