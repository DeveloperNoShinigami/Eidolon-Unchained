package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DeityBuilder;
import com.bluelotuscoding.eidolonunchained.api.EURegistry;
import com.bluelotuscoding.eidolonunchained.kubejs.EUBinding;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallGear;
import com.bluelotuscoding.eidolonunchained.thrall.Thralls;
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
 * ritual does with the mob it conjures, and gear for humanoid thralls ({@code thrall/ThrallGear}). The ritual builder's
 * {@code .summons(...)} is in {@link ContentGameTests} (it needs a brazier). Each test uses its own real ServerPlayer.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class ThrallGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_myrkul");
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
        t.add(test("gear", "thrall.gear_give_replace_drop", ThrallGameTests::gearGiveReplaceDrop));
        t.add(test("gear", "thrall.gear_take_order", ThrallGameTests::gearTakeOrder));
        t.add(test("gear", "thrall.gear_owner_and_tag", ThrallGameTests::gearOwnerAndTag));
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

    private static Mob still(GameTestHelper h, EntityType<? extends Mob> type, int x, int y, int z) {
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
            check(h, Thralls.enthrall(warden, other) && EntityUtil.isEnthralledBy(other, warden), "a mob owner has no reputation to measure: never held back");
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

    /** The example Apostle of Myrkul sets .enthrallAt(30) for his skeleton followers; Blood Bond's husks are not his followers. */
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
        var pos = h.absolutePos(new BlockPos(4, 1, 4));
        var made = new ArrayList<net.minecraft.world.entity.Entity>();
        try {
            var ritual = new SummonRitual(EntityType.ZOMBIE, 2);
            ritual.start(level, pos);
            var zombies = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new AABB(pos).inflate(4));
            made.addAll(zombies);
            check(h, zombies.size() == 2 && zombies.stream().allMatch(z -> EntityUtil.isEnthralledBy(z, p)), "two zombies from the ritual, both enthralled to the nearest player, got " + zombies.size());
            // a god's follower below the threshold stays free (Eidolon's behaviour)
            Patrons.setReputation(p, god, 0);
            new SummonRitual(EntityType.RABBIT, 1).start(level, pos);
            var bees = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Rabbit.class, new AABB(pos).inflate(4));
            made.addAll(bees);
            check(h, bees.size() == 1 && free(bees.get(0)), "the probe god's rabbit, below its threshold, stays free");
            // no player near: nobody to bind them to
            p.teleportTo(pos.getX() + 40, pos.getY(), pos.getZ());
            new SummonRitual(EntityType.COW, 1).start(level, pos);
            var cows = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, new AABB(pos).inflate(4));
            made.addAll(cows);
            check(h, cows.size() == 1 && free(cows.get(0)), "nobody at the brazier: the cow stays free");
            // the SummonRitualMixin leaves no list behind: a later MOB_SUMMONED spawn (not from the ritual) is not collected
            p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            var stray = EntityType.COW.create(level);
            stray.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 3.5);
            net.minecraftforge.event.ForgeEventFactory.onFinalizeSpawn(stray, level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null, null);
            level.addFreshEntity(stray);
            made.add(stray);
            check(h, free(stray), "a summoned mob outside the ritual stays free");
            // config off: Eidolon's behaviour
            try {
                EUConfig.SUMMON_RITUALS_ENTHRALL.set(false);
                try {
                    new SummonRitual(EntityType.SHEEP, 1).start(level, pos);
                    var sheep = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class, new AABB(pos).inflate(4));
                    made.addAll(sheep);
                    check(h, sheep.size() == 1 && free(sheep.get(0)), "thralls.summonRitualsEnthrall = false: the sheep stays free");
                } finally {
                    EUConfig.SUMMON_RITUALS_ENTHRALL.set(true);
                }
            } catch (IllegalStateException e) {
                EidolonUnchained.LOGGER.warn("gametest: config not settable here, skipped the summonRitualsEnthrall=false check: {}", e.toString());
            }
            h.succeed();
        } finally {
            EUConfig.SUMMON_RITUALS_ENTHRALL.clearCache();
            for (var e : made) e.discard();
            Patrons.setReputation(p, god, 0);
            leave(p);
        }
    }

    // ---- 9. thrall gear ----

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

    /** Right-click gives gear to its slot (shield off hand, weapon/tool main hand, armour its slot), returns what it replaces, and given gear always drops. */
    private static void gearGiveReplaceDrop(GameTestHelper h) {
        var p = survivor(h);
        var level = h.getLevel();
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var copy = EntityType.ZOMBIE.create(level);
        try {
            check(h, Thralls.enthrall(p, zombie), "the zombie is the player's thrall");
            check(h, zombie.getType().is(ThrallGear.HUMANOID_THRALLS), "a zombie is in #eidolonunchained:humanoid_thralls");
            var chest = new ItemStack(Items.IRON_CHESTPLATE);
            var e = click(p, zombie, chest, false);
            check(h, handled(e) && zombie.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && p.getMainHandItem().isEmpty(), "armour goes to its slot, one taken from the hand");
            check(h, handled(click(p, zombie, new ItemStack(Items.IRON_HELMET), false)) && zombie.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "a helmet to the head");
            check(h, handled(click(p, zombie, new ItemStack(Items.IRON_BOOTS), false)) && zombie.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS), "boots to the feet");
            check(h, handled(click(p, zombie, new ItemStack(Items.SHIELD), false)) && zombie.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD), "a shield to the off hand");
            check(h, handled(click(p, zombie, new ItemStack(Items.IRON_SWORD), false)) && zombie.getMainHandItem().is(Items.IRON_SWORD), "a weapon to the main hand");
            check(h, p.getInventory().items.stream().noneMatch(s -> s.is(Items.IRON_CHESTPLATE) || s.is(Items.IRON_HELMET) || s.is(Items.IRON_BOOTS) || s.is(Items.SHIELD) || s.is(Items.IRON_SWORD)),
                    "nothing replaced yet: no piece came back, holds " + p.getInventory().items.stream().filter(s -> !s.isEmpty()).toList());
            // replacing returns the old piece
            check(h, handled(click(p, zombie, new ItemStack(Items.DIAMOND_PICKAXE), false)) && zombie.getMainHandItem().is(Items.DIAMOND_PICKAXE), "a tool replaces the weapon in the main hand");
            check(h, count(p, Items.IRON_SWORD) == 1, "the replaced sword came back to the player");
            check(h, handled(click(p, zombie, new ItemStack(Items.DIAMOND_CHESTPLATE), false)) && count(p, Items.IRON_CHESTPLATE) == 1, "a replaced chestplate comes back too");
            // not gear: untouched, not handled
            var apple = new ItemStack(Items.APPLE);
            check(h, !handled(click(p, zombie, apple, false)) && p.getMainHandItem() == apple && apple.getCount() == 1, "food is not gear: nothing happens");
            check(h, !handled(click(p, zombie, new ItemStack(Items.DIRT), false)) && zombie.getMainHandItem().is(Items.DIAMOND_PICKAXE), "a block is not gear either");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            check(h, !handled(click(p, zombie, ItemStack.EMPTY, false)), "an empty hand without sneaking takes nothing");
            check(h, zombie.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "the helmet is still on");

            // given gear drops on death even without a player kill, and after a reload
            copy.load(zombie.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            copy.setUUID(java.util.UUID.randomUUID());
            copy.setPos(zombie.getX() + 3, zombie.getY(), zombie.getZ());
            level.addFreshEntity(copy);
            copy.setNoAi(true);
            var area = new AABB(zombie.blockPosition()).inflate(6);
            for (var d : level.getEntitiesOfClass(ItemEntity.class, area)) d.discard();
            zombie.kill();
            var drops = level.getEntitiesOfClass(ItemEntity.class, area).stream().map(d -> d.getItem().getItem()).toList();
            check(h, drops.containsAll(List.of(Items.DIAMOND_CHESTPLATE, Items.IRON_HELMET, Items.IRON_BOOTS, Items.SHIELD, Items.DIAMOND_PICKAXE)), "every given piece dropped, got " + drops);
            for (var d : level.getEntitiesOfClass(ItemEntity.class, area)) d.discard();
            copy.kill();
            var dropsCopy = level.getEntitiesOfClass(ItemEntity.class, area).stream().map(d -> d.getItem().getItem()).toList();
            check(h, dropsCopy.containsAll(List.of(Items.DIAMOND_CHESTPLATE, Items.IRON_HELMET, Items.IRON_BOOTS, Items.SHIELD, Items.DIAMOND_PICKAXE)), "after a reload too, got " + dropsCopy);
            h.succeed();
        } finally {
            for (var d : level.getEntitiesOfClass(ItemEntity.class, new AABB(zombie.blockPosition()).inflate(8))) d.discard();
            zombie.discard();
            copy.discard();
            leave(p);
        }
    }

    /** Sneak + empty hand takes the gear back one piece per click: armour (head to feet), then the shield, then the main hand; given back to the player. */
    private static void gearTakeOrder(GameTestHelper h) {
        var p = survivor(h);
        var level = h.getLevel();
        var skeleton = still(h, EntityType.HUSK, 2, 1, 2);
        try {
            check(h, Thralls.enthrall(p, skeleton), "the husk is the player's thrall");
            for (var s : List.of(new ItemStack(Items.IRON_BOOTS), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_HELMET),
                    new ItemStack(Items.SHIELD), new ItemStack(Items.NETHERITE_SWORD)))
                check(h, handled(click(p, skeleton, s, false)), "gave " + s.getItem());
            var order = List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.SHIELD, Items.NETHERITE_SWORD);
            for (int i = 0; i < order.size(); i++) {
                var e = click(p, skeleton, ItemStack.EMPTY, true);
                check(h, handled(e), "sneak + empty hand click " + (i + 1) + " is handled");
                check(h, count(p, order.get(i)) == 1, "click " + (i + 1) + " returned " + order.get(i) + " to the player");
                for (int j = 0; j < order.size(); j++)
                    check(h, (count(p, order.get(j)) == 1) == (j <= i), "after click " + (i + 1) + " exactly the first " + (i + 1) + " pieces are back, " + order.get(j) + " is " + count(p, order.get(j)));
            }
            check(h, !handled(click(p, skeleton, ItemStack.EMPTY, true)), "a bare thrall: nothing to take");
            for (var slot : EquipmentSlot.values()) check(h, skeleton.getItemBySlot(slot).isEmpty(), slot + " is empty");
            // what was taken back no longer drops with the thrall
            var area = new AABB(skeleton.blockPosition()).inflate(6);
            for (var d : level.getEntitiesOfClass(ItemEntity.class, area)) d.discard();
            skeleton.kill();
            check(h, level.getEntitiesOfClass(ItemEntity.class, area, d -> d.getItem().is(Items.SHIELD) || d.getItem().is(Items.NETHERITE_SWORD)).isEmpty(), "nothing it no longer wears drops");
            h.succeed();
        } finally {
            for (var d : level.getEntitiesOfClass(ItemEntity.class, new AABB(skeleton.blockPosition()).inflate(8))) d.discard();
            skeleton.discard();
            leave(p);
        }
    }

    /** Owner only, and only for the tag's mobs. */
    private static void gearOwnerAndTag(GameTestHelper h) {
        var owner = survivor(h);
        var stranger = survivor(h);
        var zombie = still(h, EntityType.ZOMBIE, 2, 1, 2);
        var wild = still(h, EntityType.ZOMBIE, 6, 1, 2);
        var cow = still(h, EntityType.COW, 2, 1, 6);
        try {
            check(h, Thralls.enthrall(owner, zombie) && Thralls.enthrall(owner, cow), "a zombie and a cow are the owner's thralls");
            var sword = new ItemStack(Items.IRON_SWORD);
            check(h, !handled(click(stranger, zombie, sword, false)) && zombie.getMainHandItem().isEmpty() && stranger.getMainHandItem() == sword, "another player cannot give gear to the thrall");
            check(h, !handled(click(stranger, zombie, ItemStack.EMPTY, true)), "nor take it");
            check(h, handled(click(owner, zombie, new ItemStack(Items.IRON_SWORD), false)), "its owner can");
            check(h, !handled(click(stranger, zombie, ItemStack.EMPTY, true)) && zombie.getMainHandItem().is(Items.IRON_SWORD), "a stranger still cannot take it");
            check(h, !handled(click(owner, wild, new ItemStack(Items.IRON_SWORD), false)) && wild.getMainHandItem().isEmpty(), "a zombie that is nobody's thrall is left alone");
            check(h, !cow.getType().is(ThrallGear.HUMANOID_THRALLS) && !handled(click(owner, cow, new ItemStack(Items.IRON_HELMET), false)) && cow.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
                    "a cow is a thrall but not in the humanoid_thralls tag: no gear");
            for (var type : List.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.ZOMBIFIED_PIGLIN, EntityType.SKELETON, EntityType.STRAY,
                    EntityType.WITHER_SKELETON, EntityType.PIGLIN, EntityType.PIGLIN_BRUTE, EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.EVOKER, EntityType.ILLUSIONER))
                check(h, type.is(ThrallGear.HUMANOID_THRALLS), type + " is in the default tag");
            check(h, !EntityType.CREEPER.is(ThrallGear.HUMANOID_THRALLS) && !EntityType.VILLAGER.is(ThrallGear.HUMANOID_THRALLS), "creepers and villagers are not");
            h.succeed();
        } finally {
            zombie.discard();
            wild.discard();
            cow.discard();
            leave(owner);
            leave(stranger);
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
