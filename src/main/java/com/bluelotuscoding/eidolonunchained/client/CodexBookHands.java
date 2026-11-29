package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.book.CodexBookItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.animatable.GeoItem;

/**
 * While the player's held codex book is open, both hands hold it open before them, pages to the reader and head (ribbon
 * end) away: in the middle of the screen in first person (laid out like vanilla's two-handed map), before the chest with
 * both arms forward in third person.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class CodexBookHands {
    private CodexBookHands() {}

    /** Both arms forward and in, hands at the open book's covers (third person). */
    public static final HumanoidModel.ArmPose READ = HumanoidModel.ArmPose.create("EIDOLONUNCHAINED_CODEX_READ", true, (model, entity, arm) -> {
        model.rightArm.xRot = model.leftArm.xRot = -0.95F;
        model.rightArm.yRot = -0.35F;
        model.leftArm.yRot = 0.35F;
        model.rightArm.zRot = model.leftArm.zRot = 0.0F;
    });

    /** The local player's main-hand book whose codex is on screen. */
    public static boolean reading(LivingEntity entity, ItemStack stack) {
        return entity == Minecraft.getInstance().player && stack == entity.getMainHandItem()
                && stack.getItem() instanceof CodexBookItem && GeoItem.getId(stack) == CodexBookItem.openStack;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        var book = player.getMainHandItem();
        if (!reading(player, book)) {
            // held closed: draw the arm too (vanilla hides it behind items), the book rests on its fist
            if (event.getHand() == InteractionHand.MAIN_HAND && book.getItem() instanceof CodexBookItem && !player.isInvisible()) {
                event.getPoseStack().pushPose();
                renderArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getEquipProgress(),
                        event.getSwingProgress(), player.getMainArm());
                event.getPoseStack().popPose();
            }
            return;
        }
        event.setCanceled(true);                        // the off hand is busy holding the book too
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        holdUp(event, mapTilt(event.getInterpolatedPitch()));
        // the open book (game x -5..21, y 0..2.5): centred, pages toward the reader, head up
        pose.translate(0.0F, -0.2F, 0.0F);              // down onto the hands, its lower corners in the fists
        pose.mulPose(Axis.XP.rotationDegrees(-25.0F));  // top leaning away, as a book is read
        pose.scale(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.translate(-8 / 16F, -1.25F / 16F, 0.0F);  // (renderItem's -0.5 and GeckoLib's +0.5 cancel out)
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, book, ItemDisplayContext.NONE, false, pose, buffers, light);
        pose.popPose();
    }

    /**
     * Vanilla's two-handed map hold: pushes the pose to the middle of the screen (tilt 1 = low and flat, 0 = up and facing
     * the camera) and draws both arms reaching in. The caller draws what is held at the origin, then pops the pose.
     */
    public static void holdUp(RenderHandEvent event, float tilt) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0.0F, 0.04F + event.getEquipProgress() * -1.2F + tilt * -0.5F, -0.72F);
        pose.mulPose(Axis.XP.rotationDegrees(tilt * -85.0F));
        if (player == null || player.isInvisible() || !(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        for (float side : new float[] {1.0F, -1.0F}) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90.0F + 92.0F));
            pose.mulPose(Axis.XP.rotationDegrees(45.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(side * -41.0F));
            pose.translate(side * 0.3F, -1.1F, 0.45F);
            if (side > 0) renderer.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
            else renderer.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), player);
            pose.popPose();
        }
    }

    /** Third person: the open book before the chest, between the hands (the in-hand copy is hidden, see CodexBookRenderer). */
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
        var player = event.getEntity();
        var book = player.getMainHandItem();
        if (!reading(player, book)) return;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot)));
        pose.translate(0.0F, player.isCrouching() ? 0.8F : 0.95F, -0.5F);   // forward is -z here
        pose.mulPose(Axis.XP.rotationDegrees(40.0F));     // head end raised, pages toward the face
        pose.scale(0.4F, 0.4F, 0.4F);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate(-8 / 16F, -1.25F / 16F, 0.0F);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(player, book, ItemDisplayContext.NONE, false, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    /** Vanilla's empty-hand first-person arm. */
    private static void renderArm(PoseStack pose, MultiBufferSource buffers, int light, float equip, float swing, HumanoidArm arm) {
        var mc = Minecraft.getInstance();
        float f = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float root = Mth.sqrt(swing);
        pose.translate(f * (-0.3F * Mth.sin(root * (float) Math.PI) + 0.64F), 0.4F * Mth.sin(root * ((float) Math.PI * 2F)) - 0.6F + equip * -0.6F,
                -0.4F * Mth.sin(swing * (float) Math.PI) - 0.72F);
        pose.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(f * Mth.sin(root * (float) Math.PI) * 70.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(f * Mth.sin(swing * swing * (float) Math.PI) * -20.0F));
        pose.translate(f * -1.0F, 3.6F, 3.5F);
        pose.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
        pose.mulPose(Axis.XP.rotationDegrees(200.0F));
        pose.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
        pose.translate(f * 5.6F, 0.0F, 0.0F);
        var renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player);
        if (arm == HumanoidArm.RIGHT) renderer.renderRightHand(pose, buffers, light, mc.player);
        else renderer.renderLeftHand(pose, buffers, light, mc.player);
    }

    /** Vanilla's map tilt: the held page leans toward the camera as the player looks down. */
    private static float mapTilt(float pitch) {
        float f = Mth.clamp(1.0F - pitch / 45.0F + 0.1F, 0.0F, 1.0F);
        return -Mth.cos(f * (float) Math.PI) * 0.5F + 0.5F;
    }
}
