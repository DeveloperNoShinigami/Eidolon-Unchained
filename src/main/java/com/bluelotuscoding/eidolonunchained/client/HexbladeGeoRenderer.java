package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EUClientConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeGeo;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;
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
 * In first person the hand is drawn in view space with its own projection, so the particles appear at the matching
 * point in the world: close to the drawn blade, not exactly on it.
 */
public class HexbladeGeoRenderer extends GeoItemRenderer<HexbladeItem> {
    /** The modelled energy blade: not drawn on a wisp blade (wisps replace it); its child bones still carry the locators. */
    private static final String ENERGY_BONE = "energy";
    // ponytail: cost ceiling = WISP_BUDGET new particles per blade per tick x ~4 ticks of life = about 350 live wisps per
    // awakened blade in view. Raise the budget or lifetime only if the shape stops reading as solid.
    private static final int WISP_BUDGET = 90;
    private static final List<ParticleKeyframeData> PENDING = new ArrayList<>();

    private EnergyColors.Pair colour = EnergyColors.DEFAULT;   // the god's energy colour of the blade being rendered
    private boolean hideCubes;

    static {
        HexbladeGeo.particleSink = PENDING::add;
    }

    private record Locator(String name, float x, float y, float z) {
    }

    private final Map<String, List<Locator>> locatorsByBone = new HashMap<>();
    private final List<String> spine = new ArrayList<>();
    private final Map<String, Vec3> located = new HashMap<>();
    private final Map<Long, Long> lastAmbientTick = new HashMap<>();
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
                located.put(l.name(), toWorld(v.x(), v.y(), v.z()));
            }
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

    @Override
    public void renderFinal(PoseStack poseStack, HexbladeItem animatable, BakedGeoModel model, MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        super.renderFinal(poseStack, animatable, model, bufferSource, buffer, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
        colour = animatable.energyColor();
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && !Minecraft.getInstance().isPaused() && renderPerspective != ItemDisplayContext.GUI) {   // slots: no world particles
            Vec3 up = tipward();
            for (ParticleKeyframeData data : PENDING) {
                Vec3 at = located.get(data.getLocator());
                if (at != null) effect(level, data.getEffect(), data.getLocator(), at, up);
            }
            if (currentItemStack != null && HexbladeItem.isAwakened(currentItemStack) && !spine.isEmpty()) {
                long id = GeoItem.getId(currentItemStack);
                long tick = level.getGameTime();
                Long last = lastAmbientTick.put(id, tick);
                if (last == null || last != tick) {
                    if (wisps(animatable)) fillBlade(level, up);
                    else wreathe(level, up);
                }
                if (lastAmbientTick.size() > 64) lastAmbientTick.clear();
            }
        }
        PENDING.clear();
        located.clear();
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
     * {@code blade_tip}. Short-lived, sized to the blade's width, drifting a little toward the tip, flickering in
     * alpha and size; brighter core in the middle, the god's edge colour toward the edges. Plus one now and then at a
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
            for (int i = 0; i < count; i++) {
                double t = rnd.nextDouble(), u = rnd.nextDouble();
                Vec3 at = l[k].lerp(l[k + 1], t).lerp(r[k].lerp(r[k + 1], t), u);
                float edge = (float) Math.abs(2 * u - 1);              // 0 in the middle, 1 on the edges
                double v = 0.01 + 0.02 * rnd.nextDouble();
                float flicker = 0.75f + 0.5f * rnd.nextFloat();
                float size = (float) Math.max(0.03, Math.min(0.3, (w0 + (w1 - w0) * t) * 0.9));   // a wisp as wide as the blade is here: the taper shows
                energy(EidolonParticles.WISP_PARTICLE, 0.5f + 0.4f * rnd.nextFloat(), size * flicker, 3 + rnd.nextInt(3), 0.8f * edge)
                        .randomOffset(0.004).randomVelocity(0.002)
                        .addVelocity(up.x * v, up.y * v, up.z * v).spawn(level, at.x, at.y, at.z);
            }
        }
        Vec3 back = located.get("back" + rnd.nextInt(n));
        if (back != null) {
            energy(EidolonParticles.WISP_PARTICLE, 0.6f, 0.06f, 5, 0.5f).randomOffset(0.02).randomVelocity(0.006)
                    .addVelocity(up.x * 0.015, up.y * 0.015, up.z * 0.015).spawn(level, back.x, back.y, back.z);
        }
    }

    /** A particle in the god's energy colour: {@code mix} 0 starts at the core, 1 at the edge colour; it always ends at the edge. */
    private Particles.ParticleBuilder energy(RegistryObject<?> type, float alpha, float scale, int life, float mix) {
        var c = colour;
        float r = c.coreR() + (c.edgeR() - c.coreR()) * mix, g = c.coreG() + (c.edgeG() - c.coreG()) * mix, b = c.coreB() + (c.edgeB() - c.coreB()) * mix;
        return Particles.create(type).setColor(r, g, b, c.edgeR(), c.edgeG(), c.edgeB()).setAlpha(alpha, 0f).setScale(scale, scale * 0.5f).setLifetime(life).disableGravity();
    }

    private Particles.ParticleBuilder energy(RegistryObject<?> type, float alpha, float scale, int life) {
        return energy(type, alpha, scale, life, 0f).setScale(scale, 0f);
    }

    /**
     * Effect names from the clips' particle keyframes; unknown names do nothing. Keys on a {@code spine<k>} locator
     * also fire across that segment, out to its {@code edge_l<k>} / {@code edge_r<k>} wing points, and at {@code back<k>}.
     */
    private void effect(ClientLevel level, String name, String locator, Vec3 at, Vec3 up) {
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
                case "soul_puff" -> energy(EidolonParticles.WISP_PARTICLE, 0.45f, 0.18f, 22).randomOffset(0.04).randomVelocity(0.01).addVelocity(up.x * 0.015, up.y * 0.015, up.z * 0.015).spawn(level, p.x, p.y, p.z);
                default -> {
                }
            }
        }
    }
}
