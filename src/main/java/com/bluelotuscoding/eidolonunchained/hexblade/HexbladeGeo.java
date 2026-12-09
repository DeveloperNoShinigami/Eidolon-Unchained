package com.bluelotuscoding.eidolonunchained.hexblade;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.keyframe.event.data.ParticleKeyframeData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * The optional GeckoLib look of a scripted hexblade ({@code .geoModel('ns:name')}). The files, all under the item's
 * resource pack namespace {@code ns}:
 * <ul>
 *   <li>{@code geo/item/<name>.geo.json} and {@code animations/item/<name>.animation.json} with the clips
 *       {@code animation.<name>.awaken|awakened|sleep|dormant};</li>
 *   <li>{@code textures/item/<name>_geo.png}, plus {@code <name>_geo_glowmask.png} when parts glow;</li>
 *   <li>{@code models/item/<name>_geo.json}: the hand/world display transforms ({@code parent: builtin/entity}).</li>
 * </ul>
 * The model is drawn in every view, GUI slots included ({@code gui} in the display transforms; {@code gui_light: front}).
 */
public final class HexbladeGeo {
    private HexbladeGeo() {
    }

    /**
     * Receives the particle keyframes ({@code particle_effects}: effect + locator) of the clip being played. GeckoLib fires
     * them while the client renderer animates a stack, so the renderer sets this and spawns them at the locator.
     */
    public static Consumer<ParticleKeyframeData> particleSink = data -> {
    };

    private static boolean hasClips(ResourceLocation animations, String clip) {
        var baked = GeckoLibCache.getBakedAnimations().get(animations);
        if (baked == null) return false;
        ArrayList<String> missing = null;
        for (var state : new String[]{"dormant", "awaken", "awakened", "sleep"}) {
            if (baked.getAnimation(clip + state) == null) (missing == null ? missing = new ArrayList<>() : missing).add(clip + state);
        }
        if (missing == null) return true;
        if (missing.size() < 4 && WARNED.add(animations))       // none of the four: a model without an awakening state, on purpose
            EidolonUnchained.LOGGER.warn("{} has some but not all of the awakening clips; no awakening state plays until it has dormant, awaken, awakened and sleep. Missing: {}", animations, missing);
        return false;
    }

    private static final Set<ResourceLocation> WARNED = new HashSet<>();   // animation files already reported (render thread)

    public static ResourceLocation geo(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "geo/item/" + id.getPath() + ".geo.json");
    }

    public static ResourceLocation animations(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "animations/item/" + id.getPath() + ".animation.json");
    }

    public static ResourceLocation texture(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/item/" + id.getPath() + "_geo.png");
    }

    public static ResourceLocation glowmask(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/item/" + id.getPath() + "_geo_glowmask.png");
    }

    /** The item model that carries the display transforms (models/item/<name>_geo.json). */
    public static ResourceLocation displayModel(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "item/" + id.getPath() + "_geo");
    }

    /**
     * One controller per stack (GeckoLib keeps a manager per stack id), driven by the awakened flag of the stack being
     * rendered: dormant→awakened plays {@code awaken} then loops {@code awakened}; awakened→dormant plays {@code sleep}
     * then loops {@code dormant}. The first time a stack is seen it starts in its loop, so an already awakened blade
     * does not replay the transformation when it comes into view.
     */
    public static AnimationController<HexbladeItem> controller(HexbladeItem item, ResourceLocation id) {
        return controller(item, animations(id), id.getPath().substring(id.getPath().lastIndexOf('/') + 1), (stack, holder) -> HexbladeItem.isAwakened(stack));
    }

    /**
     * The same state machine for any GeckoLib item (a hex suit piece reads its own awakened flag). A model without all four
     * clips ({@code dormant}, {@code awaken}, {@code awakened}, {@code sleep}) has no awakening state: nothing plays.
     */
    public static <T extends GeoAnimatable> AnimationController<T> controller(T item, ResourceLocation animations, String name, BiPredicate<ItemStack, Entity> isAwake) {
        String clip = "animation." + name + ".";
        // The transformation holds its last frame, then this switches to the loop itself. GeckoLib's own queue
        // (thenPlay(..).thenLoop(..)) blends into the queued loop from a stale pose snapshot, the pose from before the
        // transformation: the blade vanished for a frame and grew again at the end of the awaken. A switch made here takes
        // a fresh snapshot, so the blend starts from the held last frame (the loop's own pose) and nothing moves.
        RawAnimation awaken = RawAnimation.begin().thenPlayAndHold(clip + "awaken");
        RawAnimation sleep = RawAnimation.begin().thenPlayAndHold(clip + "sleep");
        RawAnimation awakened = RawAnimation.begin().thenLoop(clip + "awakened");
        RawAnimation dormant = RawAnimation.begin().thenLoop(clip + "dormant");
        Boolean[] last = {null};
        boolean[] moving = {false};   // playing a transformation (awaken or sleep), not yet in its loop
        return new AnimationController<>(item, "awakening", 3, state -> {
            if (!hasClips(animations, clip)) return PlayState.STOP;
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            boolean awake = stack != null && isAwake.test(stack, state.getData(DataTickets.ENTITY));    // the holder is null where the renderer gives none
            if (last[0] != null && awake != last[0]) moving[0] = true;   // first seen: straight into its loop
            last[0] = awake;
            var c = state.getController();
            if (moving[0] && c.getAnimationState() == AnimationController.State.PAUSED && c.getCurrentRawAnimation() == (awake ? awaken : sleep))
                moving[0] = false;   // held on its last frame: on into the loop
            return state.setAndContinue(moving[0] ? (awake ? awaken : sleep) : (awake ? awakened : dormant));
        }).setParticleKeyframeHandler(event -> particleSink.accept(event.getKeyframeData()));
    }
}
