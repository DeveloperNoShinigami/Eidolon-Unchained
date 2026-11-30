package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DeityBuilder;
import com.bluelotuscoding.eidolonunchained.api.EURegistry;
import com.bluelotuscoding.eidolonunchained.kubejs.EUBinding;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallBag;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallGear;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallMenu;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallScreens;
import com.bluelotuscoding.eidolonunchained.thrall.Thralls;
import net.minecraftforge.registries.ForgeRegistries;
import elucent.eidolon.api.spells.SignSequence;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.common.ritual.SummonRitual;
import elucent.eidolon.registries.Spells;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.reputation;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * Wave C, thralls: the {@code .enthrallAt(n)} deity threshold, {@code EidolonUnchained.summon}, what Eidolon's own summoning
 * ritual does with the mob it conjures, and the thrall screen ({@code thrall/ThrallMenu}: who may open it, the gear slots and
 * their rules, the bag, the name, the stats; the client screen itself is not GameTestable). The ritual builder's
 * {@code .summons(...)} is in {@link ContentGameTests} (it needs a brazier). Each test uses its own real ServerPlayer.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class ThrallGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity");
    /** A free (no pledge needed) probe god whose followers are rabbits; enthrallAt(10). Declared through the builder on first use. */
    static final ResourceLocation GOD = rl("eu_probe:thrall_god");
    /** A probe god declared plain, then extended with {@code .enthrallAt(7)} (the extendDeity path); its followers are cod. */
    static final ResourceLocation EXT_GOD = rl("eu_probe:thrall_ext_god");
    private static boolean godsDeclared;

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("threshold", "thrall.enthrall_at_option", ThrallGameTests::enthrallAtOption));
        t.add(test("threshold", "thrall.enthrall_at_example_apostle", ThrallGameTests::enthrallAtApostle));
        t.add(test("threshold", "thrall.enthrall_at_gates_eidolon_chant", ThrallGameTests::enthrallAtChant));
        t.add(test("summon", "thrall.summon_api", ThrallGameTests::summonApi));
        t.add(test("summon", "thrall.summon_boss_and_threshold", ThrallGameTests::summonBoss));
        t.add(test("summon", "thrall.eidolon_summon_ritual_enthralls", ThrallGameTests::eidolonSummonRitual));
        t.add(test("devotion", "thrall.reputation_share_and_mob_enthrall", ThrallGameTests::reputationShareAndMobEnthrall));
        t.add(test("screen", "thrall.screen_open_permission", ThrallGameTests::screenOpenPermission));
        t.add(test("screen", "thrall.screen_gear_slots", ThrallGameTests::screenGearSlots));
        t.add(test("screen", "thrall.screen_tag_and_non_humanoid", ThrallGameTests::screenTagAndNonHumanoid));
        t.add(test("screen", "thrall.screen_bag", ThrallGameTests::screenBag));
        t.add(test("screen", "thrall.screen_rename", ThrallGameTests::screenRename));
        t.add(test("screen", "thrall.screen_stats", ThrallGameTests::screenStats));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_thrall_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- probe gods (the builder as a startup script makes it; EURegistry refuses declarations once registered) ----

    /** Declares the probe gods once, through DeityBuilder's own steps, and returns the threshold-10 god. */
    static ResourceLocation probeGod() {
        if (godsDeclared) return GOD;
        godsDeclared = true;
        registerBuilt(newBuilder(GOD, false).color(0x336699).patronRequired(false).followers("minecraft:rabbit").enthrallAt(10).maxReputation(100), GOD);
        registerBuilt(newBuilder(EXT_GOD, false).color(0x669933).patronRequired(false).maxReputation(100), EXT_GOD);
        registerBuilt(newBuilder(EXT_GOD, true).followers("minecraft:cod").enthrallAt(7), EXT_GOD);
        return GOD;
    }

    @SuppressWarnings("unchecked")
    private static DeityBuilder newBuilder(ResourceLocation id, boolean extend) {
        try {
            var flag = EURegistry.class.getDeclaredField("registered");
            flag.setAccessible(true);
            var declarations = EURegistry.class.getDeclaredField("DECLARATIONS");
            declarations.setAccessible(true);
            boolean was = flag.getBoolean(null);
            flag.setBoolean(null, false);
            try {
                var ctor = DeityBuilder.class.getDeclaredConstructor(ResourceLocation.class, boolean.class);
                ctor.setAccessible(true);
                return ctor.newInstance(id, extend);
            } finally {
                flag.setBoolean(null, was);
                ((Map<EURegistry.Stage, Map<ResourceLocation, Object>>) declarations.get(null)).get(EURegistry.Stage.DEITIES).remove(id);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot build a deity builder after registration: " + e, e);
        }
    }

    private static void registerBuilt(DeityBuilder builder, ResourceLocation id) {
        try {
            var m = DeityBuilder.class.getDeclaredMethod("register", ResourceLocation.class);
            m.setAccessible(true);
            m.invoke(builder, id);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Pledges the player to the example Apostle and gives them what his first stages ask (his research and the storm sign): Eidolon
     * holds reputation below a stage whose requirements are unmet, so without them it stops at 10.
     */
    static void pledgeApostle(GameTestHelper h, ServerPlayer p) {
        check(h, Patrons.pledge(p, APOSTLE) == null, "pledged to the Apostle");
        elucent.eidolon.util.KnowledgeUtil.grantResearch(p, elucent.eidolon.registries.Researches.find(rl("eu_examples:necromantic_rites")));
        elucent.eidolon.util.KnowledgeUtil.grantSign(p, elucent.eidolon.registries.Signs.find(rl("eu_examples:storm")));
    }

    static Mob still(GameTestHelper h, EntityType<? extends Mob> type, int x, int y, int z) {
        var mob = h.spawn(type, new BlockPos(x, y, z));
        mob.setNoAi(true);
        return mob;
    }

    private static boolean free(Mob mob) {
        return !EntityUtil.isEnthralled(mob);
    }

    // ---- 7. the deity threshold ----

    /** .enthrallAt(n): a follower is bound only by a player with at least n reputation; others, and mob owners, are not held back. */
    private static void enthrallAtOption(GameTestHelper h) {
        var god = probeGod();
        var p = player(h);
        var bee = still(h, EntityType.RABBIT, 2, 1, 2);
        var other = still(h, EntityType.RABBIT, 3, 1, 2);
        var cow = still(h, EntityType.SHEEP, 6, 1, 2);
        var cod = still(h, EntityType.COD, 6, 1, 6);
        var warden = still(h, EntityType.ZOMBIE, 2, 1, 6);
        try {
            check(h, Patrons.patronOf(bee).equals(god) && Patrons.patronOf(cow) == null, "the rabbit follows the probe god, the sheep follows nobody");
            Patrons.setReputation(p, god, 9);
            check(h, reputation(p, god) == 9, "reputation 9 set, got " + reputation(p, god));
            check(h, !Patrons.canEnthrall(p, bee) && !Thralls.enthrall(p, bee) && free(bee), "9 < 10: the god's follower is refused and stays free");
            check(h, Thralls.enthrall(p, cow) && EntityUtil.isEnthralledBy(cow, p), "a mob that follows no god is bound at any reputation");
            check(h, !Thralls.enthrall(warden, other) && free(other), "a mob owner is held to the threshold with its own reputation (0)");
            Patrons.setMobReputation(warden, god, 10);
            check(h, Thralls.enthrall(warden, other) && EntityUtil.isEnthralledBy(other, warden), "...and binds the follower at 10 of its own");
            Patrons.setReputation(p, god, 10);
            check(h, Patrons.canEnthrall(p, bee) && Thralls.enthrall(p, bee) && EntityUtil.isEnthralledBy(bee, p), "10 >= 10: bound exactly at the threshold");
            // the extendDeity path (declared plain, extended with .enthrallAt(7))
            Patrons.setReputation(p, EXT_GOD, 6);
            check(h, !Thralls.enthrall(p, cod) && free(cod), "extendDeity(...).enthrallAt(7): 6 is too little for its follower");
            Patrons.setReputation(p, EXT_GOD, 7);
            check(h, Thralls.enthrall(p, cod) && EntityUtil.isEnthralledBy(cod, p), "extendDeity(...).enthrallAt(7): 7 is enough");
            h.succeed();
        } finally {
            Patrons.setReputation(p, god, 0);
            Patrons.setReputation(p, EXT_GOD, 0);
            for (var m : List.of(bee, other, cow, cod, warden)) m.discard();
            leave(p);
        }
    }

    /** The example Apostle of the Soul Deity sets .enthrallAt(30) for his skeleton followers; Blood Bond's husks are not his followers. */
    private static void enthrallAtApostle(GameTestHelper h) {
        var p = player(h);
        var skeleton = still(h, EntityType.SKELETON, 2, 1, 2);
        var husk = still(h, EntityType.HUSK, 6, 1, 2);
        try {
            pledgeApostle(h, p);
            Patrons.setReputation(p, APOSTLE, 29);
            check(h, reputation(p, APOSTLE) == 29, "reputation 29 set, got " + reputation(p, APOSTLE));
            check(h, !Thralls.enthrall(p, skeleton) && free(skeleton), "29 < 30: his skeleton is refused");
            check(h, Thralls.enthrall(p, husk) && EntityUtil.isEnthralledBy(husk, p), "a husk is not his follower: the Blood Bond path still works");
            Patrons.setReputation(p, APOSTLE, 30);
            check(h, reputation(p, APOSTLE) == 30, "reputation 30 set, got " + reputation(p, APOSTLE));
            check(h, Thralls.enthrall(p, skeleton) && EntityUtil.isEnthralledBy(skeleton, p), "30: his skeleton is bound");
            h.succeed();
        } finally {
            Patrons.revoke(p, null, 0);
            skeleton.discard();
            husk.discard();
            leave(p);
        }
    }

    /** Eidolon's own Enthrall chant goes through SpellCastEvent.Pre: cancelled when the target is a follower the caster may not bind. */
    private static void enthrallAtChant(GameTestHelper h) {
        var p = player(h);
        var skeleton = still(h, EntityType.SKELETON, 4, 1, 6);   // two blocks ahead of the player (looking south)
        var level = h.getLevel();
        try {
            pledgeApostle(h, p);
            Patrons.setReputation(p, APOSTLE, 5);
            var low = new SpellCastEvent.Pre(Spells.ENTHRALL_UNDEAD, level, p.blockPosition(), p, new SignSequence());
            check(h, MinecraftForge.EVENT_BUS.post(low) && low.isCanceled(), "5 < 30: the Enthrall chant at his skeleton is cancelled");
            Patrons.setReputation(p, APOSTLE, 30);
            var ok = new SpellCastEvent.Pre(Spells.ENTHRALL_UNDEAD, level, p.blockPosition(), p, new SignSequence());
            check(h, !MinecraftForge.EVENT_BUS.post(ok), "30: the chant is allowed");
            skeleton.discard();
            var husk = still(h, EntityType.HUSK, 4, 1, 6);
            Patrons.setReputation(p, APOSTLE, 0);
            var free = new SpellCastEvent.Pre(Spells.ENTHRALL_UNDEAD, level, p.blockPosition(), p, new SignSequence());
            check(h, !MinecraftForge.EVENT_BUS.post(free), "a husk is nobody's follower: allowed at any reputation");
            husk.discard();
            h.succeed();
        } finally {
            Patrons.revoke(p, null, 0);
            skeleton.discard();
            leave(p);
        }
    }

    // ---- 8. summoning ----

    /** EidolonUnchained.summon: finalized as summoned (a skeleton gets its bow), enthralled to the owner, null for what cannot be made. */
    private static void summonApi(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 1, 7));
        var made = new ArrayList<net.minecraft.world.entity.Entity>();
        try {
            pledgeApostle(h, p);   // the skeleton is his follower: the owner needs his 30
            Patrons.setReputation(p, APOSTLE, 30);
            var skeleton = EUBinding.INSTANCE.summon(p, "minecraft:skeleton", at);
            made.add(skeleton);
            check(h, skeleton instanceof Mob m && m.isAlive() && EntityUtil.isEnthralledBy(m, p), "the summoned skeleton is in the world and enthralled to the owner");
            check(h, skeleton instanceof LivingEntity l && l.getMainHandItem().is(Items.BOW), "it was finalized as a summoned mob (a skeleton's default bow)");
            check(h, Math.abs(skeleton.getX() - (at.getX() + 0.5)) < 0.01 && skeleton.getY() == at.getY() && Math.abs(skeleton.getZ() - (at.getZ() + 0.5)) < 0.01, "at the block position");
            check(h, skeleton.level() == level, "in the owner's level");
            var cow = EUBinding.INSTANCE.summon(p, "minecraft:cow", at.above());
            made.add(cow);
            check(h, cow instanceof Mob c && EntityUtil.isEnthralledBy(c, p), "any pathfinding mob, not only the undead");
            var arrow = Thralls.summon(p, EntityType.ARROW, at);
            made.add(arrow);
            check(h, arrow != null && arrow.isAlive(), "a non-living entity is spawned without a bond");
            check(h, thrown(() -> EUBinding.INSTANCE.summon(p, "minecraft:no_such_thing", at)) instanceof IllegalArgumentException, "an unknown entity type is a script error");
            check(h, thrown(() -> EUBinding.INSTANCE.summon(p, "", at)) instanceof IllegalArgumentException, "so is an empty id");
            h.succeed();
        } finally {
            for (var e : made) if (e != null) e.discard();
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** Bosses are allowed (the wither is the Apostle's follower, so it needs his threshold); below it nothing spawns. */
    private static void summonBoss(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 1, 8));
        net.minecraft.world.entity.Entity boss = null;
        try {
            pledgeApostle(h, p);
            Patrons.setReputation(p, APOSTLE, 10);
            int before = level.getEntitiesOfClass(net.minecraft.world.entity.boss.wither.WitherBoss.class, new AABB(at).inflate(8)).size();
            check(h, EUBinding.INSTANCE.summon(p, "minecraft:wither", at) == null, "10 < 30: the Apostle's wither is not summoned");
            check(h, level.getEntitiesOfClass(net.minecraft.world.entity.boss.wither.WitherBoss.class, new AABB(at).inflate(8)).size() == before, "and nothing was left in the world");
            Patrons.setReputation(p, APOSTLE, 30);
            boss = EUBinding.INSTANCE.summon(p, "minecraft:wither", at);
            check(h, boss instanceof net.minecraft.world.entity.boss.wither.WitherBoss w && EntityUtil.isEnthralledBy(w, p), "30: the wither is summoned and enthralled to its owner");
            h.succeed();
        } finally {
            if (boss != null) boss.discard();
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** Eidolon's own SummonRitual: what it conjures is enthralled to the player at the brazier (config), bar a follower they may not bind. */
    private static void eidolonSummonRitual(GameTestHelper h) {
        var god = probeGod();
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 1, 6));
        level.setBlockAndUpdate(pos, elucent.eidolon.registries.Registry.BRAZIER.get().defaultBlockState());
        var made = new ArrayList<net.minecraft.world.entity.Entity>();
        // the whitelist, in memory only (ConfigValue.set would save it for the next run)
        EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.ENTHRALLING_SUMMON_RITUALS, java.util.List.of("eu_test:summon_zombie", "eu_test:summon_rabbit", "eu_test:summon_cow"));
        try {
            atBrazier(level, pos, new SummonRitual(EntityType.ZOMBIE, 2).setRegistryName("eu_test", "summon_zombie"));
            var zombies = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new AABB(pos).inflate(4));
            made.addAll(zombies);
            check(h, zombies.size() == 2 && zombies.stream().allMatch(z -> EntityUtil.isEnthralledBy(z, p)), "two zombies from the ritual, both enthralled to the nearest player, got " + zombies.size());
            // a god's follower below the threshold stays free (Eidolon's behaviour)
            Patrons.setReputation(p, god, 0);
            atBrazier(level, pos, new SummonRitual(EntityType.RABBIT, 1).setRegistryName("eu_test", "summon_rabbit"));
            var bees = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Rabbit.class, new AABB(pos).inflate(4));
            made.addAll(bees);
            check(h, bees.size() == 1 && free(bees.get(0)), "the probe god's rabbit, below its threshold, stays free");
            // no player near: nobody to bind them to
            p.teleportTo(pos.getX() + 40, pos.getY(), pos.getZ());
            atBrazier(level, pos, new SummonRitual(EntityType.COW, 1).setRegistryName("eu_test", "summon_cow"));
            var cows = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, new AABB(pos).inflate(4));
            made.addAll(cows);
            check(h, cows.size() == 1 && free(cows.get(0)), "nobody at the brazier: the cow stays free");
            // a MOB_SUMMONED mob on an idle brazier (no ritual running) is not taken
            p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
            var stray = EntityType.COW.create(level);
            stray.setPos(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5);
            net.minecraftforge.event.ForgeEventFactory.onFinalizeSpawn(stray, level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null, null);
            level.addFreshEntity(stray);
            made.add(stray);
            check(h, free(stray), "a summoned mob outside the ritual stays free");
            // a ritual not on the list keeps Eidolon's behaviour, and so does one with no id
            atBrazier(level, pos, new SummonRitual(EntityType.SHEEP, 1).setRegistryName("eidolon", "summon_sheep"));
            atBrazier(level, pos, new SummonRitual(EntityType.PIG, 1));
            var sheep = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class, new AABB(pos).inflate(4));
            var pigs = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, new AABB(pos).inflate(4));
            made.addAll(sheep);
            made.addAll(pigs);
            check(h, sheep.size() == 1 && free(sheep.get(0)), "eidolon:summon_sheep is not in thralls.enthrallingSummonRituals: the sheep stays free");
            check(h, pigs.size() == 1 && free(pigs.get(0)), "a ritual with no id stays Eidolon's: the pig stays free");
            h.succeed();
        } finally {
            EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.ENTHRALLING_SUMMON_RITUALS, java.util.List.of());
            for (var e : made) e.discard();
            Patrons.setReputation(p, god, 0);
            leave(p);
        }
    }

    /**
     * A thrall's own devotion: it gains thralls.reputationShare of what its owner gains with the god it follows (near the owner
     * only), and with enough of its own it binds nearby free followers of that god, up to thralls.mobThrallLimit. Only a boss binds a boss.
     */
    private static void reputationShareAndMobEnthrall(GameTestHelper h) {
        var god = probeGod();
        var p = player(h);
        var a = still(h, EntityType.RABBIT, 2, 1, 2);
        var b = still(h, EntityType.RABBIT, 3, 1, 2);
        var c = still(h, EntityType.RABBIT, 5, 1, 2);
        var far = still(h, EntityType.RABBIT, 6, 1, 2);
        var boss = still(h, EntityType.WITHER, 6, 1, 6);
        try {
            Patrons.setReputation(p, god, 10);
            check(h, Thralls.enthrall(p, a) && Thralls.enthrall(p, far), "two rabbit thralls");
            far.setPos(far.getX() + 40, far.getY(), far.getZ());
            Patrons.setReputation(p, god, 30);
            check(h, Math.abs(Patrons.mobReputation(a, god) - 10) < 1e-6, "the owner gained 20: the thrall at their side gains 50% (10), got " + Patrons.mobReputation(a, god));
            check(h, Patrons.mobReputation(far, god) == 0, "a thrall 40 blocks away gains nothing");
            EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.THRALL_REPUTATION_SHARE, 0.25);
            try {
                Patrons.setReputation(p, god, 34);
                check(h, Math.abs(Patrons.mobReputation(a, god) - 11) < 1e-6, "reputationShare 0.25: +4 gives +1, got " + Patrons.mobReputation(a, god));
            } finally {
                EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.THRALL_REPUTATION_SHARE, 0.5);
            }
            Patrons.setReputation(p, god, 20);
            check(h, Math.abs(Patrons.mobReputation(a, god) - 11) < 1e-6, "a loss is not shared");

            // with 11 >= the god's enthrallAt(10) the thrall binds a free follower of its god, up to the limit
            EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.MOB_THRALL_LIMIT, 1);
            try {
                check(h, Thralls.tryMobEnthrall(a) && EntityUtil.isEnthralledBy(b, a) != EntityUtil.isEnthralledBy(c, a), "the thrall enthralls one nearby rabbit");
                check(h, !Thralls.tryMobEnthrall(a), "mobThrallLimit 1: no second one");
            } finally {
                EUGameTests.cfg(com.bluelotuscoding.eidolonunchained.EUConfig.MOB_THRALL_LIMIT, 3);
            }
            var left = free(b) ? b : c;
            check(h, free(left), "one rabbit is still free");
            // bosses: a mob that is not one never binds one; a boss with the rank binds others
            Patrons.setMobPatron(boss, god);
            check(h, !Thralls.enthrall(a, boss) && free(boss), "a rabbit cannot enthrall the wither");
            check(h, !Thralls.tryMobEnthrall(boss), "the wither has no reputation of its own: it binds nothing");
            Patrons.setMobReputation(boss, god, 10);
            check(h, Thralls.tryMobEnthrall(boss) && EntityUtil.isEnthralledBy(left, boss), "with 10 of its own the wither enthralls the free rabbit");
            h.succeed();
        } finally {
            Patrons.setReputation(p, god, 0);
            for (var m : List.of(a, b, c, far, boss)) m.discard();
            leave(p);
        }
    }

    /** What the brazier does when a ritual's last step is done: hold the ritual, start it, clear it. */
    private static void atBrazier(net.minecraft.server.level.ServerLevel level, BlockPos pos, elucent.eidolon.api.ritual.Ritual ritual) {
        var tile = (elucent.eidolon.common.tile.BrazierTileEntity) level.getBlockEntity(pos);
        try {
            var f = elucent.eidolon.common.tile.BrazierTileEntity.class.getDeclaredField("ritual");
            f.setAccessible(true);
            f.set(tile, ritual);
            ritual.start(level, pos);
            f.set(tile, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- 9. the thrall screen: opening, gear slots, the bag, the name, the stats ----

    /** A survival player whose hand slot (the last hotbar slot) is not where returned items land. */
    private static ServerPlayer survivor(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().selected = 8;
        return p;
    }

    private static PlayerInteractEvent.EntityInteract click(ServerPlayer p, Mob target, ItemStack held, boolean sneak) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.setShiftKeyDown(sneak);
        var event = new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, target);
        MinecraftForge.EVENT_BUS.post(event);
        return event;
    }

    private static boolean handled(PlayerInteractEvent.EntityInteract e) {
        return e.isCanceled() && e.getCancellationResult() == InteractionResult.SUCCESS;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (var s : p.getInventory().items) if (s.is(item)) n += s.getCount();
        return n;
    }

    private static boolean opened(ServerPlayer p) {
        return p.containerMenu instanceof ThrallMenu;
    }

    /** Opens the screen (checked) and returns the owner's menu. */
    private static ThrallMenu open(GameTestHelper h, ServerPlayer p, Mob mob) {
        check(h, ThrallScreens.open(p, mob) && opened(p), "the screen opens for " + mob.getType());
        return (ThrallMenu) p.containerMenu;
    }

    private static List<net.minecraft.world.item.Item> dropped(net.minecraft.server.level.ServerLevel level, Mob mob) {
        var area = new AABB(mob.blockPosition()).inflate(6);
        for (var d : level.getEntitiesOfClass(ItemEntity.class, area)) d.discard();
        mob.kill();
        return level.getEntitiesOfClass(ItemEntity.class, area).stream().map(d -> d.getItem().getItem()).toList();
    }

    /** Owner only: sneak + right-click, the hotkey's server path and the script hook open it; a stranger, a free mob, a far thrall and a plain right-click do not. */
    private static void screenOpenPermission(GameTestHelper h) {
        var owner = survivor(h);
        var stranger = survivor(h);
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var wild = still(h, EntityType.ZOMBIE, 6, 1, 2);
        var cow = still(h, EntityType.COW, 2, 1, 6);
        try {
            check(h, Thralls.enthrall(owner, zombie) && Thralls.enthrall(owner, cow), "a zombie and a cow are the owner's thralls");
            check(h, !ThrallScreens.canOpen(stranger, zombie) && !ThrallScreens.open(stranger, zombie) && !opened(stranger), "a stranger cannot open it");
            check(h, !ThrallScreens.open(owner, wild) && !opened(owner), "a mob that is nobody's thrall has no screen");
            check(h, ThrallScreens.open(owner, zombie) && opened(owner) && ((ThrallMenu) owner.containerMenu).hasGear(), "the owner opens a zombie's screen, with gear slots");
            check(h, ThrallScreens.open(owner, cow) && opened(owner) && !((ThrallMenu) owner.containerMenu).hasGear(), "a cow's screen has no gear slots");
            check(h, EUBinding.INSTANCE.openThrallScreen(owner, zombie) && !EUBinding.INSTANCE.openThrallScreen(stranger, zombie), "the script hook follows the same rule");
            owner.closeContainer();
            // the hotkey's server side: the client names an entity id, the server re-validates
            ThrallScreens.openById(stranger, zombie.getId());
            check(h, !opened(stranger), "the hotkey path: a stranger gets nothing");
            ThrallScreens.openById(owner, 123456789);
            check(h, !opened(owner), "the hotkey path: an unknown entity id is ignored");
            ThrallScreens.openById(owner, zombie.getId());
            check(h, opened(owner), "the hotkey path: the owner opens it");
            owner.closeContainer();
            // distance
            zombie.teleportTo(zombie.getX() + 30, zombie.getY(), zombie.getZ());
            check(h, !ThrallScreens.open(owner, zombie) && !opened(owner), "a thrall out of reach does not open");
            zombie.teleportTo(zombie.getX() - 30, zombie.getY(), zombie.getZ());
            // sneak + right-click is the open gesture; a plain right-click does nothing new (no equipping any more)
            var sword = new ItemStack(Items.IRON_SWORD);
            var plain = click(owner, zombie, sword, false);
            check(h, !handled(plain) && !opened(owner) && zombie.getMainHandItem().isEmpty() && owner.getMainHandItem() == sword, "a plain right-click with gear does nothing");
            check(h, !handled(click(owner, zombie, ItemStack.EMPTY, false)) && !opened(owner), "a plain right-click with an empty hand does nothing");
            check(h, !handled(click(stranger, zombie, ItemStack.EMPTY, true)) && !opened(stranger), "a stranger's sneak + right-click does nothing");
            check(h, !handled(click(owner, wild, ItemStack.EMPTY, true)) && !opened(owner), "sneak + right-click on a free zombie does nothing");
            check(h, handled(click(owner, zombie, ItemStack.EMPTY, true)) && opened(owner), "the owner's sneak + right-click opens the screen");
            owner.closeContainer();
            check(h, handled(click(owner, cow, new ItemStack(Items.IRON_HELMET), true)) && opened(owner) && cow.getItemBySlot(EquipmentSlot.HEAD).isEmpty(), "sneak + right-click opens it holding gear too; nothing is equipped");
            h.succeed();
        } finally {
            zombie.discard();
            wild.discard();
            cow.discard();
            leave(owner);
            leave(stranger);
        }
    }

    /** The slot rules are ThrallGear's: armour only in its slot, a shield in the off hand, a weapon or tool in the main hand; given gear always drops. */
    private static void screenGearSlots(GameTestHelper h) {
        var p = survivor(h);
        var level = h.getLevel();
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var copy = EntityType.ZOMBIE.create(level);
        try {
            check(h, Thralls.enthrall(p, zombie), "the zombie is the player's thrall");
            check(h, zombie.getType().is(ThrallGear.HUMANOID_THRALLS), "a zombie is in #eidolonunchained:humanoid_thralls");
            var m = open(h, p, zombie);
            var chest = new ItemStack(Items.IRON_CHESTPLATE);
            var helmet = new ItemStack(Items.IRON_HELMET);
            var legs = new ItemStack(Items.IRON_LEGGINGS);
            var boots = new ItemStack(Items.IRON_BOOTS);
            var shield = new ItemStack(Items.SHIELD);
            var sword = new ItemStack(Items.IRON_SWORD);
            check(h, m.slots.get(0).mayPlace(helmet) && !m.slots.get(0).mayPlace(chest) && !m.slots.get(0).mayPlace(sword), "slot 0 takes a helmet only");
            check(h, m.slots.get(1).mayPlace(chest) && !m.slots.get(1).mayPlace(helmet), "slot 1 takes a chestplate only");
            check(h, m.slots.get(2).mayPlace(legs) && !m.slots.get(2).mayPlace(boots), "slot 2 takes leggings only");
            check(h, m.slots.get(3).mayPlace(boots) && !m.slots.get(3).mayPlace(legs), "slot 3 takes boots only");
            check(h, m.slots.get(4).mayPlace(sword) && m.slots.get(4).mayPlace(new ItemStack(Items.DIAMOND_PICKAXE)) && m.slots.get(4).mayPlace(new ItemStack(Items.BOW))
                    && !m.slots.get(4).mayPlace(new ItemStack(Items.APPLE)) && !m.slots.get(4).mayPlace(new ItemStack(Items.DIRT)) && !m.slots.get(4).mayPlace(shield) && !m.slots.get(4).mayPlace(helmet),
                    "the main hand takes a weapon or tool, not food, blocks, a shield or armour");
            check(h, m.slots.get(5).mayPlace(shield) && !m.slots.get(5).mayPlace(sword) && !m.slots.get(5).mayPlace(chest), "the off hand takes a shield only");
            check(h, m.slots.get(1).getMaxStackSize() == 1, "one piece per slot");

            // a real click: the cursor's piece goes in the slot it fits, and is refused where it does not
            m.setCarried(chest);
            m.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, p);
            check(h, zombie.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && m.getCarried() == chest, "a chestplate clicked into the helmet slot is refused");
            m.clicked(1, 0, net.minecraft.world.inventory.ClickType.PICKUP, p);
            check(h, zombie.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && m.getCarried().isEmpty(), "a chestplate clicked into the chest slot is worn");
            m.slots.get(0).set(helmet);
            m.slots.get(3).set(boots);
            m.slots.get(5).set(shield);
            m.slots.get(4).set(sword);
            check(h, zombie.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && zombie.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS)
                    && zombie.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD) && zombie.getMainHandItem().is(Items.IRON_SWORD), "the slots are the thrall's own equipment");
            // shift-click from the owner's inventory goes to the fitting slot, else the bag; what is not gear goes to the bag
            p.getInventory().items.set(9, new ItemStack(Items.DIAMOND_LEGGINGS));
            p.getInventory().items.set(10, new ItemStack(Items.APPLE));
            m.quickMoveStack(p, 15);      // inventory index 9 = menu slot 6 (bag) + 9 + 0
            check(h, zombie.getItemBySlot(EquipmentSlot.LEGS).is(Items.DIAMOND_LEGGINGS) && p.getInventory().items.get(9).isEmpty(), "shift-click sends leggings to the leg slot");
            m.quickMoveStack(p, 16);
            check(h, m.slots.get(6).getItem().is(Items.APPLE) && p.getInventory().items.get(10).isEmpty(), "shift-click sends an apple to the bag");
            // shift-click on a gear slot gives the piece back to the owner
            m.quickMoveStack(p, 3);
            check(h, zombie.getItemBySlot(EquipmentSlot.FEET).isEmpty() && count(p, Items.IRON_BOOTS) == 1, "shift-click on the boots returns them to the owner");
            m.quickMoveStack(p, 5);
            check(h, zombie.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty() && count(p, Items.SHIELD) == 1, "and the shield");
            m.slots.get(6).set(ItemStack.EMPTY);

            // given gear drops even without a player kill, and after a reload; what was taken back does not
            copy.load(zombie.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            copy.setUUID(java.util.UUID.randomUUID());
            copy.setPos(zombie.getX() + 3, zombie.getY(), zombie.getZ());
            level.addFreshEntity(copy);
            copy.setNoAi(true);
            var expected = List.of(Items.DIAMOND_LEGGINGS, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_SWORD);
            var drops = dropped(level, zombie);
            check(h, drops.containsAll(expected), "every given piece dropped, got " + drops);
            check(h, !drops.contains(Items.IRON_BOOTS) && !drops.contains(Items.SHIELD), "the boots and shield taken back did not drop");
            var dropsCopy = dropped(level, copy);
            check(h, dropsCopy.containsAll(expected), "after a reload too, got " + dropsCopy);
            h.succeed();
        } finally {
            for (var d : level.getEntitiesOfClass(ItemEntity.class, new AABB(zombie.blockPosition()).inflate(8))) d.discard();
            zombie.discard();
            copy.discard();
            leave(p);
        }
    }

    /** Only the tag's mobs get gear slots: the tag's defaults, and a cow (a thrall outside it) gets the bag alone. */
    private static void screenTagAndNonHumanoid(GameTestHelper h) {
        var p = survivor(h);
        var cow = still(h, EntityType.COW, 2, 1, 6);
        try {
            for (var type : List.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.ZOMBIFIED_PIGLIN, EntityType.SKELETON, EntityType.STRAY,
                    EntityType.WITHER_SKELETON, EntityType.PIGLIN, EntityType.PIGLIN_BRUTE, EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.EVOKER, EntityType.ILLUSIONER))
                check(h, type.is(ThrallGear.HUMANOID_THRALLS), type + " is in the default tag");
            check(h, !EntityType.CREEPER.is(ThrallGear.HUMANOID_THRALLS) && !EntityType.VILLAGER.is(ThrallGear.HUMANOID_THRALLS), "creepers and villagers are not");
            check(h, Thralls.enthrall(p, cow), "the cow is the player's thrall");
            var m = open(h, p, cow);
            check(h, !m.hasGear() && m.slots.size() == ThrallBag.SIZE + 36, "a non-humanoid thrall's screen: the bag and the owner's inventory, no gear slots, got " + m.slots.size() + " slots");
            check(h, !m.info.gear(), "its info says no gear");
            p.getInventory().items.set(9, new ItemStack(Items.IRON_HELMET));
            m.quickMoveStack(p, ThrallBag.SIZE);
            check(h, cow.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && m.slots.get(0).getItem().is(Items.IRON_HELMET), "armour shift-clicked on a cow goes to the bag, never onto it");
            h.succeed();
        } finally {
            cow.discard();
            leave(p);
        }
    }

    /** The bag: 9 slots saved on the entity, there again after a reload or reopening, and all of it drops on death. */
    private static void screenBag(GameTestHelper h) {
        var p = survivor(h);
        var level = h.getLevel();
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var copy = EntityType.ZOMBIE.create(level);
        try {
            check(h, Thralls.enthrall(p, zombie), "the zombie is the player's thrall");
            var m = open(h, p, zombie);
            int bag = 6;   // first bag slot behind the six gear slots
            check(h, m.slots.size() == 6 + ThrallBag.SIZE + 36, "6 gear + 9 bag + 36 inventory slots, got " + m.slots.size());
            m.slots.get(bag).set(new ItemStack(Items.DIAMOND, 5));
            m.slots.get(bag + 8).set(new ItemStack(Items.GOLD_INGOT, 2));
            m.slots.get(bag + 3).set(new ItemStack(Items.IRON_CHESTPLATE));   // anything fits the bag
            m.slots.get(1).set(new ItemStack(Items.DIAMOND_CHESTPLATE));
            var held = ThrallBag.contents(zombie);
            check(h, held.size() == 3 && held.stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 5) && held.stream().anyMatch(s -> s.is(Items.GOLD_INGOT) && s.getCount() == 2), "the bag is saved on the entity as it changes, got " + held);
            // reopening reads it back
            p.closeContainer();
            var again = open(h, p, zombie);
            check(h, again.slots.get(bag).getItem().is(Items.DIAMOND) && again.slots.get(bag).getItem().getCount() == 5 && again.slots.get(bag + 8).getItem().is(Items.GOLD_INGOT)
                    && again.slots.get(bag + 3).getItem().is(Items.IRON_CHESTPLATE) && again.slots.get(bag + 1).getItem().isEmpty(), "reopened: the same stacks in the same slots");
            // save and load
            var saved = zombie.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            copy.load(saved);
            check(h, ThrallBag.contents(copy).size() == 3 && ThrallBag.contents(copy).stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 5), "the bag survives save and load");
            copy.setUUID(java.util.UUID.randomUUID());
            copy.setPos(zombie.getX() + 3, zombie.getY(), zombie.getZ());
            level.addFreshEntity(copy);
            copy.setNoAi(true);
            // death: the whole bag drops (with the gear), the bag is emptied, and a reloaded one drops it too
            var drops = dropped(level, zombie);
            check(h, drops.contains(Items.DIAMOND) && drops.contains(Items.GOLD_INGOT) && drops.contains(Items.IRON_CHESTPLATE) && drops.contains(Items.DIAMOND_CHESTPLATE),
                    "the bag and the given gear both drop, got " + drops);
            check(h, ThrallBag.contents(zombie).isEmpty(), "the bag is emptied once dropped");
            var area = new AABB(copy.blockPosition()).inflate(6);
            for (var d : level.getEntitiesOfClass(ItemEntity.class, area)) d.discard();
            copy.kill();
            var total = level.getEntitiesOfClass(ItemEntity.class, area).stream().filter(d -> d.getItem().is(Items.DIAMOND)).mapToInt(d -> d.getItem().getCount()).sum();
            check(h, total == 5, "a reloaded thrall drops its bag too: 5 diamonds, got " + total);
            h.succeed();
        } finally {
            for (var d : level.getEntitiesOfClass(ItemEntity.class, new AABB(zombie.blockPosition()).inflate(8))) d.discard();
            zombie.discard();
            copy.discard();
            leave(p);
        }
    }

    /** The rename field works like a name tag: custom name set (cleared when blank, capped at 50), saved, and the mob kept. */
    private static void screenRename(GameTestHelper h) {
        var p = survivor(h);
        var level = h.getLevel();
        var cow = still(h, EntityType.COW, 2, 1, 6);
        var copy = EntityType.COW.create(level);
        try {
            check(h, Thralls.enthrall(p, cow), "the cow is the player's thrall");
            var m = open(h, p, cow);
            m.rename("  Gravel ");
            check(h, cow.hasCustomName() && cow.getCustomName().getString().equals("Gravel"), "renamed (trimmed), got " + cow.getCustomName());
            copy.load(cow.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            check(h, copy.hasCustomName() && copy.getCustomName().getString().equals("Gravel"), "the name is saved with the thrall");
            m.rename("x".repeat(80));
            check(h, cow.getCustomName().getString().length() == 50, "a name is capped at 50 characters, got " + cow.getCustomName().getString().length());
            m.rename("   ");
            check(h, !cow.hasCustomName(), "a blank name clears it");
            m.rename("Moo");
            check(h, cow.isPersistenceRequired(), "a named mob does not despawn, as with a name tag");
            h.succeed();
        } finally {
            cow.discard();
            copy.discard();
            leave(p);
        }
    }

    /** The stats panel: live numbers through data slots (a changed value is sent on the next sync), plus owner, god, chants, and a held hexblade's energy and awake state. */
    private static void screenStats(GameTestHelper h) {
        var p = survivor(h);
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var cow = still(h, EntityType.COW, 2, 1, 6);
        try {
            check(h, Thralls.enthrall(p, zombie) && Thralls.enthrall(p, cow), "the zombie and the cow are the player's thralls");
            Patrons.setMobPatron(zombie, APOSTLE);
            com.bluelotuscoding.eidolonunchained.casting.CasterProfileResolver.addEntitySpell(zombie, rl("eu_examples:nightfall"));
            var m = open(h, p, zombie);
            check(h, Math.abs(m.maxHealth() - zombie.getMaxHealth()) < 0.01 && Math.abs(m.health() - zombie.getHealth()) < 0.01, "health and max health match the thrall");
            check(h, Math.abs(m.attack() - zombie.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) < 0.01 && m.attack() > 0, "attack damage matches the attribute");
            check(h, Math.abs(m.speed() - zombie.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)) < 0.002, "speed matches the attribute");
            check(h, m.armour() == zombie.getArmorValue() && m.armour() == 2, "armour matches the thrall's armour value (a zombie's own 2), got " + m.armour());
            check(h, m.info.owner().equals(p.getGameProfile().getName()) && APOSTLE.equals(m.info.patron()) && m.info.chants().contains(rl("eu_examples:nightfall")),
                    "owner name, patron and chants in the info: " + m.info);
            check(h, m.energy() == -1 && !m.awake(), "no hexblade: no energy shown");
            // live: a change shows on the next sync as a data-slot packet
            EUGameTests.outbound(p);
            zombie.setHealth(5);
            m.broadcastChanges();
            check(h, Math.abs(m.health() - 5) < 0.01, "health is read live");
            check(h, EUGameTests.outbound(p).stream().anyMatch(o -> o instanceof net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket d
                    && d.getContainerId() == m.containerId && d.getId() == ThrallMenu.HEALTH && d.getValue() == 50), "a changed health value is sent to the client");
            // a hexblade in the hand: energy and awake state
            var blade = (HexbladeItem) ForgeRegistries.ITEMS.getValue(rl("eu_examples:bone_blade"));
            var stack = new ItemStack(blade);
            zombie.setItemSlot(EquipmentSlot.MAINHAND, stack);
            check(h, m.energy() == blade.energyLeft(stack) && m.maxEnergy() == stack.getMaxDamage() && m.energy() > 0 && !m.awake(), "a held hexblade: its energy " + m.energy() + " / " + m.maxEnergy() + ", dormant");
            check(h, blade.setAwakened(stack, zombie, true) && m.awake(), "awake once awakened");
            stack.setDamageValue(7);
            check(h, m.energy() == blade.energyLeft(stack), "energy is live");
            // a mob with no attack
            p.closeContainer();
            var c = open(h, p, cow);
            check(h, c.attack() < 0 && java.util.Objects.equals(c.info.patron(), Patrons.patronOf(cow)) && c.info.chants().isEmpty(), "a cow has no attack and no chants, and shows whatever god it follows (" + c.info.patron() + ")");
            h.succeed();
        } finally {
            Patrons.setMobPatron(zombie, null);
            zombie.discard();
            cow.discard();
            leave(p);
        }
    }

    private static Throwable thrown(Runnable r) {
        try {
            r.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }
}
