package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EUClientConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeGeo;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import elucent.eidolon.client.particle.Particles;
import elucent.eidolon.registries.EidolonParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.keyframe.event.data.ParticleKeyframeData;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.RenderUtils;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders a scripted hexblade that has {@code .geoModel(...)} in hand, on the ground, in item frames and on other
 * players and mobs, and in GUI slots (the generated item model is the display model, see
 * {@code HexbladeItemBuilder#generateAssetJsons}). Parts in {@code <name>_geo_glowmask.png} glow when that file exists.
 * <p>
 * Soul-fire: the model's locators (bone {@code "locators"} in the geo file) are placed in the world every render, and
 * the clip's particle keyframes spawn Eidolon's glowing particles there: {@code soul_burst}, {@code soul_flare},
 * {@code soul_puff}; spine keys also fire out to that segment's edge locators and its back-face locator. All of them are
 * in the colour of the blade's god ({@link HexbladeItem#energyColor()}: a bright core fading to a darker edge).
 * <p>
 * While the blade is awakened, in the world (never in GUI slots), a wreath of flames and wisps in the god's colour covers it
 * (random points between the {@code edge_l<k>}/{@code edge_r<k>} locators and along the tip, plus the {@code back<k>} locators on
 * the back face), drifting toward the tip, and the modelled {@code energy} bone is drawn as the model has it.
 * <p>
 * A blade built with {@code .wispBlade(true)} instead <em>is</em> Eidolon's wisp particles: every tick they fill the shape between
 * the {@code edge_l<k>}/{@code edge_r<k>} locators of each spine segment and the leaf tip, so its modelled {@code energy} bone
 * and any {@code energy_fill*} bones (with their children) are never drawn, in the GUI too; only their locators are read.
 * Other bones (a channel, vines, pulses) still draw, and {@code energy_fill*} cores stay drawn in first person and GUI slots. The client config {@code hexblades.energy} lets each player force
 * wisps or the modelled energy on every blade.
 * In first person the hand is drawn in view space with its own projection; {@link #handToWorld} maps each locator
 * through both projections, so the particles land where the drawn hilt is on screen.
 */
public class HexbladeGeoRenderer extends GeoItemRenderer<HexbladeItem> {
    /** The modelled energy blade: not drawn on a wisp blade (wisps replace it); its child bones still carry the locators. */
    private static final String ENERGY_BONE = "energy";
    // ponytail: cost ceiling = WISP_BUDGET fill + as many outline particles per blade per tick x ~3.5 ticks of life = about
    // 1250 live wisps per awakened blade in view (finer, denser and shorter-lived since 2026-12-02: a solid, sharp blade that
    // stays put). Measure fps with several blades in view; lower it if fps drops.
    private static final int WISP_BUDGET = 180;
    private static final List<ParticleKeyframeData> PENDING = new ArrayList<>();

    private EnergyColors.Pair colour = EnergyColors.DEFAULT;   // the god's energy colour of the blade being rendered
    private boolean hideCubes;
    private Matrix4f bodyPose;   // the energy bone's pose this render, for an fx blade's body
    private Vec3 carry = Vec3.ZERO;   // the holder's motion per tick, given to every blade wisp

    static {
        HexbladeGeo.particleSink = PENDING::add;
    }

    private record Locator(String name, float x, float y, float z) {
    }

    private final Map<String, List<Locator>> locatorsByBone = new HashMap<>();
    private final List<String> spine = new ArrayList<>();
    private final Map<String, Vec3> located = new HashMap<>();
    private final Map<Long, Long> lastAmbientTick = new HashMap<>();
    private final Map<String, Long> lastFx = new HashMap<>();
    private boolean hasEdges;

    /** Wisp blade or modelled energy: the blade's own .wispBlade, unless the player's client config overrides it. */
    private boolean wisps(HexbladeItem blade) {
        return switch (EUClientConfig.HEXBLADE_ENERGY.get()) {
            case WISPS -> hasEdges;
            case MODEL -> false;
            case BLADE -> blade.wispBlade();
        };
    }

    /**
     * Where wisps can't sit on the drawn blade (first person: the hand has its own projection; GUI: no particles), an
     * {@code energy_fill*} core stays drawn so the channel is never empty. The whole-blade {@code energy} bone keeps its old rule.
     */
    private boolean wispsShowHere(String bone) {
        if (ENERGY_BONE.equals(bone)) return true;
        return renderPerspective != ItemDisplayContext.GUI && !renderPerspective.firstPerson();
    }

    /** Hidden on a wisp blade: the bone named {@code energy} or any {@code energy_fill*} bone, each with its subtree. */
    private static boolean energyFill(String bone) {
        return ENERGY_BONE.equals(bone) || bone.startsWith("energy_fill");
    }

    public HexbladeGeoRenderer(ResourceLocation id) {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(HexbladeItem item) {
                return HexbladeGeo.geo(id);
            }

            @Override
            public ResourceLocation getTextureResource(HexbladeItem item) {
                return HexbladeGeo.texture(id);
            }

            @Override
            public ResourceLocation getAnimationResource(HexbladeItem item) {
                return HexbladeGeo.animations(id);
            }
        });
        if (Minecraft.getInstance().getResourceManager().getResource(HexbladeGeo.glowmask(id)).isPresent()) {
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
        readLocators(HexbladeGeo.geo(id));
    }

    /** GeckoLib does not keep locators, so read them from the geo file: bedrock space, x mirrored, 1/16 block. */
    private void readLocators(ResourceLocation geo) {
        var res = Minecraft.getInstance().getResourceManager().getResource(geo);
        if (res.isEmpty()) return;
        try (Reader reader = res.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var boneEl : root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                JsonObject bone = boneEl.getAsJsonObject();
                if (!bone.has("locators")) continue;
                for (var e : bone.getAsJsonObject("locators").entrySet()) {
                    var v = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray() : e.getValue().getAsJsonObject().getAsJsonArray("offset");
                    var loc = new Locator(e.getKey(), -v.get(0).getAsFloat() / 16f, v.get(1).getAsFloat() / 16f, v.get(2).getAsFloat() / 16f);
                    locatorsByBone.computeIfAbsent(bone.get("name").getAsString(), k -> new ArrayList<>()).add(loc);
                    if (loc.name().startsWith("spine")) spine.add(loc.name());
                    if (loc.name().startsWith("edge_l")) hasEdges = true;
                }
            }
        } catch (Exception e) {
            EidolonUnchained.LOGGER.warn("hexblade geo {}: could not read locators: {}", geo, e.toString());
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, HexbladeItem animatable, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        List<Locator> locs = isReRender ? null : locatorsByBone.get(bone.getName());
        if (locs != null) {
            poseStack.pushPose();
            RenderUtils.prepMatrixForBone(poseStack, bone);
            var pose = poseStack.last().pose();
            for (Locator l : locs) {
                Vector4f v = pose.transform(new Vector4f(l.x(), l.y(), l.z(), 1f));
                located.put(l.name(), renderPerspective.firstPerson() ? handToWorld(v) : toWorld(v.x(), v.y(), v.z()));
            }
            poseStack.popPose();
        }
        // an fx blade: its body model is drawn in this bone's place after the pass (renderFinal), never in the glow re-render
        if (!isReRender && ENERGY_BONE.equals(bone.getName()) && !bone.isHidden() && animatable.bladeFx() != null && wisps(animatable)) {
            poseStack.pushPose();
            RenderUtils.prepMatrixForBone(poseStack, bone);
            bodyPose = new Matrix4f(poseStack.last().pose());
            poseStack.popPose();
        }
        boolean before = hideCubes;
        if (energyFill(bone.getName()) && wisps(animatable) && wispsShowHere(bone.getName())) hideCubes = true;    // the locators above are captured; the subtree just draws nothing
        try {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        } finally {
            hideCubes = before;
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        if (!hideCubes) super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    /**
     * Render space → world. In-world rendering (third person, other players, mobs, ground, frames) is camera-relative
     * with the camera's rotation applied; first-person hands are drawn in view space. Both undo with the inverse view
     * rotation plus the camera position.
     */
    private static Vec3 toWorld(float x, float y, float z) {
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Quaternionf view = Axis.XP.rotationDegrees(cam.getXRot()).mul(Axis.YP.rotationDegrees(cam.getYRot() + 180f));
        Vector3f p = view.conjugate().transform(new Vector3f(x, y, z));
        return cam.getPosition().add(p.x(), p.y(), p.z());
    }

    /**
     * First person: the hand is drawn with its own projection (a fixed 70° field of view, its own view bobbing), the
     * world with the player's (fov setting, flying/sprint zoom, bobbing). A hand-space point is put through the hand's
     * projection to its spot on screen, then back through the world's projection at the same depth: the particle lands
     * exactly where the drawn hilt is on screen.
     */
    private static Vec3 handToWorld(Vector4f v) {
        Vector4f c = RenderSystem.getProjectionMatrix().transform(new Vector4f(v));
        Vector4f w = new Matrix4f(WorldProjection.MATRIX).invert().transform(c);
        if (Math.abs(w.w) < 1e-6f) return toWorld(v.x(), v.y(), v.z());
        return toWorld(w.x / w.w, w.y / w.w, w.z / w.w);
    }

    /** The world pass's projection matrix (with the player's field of view and bobbing), kept for {@link #handToWorld}. */
    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
    public static final class WorldProjection {
        static final Matrix4f MATRIX = new Matrix4f();

        @SubscribeEvent
        public static void capture(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) MATRIX.set(event.getProjectionMatrix());
        }
    }

    @Override
    public void renderFinal(PoseStack poseStack, HexbladeItem animatable, BakedGeoModel model, MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        super.renderFinal(poseStack, animatable, model, bufferSource, buffer, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        colour = animatable.energyColor();
        // the blade in the local player's hand: its wisps travel with the player, so walking or flying leaves no gap
        var me = Minecraft.getInstance().player;
        carry = me != null && currentItemStack != null && (held(me.getMainHandItem()) || held(me.getOffhandItem())) ? me.getDeltaMovement() : Vec3.ZERO;
        ClientLevel level = Minecraft.getInstance().level;
        boolean thin = wisps(animatable);
        var fx = thin ? animatable.bladeFx() : null;
        if (fx != null && bodyPose != null && level != null) {   // slow flow toward the tip: a fifth of the blade per second
            float t = (level.getGameTime() % 20000 + partialTick) / 20f;
            FxClient.bladeBody(fx, bodyPose, bufferSource, t * 0.2f % 1f);
        }
        bodyPose = null;
        // where the blade is drawn now, every frame (first person included): an fx blade's locked particles read it
        if (level != null && currentItemStack != null && renderPerspective != ItemDisplayContext.GUI) {
            BladeFrame f = bladeFrame();
            if (f != null) { f.hand = renderPerspective.firstPerson(); BladeFrame.put(GeoItem.getId(currentItemStack), f, level.getGameTime()); }
        }
        // a new particle waits in the engine's queue until the next tick and is first moved the tick after, while the
        // hand moves on: start it where the hand will be then, so from then on it moves exactly with the blade
        if (fx == null && carry.lengthSqr() > 1e-8) located.replaceAll((k, p) -> p.add(carry.scale(2 - partialTick)));
        if (level != null && !Minecraft.getInstance().isPaused() && renderPerspective != ItemDisplayContext.GUI) {   // slots: no world particles
            Vec3 up = tipward();
            for (ParticleKeyframeData data : PENDING) {
                Vec3 at = located.get(data.getLocator());
                // an fx blade plays only fx effects (namespaced): the built-in soul_* keys are Eidolon world wisps that
                // lag behind the hand and swell into a fog over the blade; its locked .bladeFx emitters replace them
                if (at != null && (fx == null || data.getEffect().indexOf(':') > 0)) effect(level, data.getEffect(), data.getLocator(), at, up, thin);
            }
            if (currentItemStack != null && HexbladeItem.isAwakened(currentItemStack) && !spine.isEmpty() && bladeFormed()) {
                long id = GeoItem.getId(currentItemStack);
                long tick = level.getGameTime();
                Long last = lastAmbientTick.put(id, tick);
                if (last == null || last != tick) {
                    if (fx != null) FxClient.bladeTick(fx, id, level.random, colour);
                    else if (thin) fillBlade(level, up);
                    else wreathe(level, up);
                }
                if (lastAmbientTick.size() > 64) lastAmbientTick.clear();
            }
        }
        PENDING.clear();
        located.clear();
    }


    /** The blade's edge lines from the located {@code edge_l<k>}/{@code edge_r<k>} pairs, closed at {@code blade_tip}; null when one is missing. */
    private BladeFrame bladeFrame() {
        int n = spine.size();
        Vec3 tip = located.get("blade_tip");
        int m = tip != null ? n + 1 : n;
        if (m < 2) return null;
        Vec3[] l = new Vec3[m], r = new Vec3[m];
        for (int k = 0; k < n; k++) {
            l[k] = located.get("edge_l" + k);
            r[k] = located.get("edge_r" + k);
            if (l[k] == null || r[k] == null) return null;
        }
        if (tip != null) l[n] = r[n] = tip;
        return new BladeFrame(l, r);
    }

    /** The local player's held stack is this blade: same item and same GeckoLib id (its energy tag changes every tick). */
    private boolean held(ItemStack hand) {
        return hand.getItem() == currentItemStack.getItem() && GeoItem.getId(hand) == GeoItem.getId(currentItemStack);
    }

    /** World direction from the guard toward the tip (straight up when the locators are missing). */
    private Vec3 tipward() {
        Vec3 a = located.get("spine0"), b = located.get("blade_tip");
        if (a == null || b == null || a.distanceToSqr(b) < 1e-6) return new Vec3(0, 1, 0);
        return b.subtract(a).normalize();
    }

    /**
     * The awakened soul-fire wreath (blades without {@code .wispBlade}): a few short-lived flames and wisps per tick at random
     * points across the blade, between its left and right edge locators ({@code edge_l<k>}, {@code edge_r<k>}, slightly past
     * the edges) and along the leaf tip, drifting toward the tip; one in five at a {@code back<k>} locator. In the god's colour.
     */
    private void wreathe(ClientLevel level, Vec3 up) {
        var rnd = level.random;
        for (int n = 0; n < 5; n++) {
            Vec3 at;
            int k = rnd.nextInt(spine.size());
            Vec3 l = located.get("edge_l" + k), r = located.get("edge_r" + k);
            Vec3 back = located.get("back" + k);
            if (n == 3 && back != null) {
                at = back;                                   // the back face: fire pours out where the processes were
            } else if (n == 4 && located.containsKey("blade_tip") && located.containsKey("spine" + (spine.size() - 1))) {
                at = located.get("spine" + (spine.size() - 1)).lerp(located.get("blade_tip"), rnd.nextDouble());
            } else if (l != null && r != null) {
                at = l.lerp(r, -0.1 + 1.2 * rnd.nextDouble());
            } else {
                at = located.get(spine.get(k));
            }
            if (at == null) continue;
            double v = 0.015 + 0.025 * rnd.nextDouble();
            float size = 0.08f + 0.14f * rnd.nextFloat();
            float a = 0.25f + 0.35f * rnd.nextFloat();
            var type = rnd.nextInt(3) == 0 ? EidolonParticles.WISP_PARTICLE : EidolonParticles.FLAME_PARTICLE;
            energy(type, a, size, 8 + rnd.nextInt(9)).randomOffset(0.04).randomVelocity(0.006)
                    .addVelocity(up.x * v, up.y * v, up.z * v).spawn(level, at.x, at.y, at.z);
        }
    }

    /**
     * The awakened blade of a {@code .wispBlade(true)} hexblade, made of Eidolon's wisps: each tick, new wisps fill the shape between the {@code edge_l<k>} and
     * {@code edge_r<k>} locators of every spine segment ({@code k} to {@code k+1}) and the leaf from the last pair to
     * {@code blade_tip}. Short-lived and held in place (no drift), dense, sized to the blade's width, flickering a
     * little in size; brighter core in the middle, the god's edge colour toward the edges. Plus one now and then at a
     * {@code back<k>} locator.
     */
    private void fillBlade(ClientLevel level, Vec3 up) {
        int n = spine.size();
        Vec3[] l = new Vec3[n + 1], r = new Vec3[n + 1];
        for (int k = 0; k < n; k++) {
            l[k] = located.get("edge_l" + k);
            r[k] = located.get("edge_r" + k);
            if (l[k] == null || r[k] == null) return;                  // a locator is missing: not the layout we know
        }
        Vec3 tip = located.get("blade_tip");
        int segs = n - 1;                                             // 0..n-2: spine k to k+1
        if (tip != null) {
            l[n] = r[n] = tip;                                         // the leaf closes to a point
            segs = n;
        }
        if (segs < 1) return;
        double[] len = new double[segs];
        double total = 0;
        for (int k = 0; k < segs; k++) {
            len[k] = l[k].add(r[k]).scale(0.5).distanceTo(l[k + 1].add(r[k + 1]).scale(0.5)) + 1e-4;
            total += len[k];
        }
        var rnd = level.random;
        for (int k = 0; k < segs; k++) {
            int count = Math.max(1, (int) Math.round(WISP_BUDGET * len[k] / total));
            double w0 = l[k].distanceTo(r[k]), w1 = l[k + 1].distanceTo(r[k + 1]);
            // stratified (a jittered grid, 4 across): even cover with no gaps or clumps, for the same particle count
            int across = 4, rows = Math.max(1, count / across);
            for (int i = 0; i < rows * across; i++) {
                double t = (i / across + rnd.nextDouble()) / rows, u = (i % across + rnd.nextDouble()) / across;
                Vec3 at = l[k].lerp(l[k + 1], t).lerp(r[k].lerp(r[k + 1], t), u);
                float edge = (float) Math.abs(2 * u - 1);              // 0 in the middle, 1 on the edges
                // locked in place (user 2026-12-02): no drift, a short life, so the wisps sit on the blade as one solid shape
                float flicker = 0.85f + 0.3f * rnd.nextFloat();
                double w = w0 + (w1 - w0) * t;
                // never wider than twice the distance to the nearer edge: the wisps stay inside the outline, so the blade
                // reads as a blade (straight edges, a real point) instead of a soft column
                // (a wisp's soft halo draws about twice its scale, hence the 0.5)
                // finer than the halo rule alone (user 2026-12-02: sharpen it): many small wisps fill evenly, big ones blotch
                float size = (float) Math.max(0.02, Math.min(0.2, 0.4 * Math.min(w * 0.9, (1 - edge) * w + 0.02)));
                energy(EidolonParticles.WISP_PARTICLE, 0.7f + 0.25f * rnd.nextFloat(), size * flicker, 3 + rnd.nextInt(2), 0.8f * edge)
                        .addVelocity(carry.x, carry.y, carry.z).spawn(level, at.x, at.y, at.z);
            }
            // the edges: small bright wisps right on both edge lines (and up the point), a crisp outline
            // (a hair inside the line, so the halo ends on it), in the edge colour at full brightness
            // evenly spaced along each line (jittered), small, so they join into one continuous line instead of beads
            int perSide = Math.max(1, count / 2);
            for (int i = 0; i < 2 * perSide; i++) {
                double t = (i / 2 + rnd.nextDouble()) / perSide;
                Vec3 lt = l[k].lerp(l[k + 1], t), rt = r[k].lerp(r[k + 1], t);
                Vec3 at = i % 2 == 0 ? lt.lerp(rt, 0.03) : rt.lerp(lt, 0.03);
                outline(0.014f + 0.006f * rnd.nextFloat(), 3 + rnd.nextInt(2)).addVelocity(carry.x, carry.y, carry.z)
                        .spawn(level, at.x, at.y, at.z);
            }
        }
        Vec3 back = located.get("back" + rnd.nextInt(n));
        if (back != null) {
            energy(EidolonParticles.WISP_PARTICLE, 0.6f, 0.06f, 5, 0.5f).randomOffset(0.02).randomVelocity(0.006)
                    .addVelocity(up.x * 0.015, up.y * 0.015, up.z * 0.015).spawn(level, back.x, back.y, back.z);
        }
    }

    /** False while a clip holds the blade at scale 0 (its edge locators collapse onto one point): no wreath or wisps then. */
    private boolean bladeFormed() {
        Vec3 l = located.get("edge_l0"), r = located.get("edge_r0");
        return l == null || r == null || l.distanceToSqr(r) > 1e-6;
    }

    /** A particle in the god's energy colour: {@code mix} 0 starts at the core, 1 at the edge colour; it always ends at the edge. */
    private Particles.ParticleBuilder energy(RegistryObject<?> type, float alpha, float scale, int life, float mix) {
        var c = colour;
        float r = c.coreR() + (c.edgeR() - c.coreR()) * mix, g = c.coreG() + (c.edgeG() - c.coreG()) * mix, b = c.coreB() + (c.edgeB() - c.coreB()) * mix;
        return Particles.create(type).setColor(r, g, b, c.edgeR(), c.edgeG(), c.edgeB()).setAlpha(alpha, 0f).setScale(scale, scale * 0.5f).setLifetime(life).disableGravity();
    }

    /** An outline wisp: the edge colour raised to full brightness (same hue), so the blade's edges read even on a deep colour. */
    private Particles.ParticleBuilder outline(float scale, int life) {
        var c = colour;
        float m = Math.max(1e-3f, Math.max(c.edgeR(), Math.max(c.edgeG(), c.edgeB())));
        float r = c.edgeR() / m, g = c.edgeG() / m, b = c.edgeB() / m;
        return Particles.create(EidolonParticles.WISP_PARTICLE).setColor(r, g, b, r, g, b).setAlpha(0.9f, 0f)
                .setScale(scale, scale * 0.5f).setLifetime(life).disableGravity();
    }

    private Particles.ParticleBuilder energy(RegistryObject<?> type, float alpha, float scale, int life) {
        return energy(type, alpha, scale, life, 0f).setScale(scale, 0f);
    }

    /**
     * Effect names from the clips' particle keyframes; unknown names do nothing. A name with a namespace
     * ({@code eu_examples:dark_eye}) plays that fx effect at the locator. Keys on a {@code spine<k>} locator
     * also fire across that segment, out to its {@code edge_l<k>} / {@code edge_r<k>} wing points, and at {@code back<k>}.
     */
    private void effect(ClientLevel level, String name, String locator, Vec3 at, Vec3 up, boolean thin) {
        // a namespaced name is an fx effect (EidolonUnchained.fx(...)), played once here, at the locator
        if (name.indexOf(':') > 0) {
            // one keyframe can reach several renders of the same blade (hand and body, other views): play it once
            long tick = level.getGameTime();
            Long last = lastFx.put((currentItemStack == null ? 0 : GeoItem.getId(currentItemStack)) + "|" + name, tick);
            if (last == null || tick - last > 10) com.bluelotuscoding.eidolonunchained.api.FxEffects.play(level, name, at, 0, 0, Map.of());
            if (lastFx.size() > 64) lastFx.clear();
            return;
        }
        List<Vec3> points = new ArrayList<>();
        points.add(at);
        if (locator.startsWith("spine")) {
            String k = locator.substring(5);
            Vec3 l = located.get("edge_l" + k), r = located.get("edge_r" + k);
            if (l != null && r != null) {
                points.add(l);
                points.add(r);
                points.add(at.lerp(l, 0.5));
                points.add(at.lerp(r, 0.5));
            }
            Vec3 back = located.get("back" + k);
            if (back != null) points.add(back);
        }
        for (Vec3 p : points) {
            switch (name) {
                case "soul_burst" -> {
                    energy(EidolonParticles.WISP_PARTICLE, 0.6f, 0.28f, 18).randomOffset(0.05).randomVelocity(0.03).addVelocity(up.x * 0.02, up.y * 0.02, up.z * 0.02).repeat(level, p.x, p.y, p.z, 3);
                    energy(EidolonParticles.SPARKLE_PARTICLE, 0.8f, 0.14f, 12).randomOffset(0.06).randomVelocity(0.045).repeat(level, p.x, p.y, p.z, 2);
                }
                case "soul_flare" -> {
                    energy(EidolonParticles.FLAME_PARTICLE, 0.7f, 0.25f, 16).randomOffset(0.05).randomVelocity(0.015).addVelocity(0, 0.02, 0).repeat(level, p.x, p.y, p.z, 4);
                    energy(EidolonParticles.SPARKLE_PARTICLE, 1f, 0.2f, 10).randomOffset(0.08).repeat(level, p.x, p.y, p.z, 3);
                }
                // on a wisp blade a big puff reads as a stray glow ball beside the thin blade: keep it small and short
                case "soul_puff" -> energy(EidolonParticles.WISP_PARTICLE, 0.45f, thin ? 0.05f : 0.18f, thin ? 8 : 22).randomOffset(0.04).randomVelocity(0.01).addVelocity(up.x * 0.015, up.y * 0.015, up.z * 0.015).spawn(level, p.x, p.y, p.z);
                default -> {
                }
            }
        }
    }
}
