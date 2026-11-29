package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.effigy.EffigyGeo;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyBlock;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyTile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Draws a scripted effigy that has {@code .geoModel(...)}. Parts in {@code <name>_geo_glowmask.png} glow when that file exists. */
public class EffigyGeoRenderer extends GeoBlockRenderer<ScriptedEffigyTile> {
    public EffigyGeoRenderer(ResourceLocation id) {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(ScriptedEffigyTile tile) {
                return EffigyGeo.geo(id);
            }

            @Override
            public ResourceLocation getTextureResource(ScriptedEffigyTile tile) {
                return EffigyGeo.texture(id);
            }

            @Override
            public ResourceLocation getAnimationResource(ScriptedEffigyTile tile) {
                return EffigyGeo.animations(id);
            }
        });
        if (Minecraft.getInstance().getResourceManager().getResource(EffigyGeo.glowmask(id)).isPresent()) {
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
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
