package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.network.AvatarCuePacket;
import net.minecraft.client.Minecraft;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * Plays a cued clip once on a god's avatar entity: a controller of our own that is idle until triggered, so the avatar's
 * own controllers (its idle) are never replaced. Every cue plays once even if the clip is authored as a loop (the studio's speak clips are). A model without the clip plays nothing.
 */
public final class AvatarCueClient {
    private AvatarCueClient() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void play(AvatarCuePacket p) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var entity = mc.level.getEntity(p.entityId());
        if (!(entity instanceof GeoAnimatable geo) || !(mc.getEntityRenderDispatcher().getRenderer(entity) instanceof GeoRenderer renderer)) return;
        var clips = GeckoLibCache.getBakedAnimations().get(renderer.getGeoModel().getAnimationResource(geo));
        var clip = AnimatedEntityPage.clip(clips, p.clip());
        if (clip == null && p.clip().equals("talk")) clip = AnimatedEntityPage.clip(clips, "speak");      // the studio's god models name it speak
        if (clip == null) return;
        var manager = geo.getAnimatableInstanceCache().getManagerForId(entity.getId());
        var name = "eu_cue_" + p.clip();
        if (!manager.getAnimationControllers().containsKey(name))
            manager.addController(new AnimationController(geo, name, 0, state -> PlayState.STOP).triggerableAnim("cue", RawAnimation.begin().then(clip, Animation.LoopType.PLAY_ONCE)));
        manager.tryTriggerAnimation(name, "cue");
    }
}
