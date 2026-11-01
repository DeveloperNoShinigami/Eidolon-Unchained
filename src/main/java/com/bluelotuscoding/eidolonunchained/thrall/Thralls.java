package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.world.WorldEvents;
import elucent.eidolon.Eidolon;
import elucent.eidolon.common.entity.ai.FollowOwnerGoal;
import elucent.eidolon.common.entity.ai.ThrallTargetGoal;
import elucent.eidolon.common.spell.ThrallSpell;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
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

    /** Enthralls {@code target} to {@code owner}; false for players, the owner itself or a dead target. */
    public static boolean enthrall(LivingEntity owner, LivingEntity target) {
        if (target == owner || target instanceof Player || !target.isAlive() || target.level().isClientSide()) return false;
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
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof PathfinderMob mob
                && mob.getPersistentData().getBoolean(GOALS) && EntityUtil.isEnthralled(mob)) addGoals(mob);
    }
}
