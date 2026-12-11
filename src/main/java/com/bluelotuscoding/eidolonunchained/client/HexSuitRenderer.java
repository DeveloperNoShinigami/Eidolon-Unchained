package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuitGeo;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuitPieceItem;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuits;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;

import java.io.IOException;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws one piece of a scripted hex suit with the suit's GeckoLib model ({@link HexSuitGeo}): GeckoLib shows only the bones of
 * the worn slot. Parts in {@code <name>_glowmask.png} glow. While the piece's awakened flag is set the texture is
 * {@code <name>_spirit.png} when the pack ships one (its glowmask follows the same naming). The bone {@code crest_gem} is drawn
 * full-bright in the deity's colour while the full set is worn.
 */
public class HexSuitRenderer extends GeoArmorRenderer<HexSuitPieceItem> {
    private static final String CREST = "crest_gem";
    private static final java.util.Set<ResourceLocation> WARNED = new java.util.HashSet<>();   // suits whose texture sizes were already checked (render thread)
    private final ResourceLocation texture;
    private final ResourceLocation spirit;     // null: the pack ships no spirit texture

    public HexSuitRenderer(ResourceLocation id) {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(HexSuitPieceItem item) {
                return HexSuitGeo.geo(id);
            }

            @Override
            public ResourceLocation getTextureResource(HexSuitPieceItem item) {
                return HexSuitGeo.texture(id);
            }

            @Override
            public ResourceLocation getAnimationResource(HexSuitPieceItem item) {
                return HexSuitGeo.animations(id);
            }
        });
        var resources = Minecraft.getInstance().getResourceManager();
        texture = HexSuitGeo.texture(id);
        spirit = resources.getResource(HexSuitGeo.spiritTexture(id)).isPresent() ? HexSuitGeo.spiritTexture(id) : null;
        if (spirit != null && WARNED.add(id)) {
            var main = size(resources, texture);
            var other = size(resources, spirit);
            if (main != null && other != null && main[0] * other[1] != other[0] * main[1])       // GeckoLib scales UVs to the declared size: only a different aspect ratio garbles
                EidolonUnchained.LOGGER.warn("Hex suit '{}': the spirit texture {} is {}x{} but the texture {} is {}x{}; both use the same UVs, so the spirit look will be garbled until they have the same aspect ratio",
                        id, spirit, other[0], other[1], texture, main[0], main[1]);
        }
        if (resources.getResource(HexSuitGeo.glowmask(id)).isPresent()) addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** For the tooltip: the piece is worn, in its slot, by the client player, and carries the spirit flag. */
    public static boolean wornByLocalPlayer(net.minecraft.world.item.ItemStack stack) {
        return HexSuits.awakenedWorn(stack, Minecraft.getInstance().player);
    }

    /** {width, height} of a PNG resource, or null when it cannot be read. */
    private static int[] size(ResourceManager resources, ResourceLocation png) {
        try (var in = resources.getResourceOrThrow(png).open(); var image = NativeImage.read(in)) {
            return new int[]{image.getWidth(), image.getHeight()};
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(HexSuitPieceItem item) {
        return spirit != null && currentStack != null && HexSuits.awakenedWorn(currentStack, currentEntity) ? spirit : texture;
    }

    @Override
    public void renderRecursively(PoseStack poseStack, HexSuitPieceItem animatable, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        if (CREST.equals(bone.getName()) && currentEntity instanceof LivingEntity wearer) {
            var suit = HexSuits.worn(wearer);
            if (suit != null) {
                var c = EnergyColors.of(suit.deity(), null);
                float max = Math.max(0.01f, Math.max(c.coreR(), Math.max(c.coreG(), c.coreB())));   // the deity's hue at full strength
                super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick, LightTexture.FULL_BRIGHT, packedOverlay,
                        red * c.coreR() / max, green * c.coreG() / max, blue * c.coreB() / max, alpha);
                return;
            }
            if (isReRender) return;     // not a full set: the glowmask pass must not light the gem (it glows only in the god's colour)
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
