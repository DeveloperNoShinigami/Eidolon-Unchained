package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.book.CodexBookItem;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeGeo;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** A codex book's GeckoLib model in every view; parts in {@code <name>_geo_glowmask.png} glow when that file exists. */
public class CodexBookRenderer extends GeoItemRenderer<CodexBookItem> {
    public CodexBookRenderer(ResourceLocation id) {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(CodexBookItem item) {
                return HexbladeGeo.geo(id);
            }

            @Override
            public ResourceLocation getTextureResource(CodexBookItem item) {
                return HexbladeGeo.texture(id);
            }

            @Override
            public ResourceLocation getAnimationResource(CodexBookItem item) {
                return HexbladeGeo.animations(id);
            }
        });
        if (Minecraft.getInstance().getResourceManager().getResource(HexbladeGeo.glowmask(id)).isPresent()) {
            addRenderLayer(new AutoGlowingGeoLayer<>(this));
        }
    }

    @Override
    public void renderByItem(net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, com.mojang.blaze3d.vertex.PoseStack pose,
                             net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        var player = Minecraft.getInstance().player;    // held open in third person: CodexBookHands draws it between the hands
        boolean thirdPersonHand = context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (!thirdPersonHand || player == null || !CodexBookHands.reading(player, stack)) {
            super.renderByItem(stack, context, pose, buffers, light, overlay);
        }
    }

    /** Inventory/hotbar icons animate apart from the same stack in hand, so the open book never shows in a slot. */
    @Override
    public long getInstanceId(CodexBookItem animatable) {
        long id = super.getInstanceId(animatable);
        return renderPerspective == ItemDisplayContext.GUI ? ~id : id;
    }
}
