package com.bluelotuscoding.eidolonunchained.hexsuit;

import net.minecraft.resources.ResourceLocation;

/**
 * The files of a hex suit's optional GeckoLib look ({@code .geoModel('ns:name')} on the focus), all under the pack's namespace
 * {@code ns}: {@code geo/armor/name.geo.json}, {@code animations/armor/name.animation.json} (clips
 * {@code animation.name.dormant|awaken|awakened|sleep}), {@code textures/armor/name.png} (+ {@code name_glowmask.png}), and
 * {@code name_spirit.png} (+ {@code name_spirit_glowmask.png}) shown instead while the suit is awakened.
 */
public final class HexSuitGeo {
    private HexSuitGeo() {
    }

    public static ResourceLocation geo(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "geo/armor/" + id.getPath() + ".geo.json");
    }

    public static ResourceLocation animations(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "animations/armor/" + id.getPath() + ".animation.json");
    }

    public static ResourceLocation texture(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/armor/" + id.getPath() + ".png");
    }

    public static ResourceLocation glowmask(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/armor/" + id.getPath() + "_glowmask.png");
    }

    public static ResourceLocation spiritTexture(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/armor/" + id.getPath() + "_spirit.png");
    }
}
