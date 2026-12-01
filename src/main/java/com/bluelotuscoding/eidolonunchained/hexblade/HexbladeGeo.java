package com.bluelotuscoding.eidolonunchained.hexblade;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.keyframe.event.data.ParticleKeyframeData;

import java.util.function.Consumer;
import java.util.function.Predicate;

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
        for (var state : new String[]{"dormant", "awaken", "awakened", "sleep"}) if (baked.getAnimation(clip + state) == null) return false;
        return true;
    }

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
        return controller(item, animations(id), id.getPath().substring(id.getPath().lastIndexOf('/') + 1), HexbladeItem::isAwakened);
    }

    /**
     * The same state machine for any GeckoLib item (a hex suit piece reads its own awakened flag). A model without all four
     * clips ({@code dormant}, {@code awaken}, {@code awakened}, {@code sleep}) has no awakening state: nothing plays.
     */
    public static <T extends GeoAnimatable> AnimationController<T> controller(T item, ResourceLocation animations, String name, Predicate<ItemStack> isAwake) {
        String clip = "animation." + name + ".";
        RawAnimation awaken = RawAnimation.begin().thenPlay(clip + "awaken").thenLoop(clip + "awakened");
        RawAnimation sleep = RawAnimation.begin().thenPlay(clip + "sleep").thenLoop(clip + "dormant");
        RawAnimation awakened = RawAnimation.begin().thenLoop(clip + "awakened");
        RawAnimation dormant = RawAnimation.begin().thenLoop(clip + "dormant");
        Boolean[] first = {null};
        boolean[] changed = {false};
        return new AnimationController<>(item, "awakening", 3, state -> {
            if (!hasClips(animations, clip)) return PlayState.STOP;
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            boolean awake = stack != null && isAwake.test(stack);
            if (first[0] == null) first[0] = awake;
            else if (awake != first[0]) changed[0] = true;
            return state.setAndContinue(changed[0] ? (awake ? awaken : sleep) : (awake ? awakened : dormant));
        }).setParticleKeyframeHandler(event -> particleSink.accept(event.getKeyframeData()));
    }
}
