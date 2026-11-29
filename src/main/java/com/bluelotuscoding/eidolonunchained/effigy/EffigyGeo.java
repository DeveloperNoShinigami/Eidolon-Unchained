package com.bluelotuscoding.eidolonunchained.effigy;

import net.minecraft.resources.ResourceLocation;

/**
 * The optional GeckoLib look of a scripted effigy ({@code .geoModel('ns:name')}). The files, all in the pack namespace
 * {@code ns}, follow the hexblade layout with {@code block} in place of {@code item}:
 * <ul>
 *   <li>{@code geo/block/<name>.geo.json} and {@code animations/block/<name>.animation.json}; the clip
 *       {@code animation.<name>.idle}, when present, loops;</li>
 *   <li>{@code textures/block/<name>_geo.png}, plus {@code <name>_geo_glowmask.png} when parts glow.</li>
 * </ul>
 * The model faces north and turns with the block's {@code facing}.
 */
public final class EffigyGeo {
    private EffigyGeo() {
    }

    public static ResourceLocation geo(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "geo/block/" + id.getPath() + ".geo.json");
    }

    public static ResourceLocation animations(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "animations/block/" + id.getPath() + ".animation.json");
    }

    public static ResourceLocation texture(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/block/" + id.getPath() + "_geo.png");
    }

    public static ResourceLocation glowmask(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/block/" + id.getPath() + "_geo_glowmask.png");
    }

    public static String idleClip(ResourceLocation id) {
        return "animation." + id.getPath().substring(id.getPath().lastIndexOf('/') + 1) + ".idle";
    }
}
