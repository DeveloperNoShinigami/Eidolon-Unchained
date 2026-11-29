package com.bluelotuscoding.eidolonunchained.seer;

import com.bluelotuscoding.eidolonunchained.task.Tasks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The Seer: a wandering trader with scripted trades (EidolonUnchainedEvents.seer, e.trade), his own quiet goals (no
 * potions, no milk), a lantern that lights the night, and a list of the prophecies he gave that are still unfulfilled;
 * while any remain he does not leave. Several players can each hold one of his prophecies.
 */
public class SeerEntity extends WanderingTrader implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.seer_eidolon.idle"),
            WALK = RawAnimation.begin().thenLoop("animation.seer_eidolon.walk"),
            TALK = RawAnimation.begin().thenLoop("animation.seer_eidolon.talk"),
            FORESEE = RawAnimation.begin().thenPlay("animation.seer_eidolon.foresee");
    /** While a prophecy he gave is open he stays at least this long. */
    private static final int HOLD_TICKS = 1200;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private record Pending(UUID player, ResourceLocation prophecy) {
    }

    /** Trading is known on the server only; the client's talk clip reads this. */
    private static final EntityDataAccessor<Boolean> TALKING = SynchedEntityData.defineId(SeerEntity.class, EntityDataSerializers.BOOLEAN);

    private final List<Pending> pending = new ArrayList<>();
    private @Nullable BlockPos light;
    private boolean lightInCaveAir, offlineChecked;

    public SeerEntity(EntityType<? extends WanderingTrader> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(TALKING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
        goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
        goalSelector.addGoal(2, new PanicGoal(this, 0.5));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.35));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.35));
        goalSelector.addGoal(9, new InteractGoal(this, Player.class, 3, 1));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Mob.class, 8));
    }

    @Override
    protected void updateTrades() {
        if (level().isClientSide) return;
        var offers = getOffers();
        for (var t : Seers.TRADES) offers.add(new MerchantOffer(t.cost().copy(), t.cost2().copy(), t.result().copy(), t.uses(), 1, 0.05f));
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && isAlive() && !isTrading() && player instanceof ServerPlayer sp && Seers.interact(this, sp))
            return InteractionResult.SUCCESS;
        return super.mobInteract(player, hand);
    }

    // ---- the prophecies he waits for ----

    public void addPending(UUID player, ResourceLocation prophecy) {
        var p = new Pending(player, prophecy);
        if (!pending.contains(p)) pending.add(p);
    }

    public void removePending(UUID player, ResourceLocation prophecy) {
        pending.remove(new Pending(player, prophecy));
    }

    public boolean waitsFor(UUID player, ResourceLocation prophecy) {
        return pending.contains(new Pending(player, prophecy));
    }

    public boolean hasPending() {
        return !pending.isEmpty();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (tickCount % 100 == 0 && !pending.isEmpty() && level().getServer() != null) {
            // a prophecy that ended elsewhere (reset, burnt, given up while he was unloaded) or is another Seer's no
            // longer keeps him; an offline player's saved record is read once per load (it cannot change while offline)
            var server = level().getServer();
            boolean readOffline = !offlineChecked;
            offlineChecked = true;
            pending.removeIf(p -> {
                var player = server.getPlayerList().getPlayer(p.player());
                if (player != null) return !Tasks.isActive(player, p.prophecy()) || Tasks.isDone(player, p.prophecy()) || !getUUID().equals(Tasks.seer(player, p.prophecy()));
                if (!readOffline) return false;
                var active = Tasks.offlineActive(server, p.player());
                if (active == null) return false;                           // unknown: keep waiting
                var rec = active.getCompound(p.prophecy().toString());
                return !active.contains(p.prophecy().toString()) || rec.getBoolean("done") || !rec.hasUUID("seer") || !getUUID().equals(rec.getUUID("seer"));
            });
        }
        if (tickCount % 10 == 0) entityData.set(TALKING, isTrading());
        if (!pending.isEmpty() && getDespawnDelay() > 0 && getDespawnDelay() < HOLD_TICKS) setDespawnDelay(HOLD_TICKS);
        if (tickCount % 20 == 0) Seers.driveOut(this);
        if (tickCount % 10 == 0) updateLight();
    }

    // ---- his lantern at night ----

    public static boolean isNight(Level level) {
        long t = level.getDayTime() % 24000;
        return !level.dimensionType().hasFixedTime() && t >= 13000 && t < 23000;
    }

    private void updateLight() {
        BlockPos target = isAlive() && isNight(level()) ? blockPosition().above() : null;
        if (Objects.equals(target, light)) return;
        clearLight();
        var there = target == null ? null : level().getBlockState(target);
        if (there != null && there.isAir()) {
            level().setBlock(target, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 12), 3);
            light = target;
            lightInCaveAir = there.is(Blocks.CAVE_AIR);
        }
    }

    /** Puts back what the light replaced: cave air or air, or water when water flowed into it meanwhile. */
    private void clearLight() {
        var s = light == null ? null : level().getBlockState(light);
        if (s != null && s.is(Blocks.LIGHT))
            level().setBlock(light, s.getValue(LightBlock.WATERLOGGED) ? Blocks.WATER.defaultBlockState() : (lightInCaveAir ? Blocks.CAVE_AIR : Blocks.AIR).defaultBlockState(), 3);
        light = null;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) clearLight();
        super.remove(reason);
    }

    /** Through a portal: the light stays behind (cleared), and the copy in the new dimension starts without one. */
    @Override
    public @Nullable net.minecraft.world.entity.Entity changeDimension(net.minecraft.server.level.ServerLevel destination, net.minecraftforge.common.util.ITeleporter teleporter) {
        clearLight();
        return super.changeDimension(destination, teleporter);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        if (!level().isClientSide) Seers.LOADED.add(this);
    }

    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (!level().isClientSide) Seers.LOADED.remove(this);
    }

    // ---- save ----

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        var list = new ListTag();
        for (var p : pending) {
            var c = new CompoundTag();
            c.putUUID("player", p.player());
            c.putString("prophecy", p.prophecy().toString());
            list.add(c);
        }
        tag.put("Prophecies", list);
        if (light != null) {
            tag.put("Light", NbtUtils.writeBlockPos(light));
            tag.putBoolean("LightInCaveAir", lightInCaveAir);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pending.clear();
        for (var el : tag.getList("Prophecies", Tag.TAG_COMPOUND)) {
            var c = (CompoundTag) el;
            var rl = ResourceLocation.tryParse(c.getString("prophecy"));
            if (c.hasUUID("player") && rl != null) pending.add(new Pending(c.getUUID("player"), rl));
        }
        light = tag.contains("Light") ? NbtUtils.readBlockPos(tag.getCompound("Light")) : null;
        lightInCaveAir = tag.getBoolean("LightInCaveAir");
    }

    // ---- GeckoLib ----

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (entityData.get(TALKING)) return state.setAndContinue(TALK);
            return state.setAndContinue(state.isMoving() ? WALK : IDLE);
        }).triggerableAnim("foresee", FORESEE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
