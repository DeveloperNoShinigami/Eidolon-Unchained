package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.effigy.EffigyGeo;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyBlock;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyTile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws a scripted effigy that has {@code .geoModel(...)}. Stone while dormant: {@code <name>_geo_dormant.png} when that
 * file exists, no glow. Active or talking: {@code <name>_geo.png}, and the parts in {@code <name>_geo_glowmask.png} glow
 * (when that file exists). While talking, wisps rise from the model's {@code halo} locator ({@link AvatarParticlesClient#effigy}).
 */
public class EffigyGeoRenderer extends GeoBlockRenderer<ScriptedEffigyTile> {
    public EffigyGeoRenderer(ResourceLocation id) {
        this(id, exists(EffigyGeo.dormantTexture(id)));
    }

    private EffigyGeoRenderer(ResourceLocation id, boolean hasDormantTexture) {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(ScriptedEffigyTile tile) {
                return EffigyGeo.geo(id);
            }

            @Override
            public ResourceLocation getTextureResource(ScriptedEffigyTile tile) {
                return hasDormantTexture && tile.presence() == ScriptedEffigyTile.Presence.DORMANT ? EffigyGeo.dormantTexture(id) : EffigyGeo.texture(id);
            }

            @Override
            public ResourceLocation getAnimationResource(ScriptedEffigyTile tile) {
                return EffigyGeo.animations(id);
            }
        });
        if (exists(EffigyGeo.glowmask(id))) {
            addRenderLayer(new AutoGlowingGeoLayer<>(this) {
                @Override
                public void render(PoseStack pose, ScriptedEffigyTile tile, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                                   VertexConsumer buffer, float partialTick, int light, int overlay) {
                    if (tile.presence() != ScriptedEffigyTile.Presence.DORMANT) super.render(pose, tile, model, type, buffers, buffer, partialTick, light, overlay);
                }
            });
        }
    }

    private static boolean exists(ResourceLocation file) {
        return Minecraft.getInstance().getResourceManager().getResource(file).isPresent();
    }

    @Override
    public void postRender(PoseStack pose, ScriptedEffigyTile tile, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender,
                           float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        super.postRender(pose, tile, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        if (!isReRender) AvatarParticlesClient.effigy(tile, model, getFacing(tile));
    }
    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        @SuppressWarnings("unchecked")
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            for (var block : ScriptedEffigyBlock.ALL) {
                if (block.geoModel == null) continue;
                var type = (BlockEntityType<ScriptedEffigyTile>) block.type();
                // a missing .geo.json would make GeckoLib throw on every frame and crash the client: draw nothing instead
                BlockEntityRendererProvider<ScriptedEffigyTile> provider = ctx -> {
                    if (Minecraft.getInstance().getResourceManager().getResource(EffigyGeo.geo(block.geoModel)).isPresent()) return new EffigyGeoRenderer(block.geoModel);
                    EidolonUnchained.LOGGER.warn("effigy '{}': no model at {}; it is drawn without one", block.geoModel, EffigyGeo.geo(block.geoModel));
                    return (tile, partialTick, pose, buffers, light, overlay) -> {};
                };
                event.registerBlockEntityRenderer(type, provider);
            }
        }
    }
}
