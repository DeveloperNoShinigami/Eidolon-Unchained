package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The chant's body animations through Player Animator (optional: every PA class is in here, and callers check
 * {@link ChantClient#PLAYER_ANIMATOR} first, so this class never loads without it). One layer per player; the synced chant state names the animation (ChantStatePacket.anim):
 * the looping chant animation fades in while the signs show and out when they stop; the cast animation fades in over
 * it and plays to its end. Both are aimed: the look's pitch and turn are added to the right arm and head, so both files key them.
 * <p>
 * A codex fx page plays the same layer, aim and transitions on its own figure ({@link #page()}): it ticks the layer once a
 * game tick and poses its player model as Player Animator poses a player's.
 */
public final class ChantPlayerAnimations {
    private static final ResourceLocation LAYER = new ResourceLocation(EidolonUnchained.MOD_ID, "chant");
    /** Raise into the chant pose (the chant's "raise 3"), cross into the cast (both files start on the chant pose), drop out. */
    private static final int FADE_IN = 3, FADE_TO_CAST = 1, FADE_OUT = 6;
    /** What each player's layer plays now. */
    private static final Map<Integer, Track> TRACKS = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    /** A layer's current animation id and whether it is a cast animation (plays to its end instead of fading out). */
    private static final class Track {
        String current = "";
        boolean cast;
    }

    private ChantPlayerAnimations() {
    }

    public static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1000, ChantPlayerAnimations::layer);
    }

    private static IAnimation layer(AbstractClientPlayer player) {
        return layer(() -> {
            float pt = Minecraft.getInstance().getFrameTime();
            float pitch = Mth.lerp(pt, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
            float yaw = Mth.wrapDegrees(Mth.rotLerp(pt, player.yHeadRotO, player.yHeadRot) - Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
            return new float[]{pitch, yaw};
        });
    }

    /** The chant layer aimed by {@code aim} (look pitch and head-to-body turn, radians) on the right arm and head. */
    private static ModifierLayer<IAnimation> layer(Supplier<float[]> aim) {
        var adjust = new AdjustmentModifier(part -> {
            if (!part.equals("rightArm") && !part.equals("head")) return Optional.empty();
            float[] a = aim.get();
            return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(a[0], a[1], 0), Vec3f.ZERO));
        });
        return new ModifierLayer<>(null, adjust);
    }

    /** The synced animation for {@code entityId} ("" = the chant stopped showing). */
    public static void play(int entityId, String anim, boolean cast) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(entityId) instanceof AbstractClientPlayer player)) return;
        @SuppressWarnings("unchecked")
        var layer = (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER);
        if (layer == null) return;
        if (play(layer, TRACKS.computeIfAbsent(entityId, k -> new Track()), anim, cast) && cast)
            EidolonUnchained.LOGGER.info("[chant anim] {} casts: {} on layer {}, active {}", player.getName().getString(), anim, LAYER, layer.isActive());
    }

    /** One synced animation on a layer: the chant fades in or out, the cast crosses over it and plays to its end. True when it changed. */
    private static boolean play(ModifierLayer<IAnimation> layer, Track track, String anim, boolean cast) {
        if (anim.equals(track.current) && layer.isActive()) return false;
        if (anim.isEmpty()) {
            // a looping chant animation fades out; a cast animation plays to its own end
            if (!track.cast && layer.getAnimation() != null) layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT, Ease.INOUTSINE), null);
            track.current = "";
            return true;
        }
        var data = PlayerAnimationRegistry.getAnimation(new ResourceLocation(anim));
        if (data == null) {
            if (WARNED.add(anim)) EidolonUnchained.LOGGER.warn("chant animation {}: no Player Animator animation by that id (assets/<ns>/player_animation/*.json)", anim);
            return false;
        }
        var next = new KeyframeAnimationPlayer(data)
                .setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL)
                .setFirstPersonConfiguration(new FirstPersonConfiguration(true, false, true, false));
        boolean fromNothing = layer.getAnimation() == null || !layer.isActive();
        track.cast = cast;
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fromNothing ? FADE_IN : FADE_TO_CAST, Ease.INOUTSINE), next);
        track.current = anim;
        return true;
    }

    public static void clear() {
        TRACKS.clear();
    }

    // ---------------------------------------------------------------- a codex page's figure

    /** A page figure's layer (looking level ahead: no aim), its track and the applier that reads it. */
    private record Page(ModifierLayer<IAnimation> layer, Track track, AnimationApplier applier) {
    }

    /** A new page figure's animation state (Object: callers need not load Player Animator classes). */
    public static Object page() {
        var layer = layer(() -> new float[]{0, 0});
        return new Page(layer, new Track(), new AnimationApplier(layer));
    }

    /**
     * Plays any registered animation once on a throwaway page layer, so Player Animator's player and fade classes load
     * now (world join) and not on the render thread on the first cast (a class load there is a long frame).
     */
    public static void warm() {
        var any = PlayerAnimationRegistry.getAnimations().keySet().stream().findFirst();
        if (any.isEmpty()) return;
        var page = page();
        pagePlay(page, any.get().toString(), false);
        pagePlay(page, any.get().toString(), true);
        var part = new net.minecraft.client.model.geom.ModelPart(java.util.List.of(), Map.of());
        for (int i = 0; i < 3; i++) {
            pageTick(page);
            var a = ((Page) page).applier();
            a.setTickDelta(0.5f);
            if (a.isActive()) a.updatePart("rightArm", part);
        }
    }

    /** A synced animation on the page figure, as {@link #play(int, String, boolean)} for a player. */
    public static void pagePlay(Object page, String anim, boolean cast) {
        var p = (Page) page;
        play(p.layer(), p.track(), anim, cast);
    }

    /** One game tick of the page figure's layer (Player Animator ticks a player's layers on its client tick). */
    public static void pageTick(Object page) {
        ((Page) page).layer().tick();
    }

    /**
     * Poses {@code model} (reset to its rest pose first) as Player Animator poses a player's model at partial tick
     * {@code pt}: the head, arms, legs and torso from the layer, hat, sleeves, jacket and trousers following, and the
     * whole-body ("body") transform on {@code pose}, which must be inside the renderer's turn and before its flip.
     */
    public static void pagePose(Object page, PlayerModel<?> model, float pt, PoseStack pose) {
        var a = ((Page) page).applier();
        a.setTickDelta(pt);
        if (!a.isActive()) return;
        a.updatePart("head", model.head);
        a.updatePart("leftArm", model.leftArm);
        a.updatePart("rightArm", model.rightArm);
        a.updatePart("leftLeg", model.leftLeg);
        a.updatePart("rightLeg", model.rightLeg);
        a.updatePart("torso", model.body);
        model.hat.copyFrom(model.head);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
        model.jacket.copyFrom(model.body);
        // PlayerRendererMixin.applyBodyTransforms
        var p = a.get3DTransform("body", TransformType.POSITION, Vec3f.ZERO);
        pose.translate(p.getX(), p.getY() + 0.7, p.getZ());
        var r = a.get3DTransform("body", TransformType.ROTATION, Vec3f.ZERO);
        pose.mulPose(Axis.ZP.rotation(r.getZ()));
        pose.mulPose(Axis.YP.rotation(r.getY()));
        pose.mulPose(Axis.XP.rotation(r.getX()));
        pose.translate(0, -0.7, 0);
    }
}
