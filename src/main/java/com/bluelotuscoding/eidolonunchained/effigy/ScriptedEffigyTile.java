package com.bluelotuscoding.eidolonunchained.effigy;

import com.bluelotuscoding.eidolonunchained.dialogue.Dialogue;
import elucent.eidolon.common.tile.EffigyTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Eidolon's effigy tile, so prayers, sacrifices and incense find it ({@code getTilesWithinAABB(EffigyTileEntity.class)}).
 * Eidolon's own tile type only lists its two blocks, so every scripted effigy has a type of its own (the block's id);
 * the tile reports it and a saved effigy loads back as this class. GeckoLib animates it when the block has a
 * {@code .geoModel}.
 * <p>
 * Presence: stone ({@link Presence#DORMANT}) until the god is prayed to or speaks here ({@link Effigies#attend}), then
 * {@link Presence#ACTIVE} while that player's conversation is open and for a short tail after, {@link Presence#TALKING}
 * while lines are delivered. The server decides it; viewers get it in the update tag (not saved: a loaded effigy is stone).
 */
public class ScriptedEffigyTile extends EffigyTileEntity implements GeoBlockEntity {
    public enum Presence {
        DORMANT, ACTIVE, TALKING;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Presence of(String key) {
            for (var p : values()) if (p.key().equals(key)) return p;
            return DORMANT;
        }
    }

    /** How long an effigy stays lit after the conversation closed or the last line was typed. */
    public static final int TAIL_TICKS = 60;
    private static final String PRESENCE = "presence";

    private final BlockEntityType<?> type;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Presence presence = Presence.DORMANT;
    /** What one attended player hears: the god, and until when its lines are being typed to them. */
    private record Listener(ResourceLocation god, long talkUntil) {
    }

    private final Map<UUID, Listener> listeners = new HashMap<>();     // everyone this effigy is attending now
    private long litUntil;
    private long wokeAt;                                    // game time of the last wake (synced: a client loading an old wake does not puff)
    private boolean burst;                                  // client: it just woke, the renderer puffs once
    private static final int FRESH_WAKE_TICKS = 40;                // a lagging server puts the client clock ahead of the wake
    private static final String WOKE = "woke";

    public ScriptedEffigyTile(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(pos, state);
        this.type = type;
    }

    @Override
    public BlockEntityType<?> getType() {
        return type != null ? type : super.getType();     // null while the super constructor runs
    }

    public Presence presence() {
        return presence;
    }

    /** Client: true once after the effigy woke from stone just now (the renderer's activation puff); not for a wake that happened before this client loaded it. */
    public boolean takeBurst() {
        boolean b = burst && level != null && level.getGameTime() - wokeAt <= FRESH_WAKE_TICKS;
        burst = false;
        return b;
    }

    /**
     * Server: this player prays to {@code god} here ({@code talkTicks} 0) or the god speaks to them (the lines take {@code talkTicks}
     * to type). Every attended player counts, each with their own god and line: it talks while any line is being typed and stays lit while any is in a conversation with their god.
     */
    public void attend(ServerPlayer player, ResourceLocation god, int talkTicks) {
        long now = level.getGameTime();
        var before = listeners.get(player.getUUID());
        listeners.put(player.getUUID(), new Listener(god, talkTicks > 0 ? now + talkTicks : before != null ? before.talkUntil : 0));
        litUntil = Math.max(litUntil, now + talkTicks + TAIL_TICKS);
        refresh(now);
    }

    /** Server, every tick (the block's ticker): talking ends, then the conversation and its tail. */
    public void serverTick() {
        if (presence != Presence.DORMANT) refresh(level.getGameTime());
    }

    private void refresh(long now) {
        boolean talking = false;
        for (var it = listeners.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var talker = level.getServer().getPlayerList().getPlayer(e.getKey());
            if (talker == null) { it.remove(); continue; }
            if (e.getValue().god.equals(Dialogue.speaker(talker))) litUntil = Math.max(litUntil, now + TAIL_TICKS);   // each player counts with their own god
            if (now < e.getValue().talkUntil) talking = true;
        }
        var next = talking ? Presence.TALKING : now < litUntil ? Presence.ACTIVE : Presence.DORMANT;
        if (next == presence) return;
        var was = presence;
        presence = next;
        if (was == Presence.DORMANT) wokeAt = now;
        if (next == Presence.DORMANT) listeners.clear();
        if (was == Presence.DORMANT && getBlockState().getBlock() instanceof ScriptedEffigyBlock block && block.activateSound != null)
            level.playSound(null, worldPosition, SoundEvent.createVariableRangeEvent(block.activateSound), SoundSource.BLOCKS, 0.6f, 1f);
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag() {
        var tag = super.getUpdateTag();
        tag.putString(PRESENCE, presence.key());
        tag.putLong(WOKE, wokeAt);
        return tag;
    }

    @Override
    public void load(@NotNull CompoundTag tag) {
        super.load(tag);
        if (!tag.contains(PRESENCE)) return;                // a saved tag (or Eidolon's own sync): the presence is not stored
        var next = Presence.of(tag.getString(PRESENCE));
        if (presence == Presence.DORMANT && next != Presence.DORMANT) burst = true;
        presence = next;
        wokeAt = tag.getLong(WOKE);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (!(getBlockState().getBlock() instanceof ScriptedEffigyBlock block) || block.geoModel == null) return;
        var id = block.geoModel;
        controllers.add(new AnimationController<>(this, "presence", 5, state -> {
            // every clip is optional: no animation file, or no such clip, leaves the model still
            var animations = GeckoLibCache.getBakedAnimations().get(EffigyGeo.animations(id));
            if (animations == null) return PlayState.STOP;
            String clip = EffigyGeo.clip(id, switch (presence) {
                case DORMANT -> "dormant";
                case ACTIVE -> "idle";
                case TALKING -> animations.getAnimation(EffigyGeo.clip(id, "talk")) != null ? "talk" : "idle";
            });
            if (animations.getAnimation(clip) == null) return PlayState.STOP;
            return state.setAndContinue(RawAnimation.begin().thenLoop(clip));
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
