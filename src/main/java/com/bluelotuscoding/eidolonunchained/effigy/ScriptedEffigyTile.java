package com.bluelotuscoding.eidolonunchained.effigy;

import elucent.eidolon.common.tile.EffigyTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Eidolon's effigy tile, so prayers, sacrifices and incense find it ({@code getTilesWithinAABB(EffigyTileEntity.class)}).
 * Eidolon's own tile type only lists its two blocks, so every scripted effigy has a type of its own (the block's id);
 * the tile reports it and a saved effigy loads back as this class. GeckoLib animates it when the block has a
 * {@code .geoModel}.
 */
public class ScriptedEffigyTile extends EffigyTileEntity implements GeoBlockEntity {
    private final BlockEntityType<?> type;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ScriptedEffigyTile(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(pos, state);
        this.type = type;
    }

    @Override
    public BlockEntityType<?> getType() {
        return type != null ? type : super.getType();     // null while the super constructor runs
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (!(getBlockState().getBlock() instanceof ScriptedEffigyBlock block) || block.geoModel == null) return;
        var id = block.geoModel;
        String clip = EffigyGeo.idleClip(id);
        var idle = RawAnimation.begin().thenLoop(clip);
        controllers.add(new AnimationController<>(this, "idle", 0, state -> {
            // the idle clip is optional: no animation file, or no such clip, leaves the model still
            var animations = GeckoLibCache.getBakedAnimations().get(EffigyGeo.animations(id));
            if (animations == null || animations.getAnimation(clip) == null) return PlayState.STOP;
            return state.setAndContinue(idle);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1);        // a model may be taller than its block
    }
}
