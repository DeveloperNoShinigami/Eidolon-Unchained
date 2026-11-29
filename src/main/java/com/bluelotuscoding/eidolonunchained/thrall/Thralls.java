package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.world.WorldEvents;
import elucent.eidolon.Eidolon;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.common.entity.ai.FollowOwnerGoal;
import elucent.eidolon.common.entity.ai.ThrallTargetGoal;
import elucent.eidolon.common.ritual.SummonRitual;
import elucent.eidolon.common.spell.StaticSpell;
import elucent.eidolon.common.tile.BrazierTileEntity;
import elucent.eidolon.common.spell.ThrallSpell;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;


/**
 * {@code EidolonUnchained.enthrall(owner, target)}: Eidolon's thrall bond ({@code EntityUtil.enthrall}) for any living
 * mob. Eidolon gives the follow/defend goals only to undead and {@code #eidolon:enthrall_whitelist} mobs when they join a
 * level; EU gives them to any other pathfinding mob it enthralls and marks it, so they come back after a reload.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class Thralls {
    private static final String GOALS = EidolonUnchained.MOD_ID + ":thrall_goals";

    private Thralls() {}

    /**
     * Enthralls {@code target} to {@code owner}; false for players, the owner itself or a dead target, and for a god's follower
     * when the owner is below that god's {@code .enthrallAt} reputation (they are told why).
     */
    public static boolean enthrall(LivingEntity owner, LivingEntity target) {
        if (target == owner || target instanceof Player || !target.isAlive() || target.level().isClientSide()) return false;
        var refusal = Patrons.enthrallRefusal(owner, target);
        if (refusal != null) {
            Patrons.tellRefusal(owner, refusal);
            return false;
        }
        EntityUtil.enthrall(owner, target);
        if (target instanceof PathfinderMob mob) {
            if (!target.getPersistentData().getBoolean(GOALS) && !eidolonGivesGoals(mob) && addGoals(mob))
                target.getPersistentData().putBoolean(GOALS, true);
            var t = mob.getTarget();
            if (t == owner || t != null && EntityUtil.sameMaster(mob, t)) mob.setTarget(null);
        }
        if (owner instanceof ServerPlayer sp && !(sp instanceof FakePlayer)) {
            var id = ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
            WorldEvents.fire(new EventContext("enthrall").player(sp).entity(target).id(id).with("enthrall", id));
        }
        return true;
    }

    /**
     * {@code EidolonUnchained.summon(owner, entityType, pos)}: a new mob (bosses too) finalized as a summoned one and
     * enthralled to {@code owner}. Null, spawning nothing, when the type is unknown or the owner is below the
     * {@code .enthrallAt} reputation of the god the mob follows.
     */
    public static Entity summon(LivingEntity owner, EntityType<?> type, BlockPos pos) {
        if (!(owner.level() instanceof ServerLevel level)) return null;
        var entity = type.create(level);
        if (entity == null) return null;
        entity.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (entity instanceof LivingEntity living) {
            var refusal = Patrons.enthrallRefusal(owner, living);
            if (refusal != null) {
                Patrons.tellRefusal(owner, refusal);
                return null;
            }
        }
        if (entity instanceof Mob mob) ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        level.addFreshEntity(entity);
        if (entity instanceof LivingEntity living) enthrall(owner, living);
        return entity;
    }

    /** The player a brazier ritual belongs to: the nearest one within 16 blocks. */
    public static Player performer(Level level, BlockPos pos) {
        return level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, false);
    }

    // ---- Eidolon's own summon rituals (config thralls.enthrallingSummonRituals) ----
    // SummonRitual.start finalizes each mob as MOB_SUMMONED, puts it 1.5 above the brazier and adds it, all while the
    // brazier still holds the ritual (it clears it after start returns). So: remember MOB_SUMMONED mobs, and when one
    // joins on top of a brazier running a listed summon ritual, enthrall it to the performer.

    private static final java.util.Set<Mob> SUMMONED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final java.lang.reflect.Field BRAZIER_RITUAL = brazierRitualField();

    private static java.lang.reflect.Field brazierRitualField() {
        try {
            var f = BrazierTileEntity.class.getDeclaredField("ritual");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            EidolonUnchained.LOGGER.warn("Eidolon's BrazierTileEntity.ritual not found; thralls.enthrallingSummonRituals does nothing: {}", e.toString());
            return null;
        }
    }

    @SubscribeEvent
    public static void onFinalize(MobSpawnEvent.FinalizeSpawn event) {
        if (event.getSpawnType() == MobSpawnType.MOB_SUMMONED && !event.getLevel().isClientSide()) SUMMONED.add(event.getEntity());
    }

    /** True when {@code mob} came from a listed summon ritual and is now enthralled to its performer. */
    private static boolean ritualSummoned(Level level, Mob mob) {
        if (BRAZIER_RITUAL == null || EUConfig.ENTHRALLING_SUMMON_RITUALS.get().isEmpty()) return false;
        var brazier = mob.blockPosition().below();
        if (!(level.getBlockEntity(brazier) instanceof BrazierTileEntity tile)) return false;
        Object ritual;
        try { ritual = BRAZIER_RITUAL.get(tile); } catch (IllegalAccessException e) { return false; }
        if (!(ritual instanceof SummonRitual summon) || summon.getRegistryName() == null
                || !EUConfig.ENTHRALLING_SUMMON_RITUALS.get().contains(summon.getRegistryName().toString())) return false;
        var performer = performer(level, brazier);
        return performer != null && enthrall(performer, mob);
    }

    /** Eidolon's Enthrall chant is held to the same {@code .enthrallAt} threshold as every other way of binding a follower. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEnthrallChant(SpellCastEvent.Pre event) {
        if (!(event.spell instanceof ThrallSpell) || !(event.player instanceof ServerPlayer sp) || sp instanceof FakePlayer) return;
        if (StaticSpell.rayTrace(sp, sp.getBlockReach() + 3, 0, false) instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living) {
            var refusal = Patrons.enthrallRefusal(sp, living);
            if (refusal == null) return;
            event.setCanceled(true);
            Patrons.tellRefusal(sp, refusal);
        }
    }

    /** Thrall bonds and shared patrons: who a mob's ALLIES chants help (never itself). */
    public static boolean allied(LivingEntity mob, LivingEntity other) {
        if (other == mob || !other.isAlive() || other.isSpectator()) return false;
        if (mob.isAlliedTo(other) || EntityUtil.isEnthralledBy(mob, other) || EntityUtil.isEnthralledBy(other, mob) || EntityUtil.sameMaster(mob, other))
            return true;
        var patron = Patrons.patronOf(mob);
        return patron != null && patron.equals(Patrons.patronOf(other));
    }

    /** The test Eidolon's own join handler uses (Events.onJoin). */
    private static boolean eidolonGivesGoals(PathfinderMob mob) {
        return (Eidolon.getTrueMobType(mob) == MobType.UNDEAD && !mob.getType().is(ThrallSpell.ENTHRALL_BLACKLIST))
                || mob.getType().is(ThrallSpell.ENTHRALL_WHITELIST);
    }

    private static boolean addGoals(PathfinderMob mob) {
        if (!(mob.getNavigation() instanceof GroundPathNavigation || mob.getNavigation() instanceof FlyingPathNavigation)) return false;
        // the same goals and priorities Eidolon gives its thralls
        mob.goalSelector.addGoal(2, new FollowOwnerGoal(mob, 1.5F, 3.0F, 1.2F));
        mob.targetSelector.addGoal(1, new ThrallTargetGoal(mob));
        return true;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) return;
        if (SUMMONED.remove(mob) && ritualSummoned(event.getLevel(), mob)) return; // enthrall already gave the goals
        if (mob instanceof PathfinderMob pm && pm.getPersistentData().getBoolean(GOALS) && EntityUtil.isEnthralled(pm)) addGoals(pm);
    }
}
