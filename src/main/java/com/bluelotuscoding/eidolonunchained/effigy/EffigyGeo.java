package com.bluelotuscoding.eidolonunchained.effigy;

import net.minecraft.resources.ResourceLocation;

/**
 * The optional GeckoLib look of a scripted effigy ({@code .geoModel('ns:name')}). The files, all in the pack namespace
 * {@code ns}, follow the hexblade layout with {@code block} in place of {@code item}:
 * <ul>
 *   <li>{@code geo/block/<name>.geo.json}; a locator {@code halo} (on any bone) is where the wisps rise while the god speaks;</li>
 *   <li>{@code animations/block/<name>.animation.json} with the clips {@code animation.<name>.dormant} (stone, optional),
 *       {@code .idle} (active, loops) and {@code .talk} (while the god speaks; falls back to idle). Every clip is optional;</li>
 *   <li>{@code textures/block/<name>_geo.png}; {@code <name>_geo_dormant.png} replaces it while dormant (optional);
 *       {@code <name>_geo_glowmask.png} marks the parts that glow, and glows only while the effigy is active or talking.</li>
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

    public static ResourceLocation dormantTexture(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/block/" + id.getPath() + "_geo_dormant.png");
    }

    public static ResourceLocation glowmask(ResourceLocation id) {
        return new ResourceLocation(id.getNamespace(), "textures/block/" + id.getPath() + "_geo_glowmask.png");
    }

    /** {@code animation.<name>.<state>}: state is {@code dormant}, {@code idle} or {@code talk}. */
    public static String clip(ResourceLocation id, String state) {
        return "animation." + id.getPath().substring(id.getPath().lastIndexOf('/') + 1) + "." + state;
    }
}
