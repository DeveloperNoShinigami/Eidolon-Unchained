package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.ChantSync;
import com.bluelotuscoding.eidolonunchained.api.CasterBuilder;
import com.bluelotuscoding.eidolonunchained.api.EUApi;
import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import com.bluelotuscoding.eidolonunchained.api.ProjectileBuilder;
import com.bluelotuscoding.eidolonunchained.casting.MobCasting;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import com.bluelotuscoding.eidolonunchained.api.SignBuilder;
import com.bluelotuscoding.eidolonunchained.api.SpellBuilder;
import com.bluelotuscoding.eidolonunchained.api.SpriteSources;
import com.bluelotuscoding.eidolonunchained.api.codex.CodexDecls;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.api.RuneBuilder;
import com.bluelotuscoding.eidolonunchained.api.ScriptedSpell;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfile;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfileResolver;
import com.bluelotuscoding.eidolonunchained.casting.ChantServerEvents;
import com.bluelotuscoding.eidolonunchained.casting.MobChantGoal;
import com.bluelotuscoding.eidolonunchained.casting.PlayerChantState;
import com.bluelotuscoding.eidolonunchained.entity.ChantProjectileEntity;
import com.bluelotuscoding.eidolonunchained.entity.EUEntities;
import com.bluelotuscoding.eidolonunchained.network.ChantInputPacket;
import elucent.eidolon.api.spells.Rune;
import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.api.spells.SignSequence;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.capability.ISoul;
import elucent.eidolon.common.spell.ExecCommandSpell;
import elucent.eidolon.registries.Runes;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.registries.Spells;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraftforge.event.entity.player.PlayerEvent;
import elucent.eidolon.common.entity.SpellProjectileEntity;
import net.minecraft.world.entity.projectile.Projectile;
import java.util.function.Function;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.told;

/**
 * In-game proofs of casting and chants (Phase 3, D33-D41, D46): active chanting through the real chant-input packet
 * handler (slots, sequence, commit, wind-up, cast, mana, fizzle, idle, cancel), scripted casts that build their signs,
 * the command-chant permission gate, mob caster profiles (NBT, equipment grants, mana pool, regen), the mob chant goal
 * (build, cast, cooldown, interrupts) and spell projectiles. Uses the example pack's chants (eu_examples:shadow_bolt =
 * wicked, wicked, soul; call_storm; the clear_skies command chant) and caster profile (eu_examples:dark_caster).
 * <p>
 * Test players have no network tick, so the chant tests drive EU's own player-tick handler every game tick. The
 * script hooks (chantSign/chantMatched/chantCleared and the mob chant hooks) are wrapped once by a recorder that logs
 * per entity and still calls the KubeJS hooks; it can also cancel per entity, as a script would.
 * Tests marked optional (required = false) show a reported bug and are expected to fail until it is fixed.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class CastingGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation SHADOW_BOLT = rl("eu_examples:shadow_bolt");
    private static final ResourceLocation CALL_STORM = rl("eu_examples:call_storm");
    private static final ResourceLocation DARK_REBUKE = rl("eu_examples:dark_rebuke");
    private static final ResourceLocation DARK_CASTER = rl("eu_examples:dark_caster");
    private static final String BOLT_TEXT = "shadow bolt fizzle";       // shadow_bolt's player .cast body tells this
    private static final Sign W = Signs.WICKED_SIGN, S = Signs.SOUL_SIGN;
    private static final int IDLE_TIMEOUT = 400;
    // the option examples (testpack/kubejs/**/casting_options.js, copied into run/kubejs with the examples)
    private static final ResourceLocation OPT_A = rl("eu_examples:opt_a"), OPT_B = rl("eu_examples:opt_b"), OPT_C = rl("eu_examples:opt_c");
    private static final ResourceLocation OPT_GATE = rl("eu_examples:opt_gate"), OPT_MOB = rl("eu_examples:opt_mob"), OPT_MOB2 = rl("eu_examples:opt_mob2");
    private static final ResourceLocation OPT_NOMOB = rl("eu_examples:opt_nomob"), OPT_NORECIPE = rl("eu_examples:opt_norecipe");
    private static final ResourceLocation OPT_THROWS = rl("eu_examples:opt_throws"), OPT_NETHER = rl("eu_examples:opt_nether");
    private static final ResourceLocation OPT_SHORT = rl("eu_examples:opt_short"), OPT_LONG = rl("eu_examples:opt_long");
    private static final ResourceLocation OPT_CASTER = rl("eu_examples:opt_caster"), OPT_CLAMPED = rl("eu_examples:opt_caster_clamped"), OPT_ALLIES = rl("eu_examples:opt_caster_allies");
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity"), GRAVE_CURSE = rl("eu_examples:grave_curse"), DARK = rl("eidolon:dark");

    public CastingGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("casting", "chant.registry_and_sync", 100, true, CastingGameTests::registryAndSync));
        t.add(test("casting", "chant.slots_assign_persist", 100, true, CastingGameTests::slotsAssignPersist));
        t.add(test("casting", "chant.sequence_casts_and_spends_mana", 120, true, CastingGameTests::sequenceCasts));
        t.add(test("casting", "chant.fizzle_when_no_chant_starts_so", 100, true, CastingGameTests::fizzleNoPrefix));
        t.add(test("casting", "chant.idle_fizzle", IDLE_TIMEOUT, true, CastingGameTests::idleFizzle));
        t.add(test("casting", "chant.clear_and_busy", 160, true, CastingGameTests::clearAndBusy));
        t.add(test("casting", "chant.hooks_cancel", 240, true, CastingGameTests::hooksCancel));
        t.add(test("casting", "chant.scripted_cast_builds_signs", 240, true, CastingGameTests::scriptedCastBuilds));
        t.add(test("casting", "chant.scripted_can_cast_and_mana_check", 100, true, CastingGameTests::scriptedCanCast));
        t.add(test("casting", "chant.logout_forgets_state", 100, true, CastingGameTests::logoutForgets));
        t.add(test("casting", "mob.profile_resolution", 100, true, CastingGameTests::mobProfileResolution));
        t.add(test("casting", "mob.equipment_grant", 100, true, CastingGameTests::mobEquipmentGrant));
        t.add(test("casting", "mob.mana_regen", 100, true, CastingGameTests::mobRegen));
        t.add(test("casting", "mob.goal_builds_and_casts", 100, true, CastingGameTests::mobGoalCasts));
        t.add(test("casting", "mob.goal_interrupts", 100, true, CastingGameTests::mobGoalInterrupts));
        t.add(test("casting", "projectile.builder", 100, true, CastingGameTests::projectileBuilder));
        // optional: each shows one reported bug and fails until it is fixed
        t.add(test("casting", "bug.cmd_assign_reports_failure", 100, false, CastingGameTests::cmdAssignReportsFailure));
        t.add(test("casting", "bug.legacy_spells_nbt_key", 100, false, CastingGameTests::legacySpellsKey));
        t.add(test("casting", "bug.mob_sign_delay_gap", 100, true, CastingGameTests::bugSignDelayGap));
        t.add(test("casting", "bug.mob_cancelled_chant_retries_at_once", 100, true, CastingGameTests::bugCancelledRetry));
        t.add(test("casting", "bug.projectile_pierce_hits_once", 100, true, CastingGameTests::bugPierceOnce));
        t.add(test("casting", "bug.caster_error_names_chants", 100, true, CastingGameTests::bugCasterMessage));
        // ---- option coverage (testpack/kubejs/**/casting_options.js declares what the older examples do not) ----
        t.add(test("casting", "sign.builder_options", 100, true, CastingGameTests::signOptions));
        t.add(test("casting", "rune.builder_options", 100, true, CastingGameTests::runeOptions));
        t.add(test("casting", "chant.builder_options", 100, true, CastingGameTests::chantOptions));
        t.add(test("casting", "chant.player_gates", 100, true, CastingGameTests::playerGates));
        t.add(test("casting_goblet", "chant.goblet", 100, true, CastingGameTests::chantGoblet));
        t.add(test("casting", "chant.script_errors_are_contained", 100, true, CastingGameTests::scriptErrors));
        t.add(test("casting", "chant.helper_api", 120, true, CastingGameTests::helperApi));
        t.add(test("casting", "chant.respawn_and_logout_mid_chant", 100, true, CastingGameTests::respawnLogout));
        t.add(test("casting", "caster.builder_options", 100, true, CastingGameTests::casterOptions));
        t.add(test("casting", "caster.builder_errors", 100, true, CastingGameTests::casterErrors));
        t.add(test("casting", "mob.resolver_nbt_keys", 100, true, CastingGameTests::resolverKeys));
        t.add(test("casting", "mob.resolver_grants", 100, true, CastingGameTests::resolverGrants));
        t.add(test("casting", "mob.deity_makes_patron", 100, true, CastingGameTests::mobDeityPatron));
        t.add(test("casting", "mob.range_sight_and_sign_delay", 100, true, CastingGameTests::rangeAndSight));
        t.add(test("casting", "mob.rotation_cooldown_interval", 100, true, CastingGameTests::mobRotation));
        t.add(test("casting", "mob.skipped_and_gated_chants", 100, true, CastingGameTests::mobGates));
        t.add(test("casting", "mob.goal_finish_reasons", 100, true, CastingGameTests::goalFinishReasons));
        t.add(test("casting", "mob.suppress_melee_flags", 100, true, CastingGameTests::suppressFlags));
        t.add(test("casting", "mob.mana_regen_zero_profile", 100, true, CastingGameTests::regenZeroProfile));
        t.add(test("casting", "projectile.defaults_and_overloads", 100, true, CastingGameTests::projectileDefaults));
        t.add(test("casting", "projectile.gravity_homing_pierce", 100, true, CastingGameTests::projectileFlight));
        t.add(test("casting", "projectile.block_hit", 100, true, CastingGameTests::projectileBlockHit));
        t.add(test("casting", "projectile.entity_paths", 100, true, CastingGameTests::projectileEntityPaths));
        t.add(test("casting", "cmd.chant_slots_clear_and_errors", 100, true, CastingGameTests::cmdChant));
        t.add(test("casting", "cmd.mana_on_mobs_and_permission", 100, true, CastingGameTests::cmdManaMobs));
        // each config value in its own batch: tests of one batch run side by side, a config value is global
        t.add(test("casting_cfg_len", "chant.max_length_config", 100, true, CastingGameTests::cfgMaxLength));
        t.add(test("casting_cfg_commit", "chant.commit_delay_config", 100, true, CastingGameTests::cfgCommitDelay));
        t.add(test("casting_cfg_commit0", "chant.commit_delay_zero", 100, true, CastingGameTests::cfgCommitZero));
        t.add(test("casting_cfg_build", "chant.build_delay_config", 160, true, CastingGameTests::cfgBuildDelay));
        t.add(test("casting_cfg_interrupt", "mob.interrupt_fraction_config", 100, true, CastingGameTests::cfgInterrupt));
        t.add(test("casting_cfg_mana", "mob.default_mana_config", 160, true, CastingGameTests::cfgMobMana));
        // own batch: a nearest_player caster scans for players, other tests' players nearby would be noise
        t.add(test("casting_policy", "mob.target_policies", 100, true, CastingGameTests::targetPolicies));
        // own batch: changes the commandChantPermissionLevel config while it runs
        t.add(test("casting_config", "chant.command_chant_permission", 100, true, CastingGameTests::commandChantPermission));
        // own batch: real mob AI (other tests' players nearby would be noise)
        t.add(test("casting_ai", "mob.ai_skeleton_casts", 240, true, h -> aiCasts(h, EntityType.SKELETON)));
        t.add(test("casting_ai", "bug.ai_melee_mob_casts", 240, false, h -> aiCasts(h, EntityType.HUSK)));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, int timeout, boolean required, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, timeout, 0, required,
                h -> { hook(); fn.accept(h); });
    }

    // ---- registry and chant recipe sync ----

    private static void registryAndSync(GameTestHelper h) {
        var bolt = Spells.find(SHADOW_BOLT);
        check(h, bolt instanceof ScriptedSpell, "shadow_bolt is a scripted chant");
        var ss = (ScriptedSpell) bolt;
        check(h, ids(ChantSync.sequenceOf(SHADOW_BOLT)).equals(List.of("eidolon:wicked", "eidolon:wicked", "eidolon:soul")),
                "shadow_bolt takes its signs from its chant recipe, got " + ids(ChantSync.sequenceOf(SHADOW_BOLT)));
        check(h, ss.matches(new SignSequence(W, W, S)) && !ss.matches(new SignSequence(W, W)), "the chant matches exactly its recipe's signs");
        check(h, Spells.find(new SignSequence(W, W, S), h.getLevel()) == bolt, "wicked, wicked, soul resolves to shadow_bolt");
        check(h, ChantSync.hasLongerSequenceStartingWith(List.of(W, W)), "a longer chant starts wicked, wicked");
        check(h, ChantSync.sequenceOf(rl("eu_examples:no_such_chant")).isEmpty(), "no recipe: no signs");
        check(h, ss.hasMobPath() && ((ScriptedSpell) Spells.find(DARK_REBUKE)).hasMobPath(), "the example chants have a mob path (targetCast)");
        check(h, Signs.find(rl("eu_examples:storm")) != null, "the scripted sign eu_examples:storm is registered");
        var rune = Runes.find(rl("eu_examples:tempest"));
        check(h, rune instanceof RuneBuilder.ScriptedRune && rune.doEffect(new SignSequence(W)) == Rune.RuneResult.PASS, "the scripted rune is registered and passes");
        var prof = CasterProfile.find(DARK_CASTER);
        check(h, prof != null, "caster profile dark_caster is registered");
        check(h, prof.spells.equals(List.of(SHADOW_BOLT)) && prof.maxMana == 40 && prof.regenPerSecond == 2 && prof.castInterval == 80
                && prof.signDelay == 10 && prof.minRange == 3 && prof.maxRange == 16 && prof.requireLineOfSight
                && rl("eidolon:dark").equals(prof.deity) && prof.targetPolicy == CasterProfile.TargetPolicy.ATTACK_TARGET, "dark_caster has the example's settings");
        check(h, rl("eidolonunchained:chant_projectile").equals(ForgeRegistries.ENTITY_TYPES.getKey(EUEntities.CHANT_PROJECTILE.get())), "the chant projectile entity is registered");
        h.succeed();
    }

    // ---- player chanting ----

    private static void slotsAssignPersist(GameTestHelper h) {
        var p = player(h);
        try {
            KnowledgeUtil.grantSign(p, W);
            input(h, p, ChantInputPacket.assign(3, "eidolon:wicked"));
            check(h, slot(p, 3).equals("eidolon:wicked"), "ASSIGN puts a known sign in slot 3");
            var root = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(PlayerChantState.NBT_ROOT);
            check(h, root.getInt("v") == 1 && root.getList("chant_slots", Tag.TAG_STRING).getString(3).equals("eidolon:wicked"),
                    "slots are saved, versioned, in the player's persisted NBT");
            input(h, p, ChantInputPacket.assign(4, "eidolon:no_such_sign"));
            check(h, slot(p, 4).isEmpty(), "an unknown sign id is not assigned");
            var unknown = unknownSign(p);
            if (unknown != null) {
                input(h, p, ChantInputPacket.assign(4, unknown.getRegistryName().toString()));
                check(h, slot(p, 4).isEmpty(), "a sign the player does not know is not assigned (" + unknown.getRegistryName() + ")");
            }
            input(h, p, ChantInputPacket.assign(9, "eidolon:wicked"));
            input(h, p, ChantInputPacket.assign(-1, "eidolon:wicked"));
            input(h, p, ChantInputPacket.sign(42));
            check(h, PlayerChantState.of(p).slotIds().size() == PlayerChantState.SLOTS && PlayerChantState.of(p).sequence().isEmpty(), "out-of-range slots are ignored");
            input(h, p, new ChantInputPacket(ChantInputPacket.Action.UNASSIGN, 3, ""));
            check(h, slot(p, 3).isEmpty(), "UNASSIGN clears the slot");
            input(h, p, ChantInputPacket.assign(5, "eidolon:wicked"));
            PlayerChantState.forget(p.getUUID());
            check(h, slot(p, 5).equals("eidolon:wicked"), "a new chant state (relog) reads the saved slots back");
            check(h, command(p, "eu chant assign 7 eidolon:wicked") == 1 && slot(p, 6).equals("eidolon:wicked"), "/eu chant assign 7 fills slot 7 (index 6)");
            check(h, command(p, "eu chant unassign 7") == 1 && slot(p, 6).isEmpty(), "/eu chant unassign 7 clears it");
            check(h, command(p, "eu chant assign 10 eidolon:wicked") == 0, "/eu chant assign 10 is out of range");
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    private static void sequenceCasts(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        var bolt = Spells.find(SHADOW_BOLT);
        var st = PlayerChantState.of(p);
        guard(done, () -> {
            check(h, bolt.getDelay() > 0, "shadow_bolt has a wind-up (delay > 0)");
            input(h, p, ChantInputPacket.assign(0, "eidolon:wicked"));
            input(h, p, ChantInputPacket.assign(2, "eidolon:soul"));
            told(p);
            input(h, p, ChantInputPacket.sign(0));
            check(h, ids(st.sequence()).equals(List.of("eidolon:wicked")) && st.resolved() == null && !st.isBusy(), "slot 1 adds wicked; nothing resolves yet");
            check(h, logged(p).contains("sign:eidolon:wicked"), "the chantSign hook saw the sign");
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.sequence().size() == 2 && !st.isBusy(), "wicked, wicked waits: a longer chant starts that way");
            input(h, p, ChantInputPacket.sign(2));
            check(h, logged(p).contains("matched:[eidolon:wicked, eidolon:wicked, eidolon:soul]"), "the chantMatched hook saw the full chant, got " + logged(p));
            boolean longer = ChantSync.hasLongerSequenceStartingWith(List.of(W, W, S));
            if (!longer) check(h, st.isWinding() && st.sequence().isEmpty(), "no longer chant: the match goes straight into the wind-up");
            after(h, commit(longer) + bolt.getDelay() + 3, done, () -> {
                check(h, !st.isBusy(), "the wind-up ended");
                check(h, logged(p).contains("pre:" + SHADOW_BOLT) && logged(p).contains("post:" + SHADOW_BOLT), "Eidolon's SpellCastEvent.Pre and Post fired");
                check(h, near(mana(p), 100 - bolt.getCost()), "the chant spent its mana: expected " + (100 - bolt.getCost()) + ", got " + mana(p));
                check(h, told(p).stream().anyMatch(l -> l.contains(BOLT_TEXT)), "the chant's .cast body ran on the server");
                done.run();
                h.succeed();
            });
        });
    }

    private static void fizzleNoPrefix(GameTestHelper h) {
        var p = chanter(h);
        try {
            Sign lone = null;
            for (var s : Signs.getSigns())
                if (Spells.find(new SignSequence(s), h.getLevel()) == null && !ChantSync.hasLongerSequenceStartingWith(List.of(s))) { lone = s; break; }
            check(h, lone != null, "some sign starts no chant");
            KnowledgeUtil.grantSign(p, lone);
            input(h, p, ChantInputPacket.assign(4, lone.getRegistryName().toString()));
            input(h, p, ChantInputPacket.sign(4));
            var st = PlayerChantState.of(p);
            check(h, st.sequence().isEmpty() && !st.isBusy(), lone.getRegistryName() + " starts no chant: it fizzles at once");
            check(h, logged(p).contains("cleared"), "the chantCleared hook fired");
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    private static void idleFizzle(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        var st = PlayerChantState.of(p);
        int idle = EUConfig.CHANT_IDLE_CLEAR_SECONDS.get() * 20;
        guard(done, () -> {
            check(h, idle + 20 < IDLE_TIMEOUT, "config chantIdleClearSeconds fits the test timeout");
            input(h, p, ChantInputPacket.assign(0, "eidolon:wicked"));
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.sequence().size() == 1, "wicked is chanted (a longer chant starts with it)");
            after(h, idle - 10, done, () -> check(h, st.sequence().size() == 1, "the sequence waits before the idle time"));
            after(h, idle + 5, done, () -> {
                check(h, st.sequence().isEmpty(), "after chantIdleClearSeconds without input the sequence fizzled");
                check(h, logged(p).contains("cleared"), "the chantCleared hook fired");
                done.run();
                h.succeed();
            });
        });
    }

    private static void clearAndBusy(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        var bolt = Spells.find(SHADOW_BOLT);
        var st = PlayerChantState.of(p);
        guard(done, () -> {
            check(h, bolt.getDelay() > 1, "shadow_bolt has a wind-up");
            input(h, p, ChantInputPacket.assign(0, "eidolon:wicked"));
            input(h, p, ChantInputPacket.assign(2, "eidolon:soul"));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.clear());
            check(h, st.sequence().isEmpty() && logged(p).contains("cleared"), "the cancel key clears the sequence");
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(2));
            after(h, commit(ChantSync.hasLongerSequenceStartingWith(List.of(W, W, S))) + 1, done, () -> {
                check(h, st.isWinding(), "the chant is winding up");
                input(h, p, ChantInputPacket.sign(0));
                check(h, st.sequence().isEmpty() && st.isWinding(), "signs pressed during the wind-up are ignored");
                input(h, p, ChantInputPacket.clear());
                check(h, !st.isBusy(), "the cancel key stops the wind-up");
                after(h, bolt.getDelay() + 3, done, () -> {
                    check(h, !logged(p).contains("post:" + SHADOW_BOLT), "a cancelled wind-up casts nothing");
                    check(h, near(mana(p), 100), "and spends no mana, got " + mana(p));
                    done.run();
                    h.succeed();
                });
            });
        });
    }

    private static void hooksCancel(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        var bolt = Spells.find(SHADOW_BOLT);
        var st = PlayerChantState.of(p);
        String id = p.getUUID().toString();
        guard(done, () -> {
            input(h, p, ChantInputPacket.assign(0, "eidolon:wicked"));
            input(h, p, ChantInputPacket.assign(2, "eidolon:soul"));
            CANCEL.add(id + "/sign");
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.sequence().isEmpty(), "a cancelled chantSign adds no sign");
            CANCEL.remove(id + "/sign");
            CANCEL.add(id + "/matched");
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(2));
            after(h, commit(ChantSync.hasLongerSequenceStartingWith(List.of(W, W, S))) + 2, done, () -> {
                check(h, logged(p).contains("matched_cancelled") && !st.isBusy() && st.sequence().isEmpty(), "a cancelled chantMatched clears the chant before the wind-up");
                check(h, logged(p).contains("cleared"), "and fires chantCleared");
                CANCEL.remove(id + "/matched");
                CANCEL.add(id + "/pre");
                check(h, st.castSpell(bolt, ChantSync.sequenceOf(SHADOW_BOLT)), "a scripted cast starts");
                after(h, window(bolt), done, () -> {
                    check(h, logged(p).contains("pre_cancelled:" + SHADOW_BOLT) && !st.isBusy(), "SpellCastEvent.Pre (chantCast) was cancelled at release");
                    check(h, !logged(p).contains("post:" + SHADOW_BOLT) && near(mana(p), 100), "a cancelled cast neither casts nor spends mana, mana " + mana(p));
                    done.run();
                    h.succeed();
                });
            });
        });
    }

    private static void scriptedCastBuilds(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        setMana(p, 100, 100);
        tickChant(h, p);
        Runnable done = () -> cleanup(p);
        var bolt = Spells.find(SHADOW_BOLT);
        var signs = ChantSync.sequenceOf(SHADOW_BOLT);
        var st = PlayerChantState.of(p);
        int build = EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS.get();
        int[] ran = {0};
        guard(done, () -> {
            told(p);
            check(h, st.castSpell(bolt, signs), "castSpell starts (the player need not know the signs)");
            check(h, st.isBusy() && ids(st.sequence()).equals(List.of("eidolon:wicked")), "the first sign shows at once, got " + ids(st.sequence()));
            check(h, !st.castSpell(bolt, signs), "a second cast is refused while one builds");
            st.addSign(S);
            check(h, st.sequence().size() == 1, "chanted signs are ignored while a cast builds");
            if (build >= 2 && bolt.getDelay() >= 4)
                after(h, signs.size() * build + 2L, done, () -> check(h, st.isWinding(), "all signs shown, the chant winds up"));
            after(h, window(bolt), done, () -> {
                check(h, !st.isBusy() && logged(p).contains("post:" + SHADOW_BOLT), "the built chant was cast (SpellCastEvent.Post)");
                check(h, near(mana(p), 100 - bolt.getCost()), "it spent its mana, got " + mana(p));
                check(h, told(p).stream().anyMatch(l -> l.contains(BOLT_TEXT)), "its .cast body ran");
                // with an action (Deity's Protection's path): the action replaces the player cast
                check(h, st.castSpell(bolt, signs, () -> ran[0]++), "castSpell with an action starts");
                after(h, window(bolt), done, () -> {
                    check(h, ran[0] == 1 && !st.isBusy(), "the action ran once at release, ran " + ran[0]);
                    check(h, Collections.frequency(logged(p), "post:" + SHADOW_BOLT) == 1, "the action path does not run the player cast");
                    check(h, near(mana(p), 100 - bolt.getCost()), "and spends no player mana, got " + mana(p));
                    done.run();
                    h.succeed();
                });
            });
        });
    }

    private static void scriptedCanCast(GameTestHelper h) {
        var p = chanter(h);
        try {
            var level = h.getLevel();
            var pos = p.blockPosition();
            var storm = (ScriptedSpell) Spells.find(CALL_STORM);
            var bolt = Spells.find(SHADOW_BOLT);
            var seq = new SignSequence(W, W, S);
            check(h, storm.canCast(level, pos, p) == level.isRaining(), "survival: call_storm's script canCast needs rain");
            p.setGameMode(GameType.CREATIVE);
            check(h, storm.canCast(level, pos, p), "creative: call_storm's canCast allows it");
            p.setGameMode(GameType.SURVIVAL);
            setMana(p, 100, 0);
            check(h, bolt.getCost() <= 0 || !bolt.canCast(level, pos, p, seq), "no mana: Eidolon's mana check refuses the chant");
            setMana(p, 100, bolt.getCost());
            check(h, bolt.canCast(level, pos, p, seq), "exactly enough mana: castable");
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    private static void logoutForgets(GameTestHelper h) {
        var p = player(h);
        try {
            PlayerChantState.of(p).assign(0, null);
            check(h, PlayerChantState.peek(p.getUUID()) != null, "the player has a chant state");
            leave(p);
            check(h, PlayerChantState.peek(p.getUUID()) == null, "logging out forgets it (no per-player leak)");
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    private static void commandChantPermission(GameTestHelper h) {
        var p = chanter(h);
        var level = h.getLevel();
        int old = EUConfig.COMMAND_CHANT_PERMISSION_LEVEL.get();
        try {
            var seq = new SignSequence(Signs.SACRED_SIGN, Signs.SACRED_SIGN, Signs.FLAME_SIGN);
            var spell = Spells.find(seq, level);
            check(h, spell instanceof ExecCommandSpell, "sacred, sacred, flame is the example command chant clear_skies, got " + (spell == null ? null : spell.getRegistryName()));
            var pos = p.blockPosition();
            EUGameTests.cfg(EUConfig.COMMAND_CHANT_PERMISSION_LEVEL, 0);
            check(h, spell.canCast(level, pos, p, seq), "level 0 (D34 default): anyone may chant it");
            EUGameTests.cfg(EUConfig.COMMAND_CHANT_PERMISSION_LEVEL, 2);
            check(h, !p.hasPermissions(2), "the test player is no operator");
            told(p);
            check(h, !spell.canCast(level, pos, p, seq), "level 2: a non-operator's command chant is cancelled on SpellCastEvent.Pre");
            check(h, told(p).stream().anyMatch(l -> l.contains("command chants need a higher permission level") || l.contains("eidolonunchained.chant.command_not_permitted")),
                    "the chanter is told why");
            var fake = FakePlayerFactory.getMinecraft(level);
            setMana(fake, 100, 100);
            check(h, spell.canCast(level, pos, fake, seq), "machine casts (fake players) are not gated");
            check(h, Spells.find(SHADOW_BOLT).canCast(level, pos, p, new SignSequence(W, W, S)), "a non-command chant is never gated");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.COMMAND_CHANT_PERMISSION_LEVEL, old);
            cleanup(p);
        }
    }

    // ---- mob casters ----

    private static void mobProfileResolution(GameTestHelper h) {
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        try {
            float base = EUConfig.MOB_DEFAULT_MAX_MANA.get().floatValue();
            check(h, CasterProfileResolver.cached(husk) == null && chantGoal(husk) == null, "a plain mob is no caster");
            check(h, near(maxMana(husk), base), "every mob has the default mana pool (C5), got " + maxMana(husk));
            var helper = EUApi.caster(husk);
            helper.setProfile(DARK_CASTER.toString());
            check(h, helper.isCaster() && helper.chants().equals(List.of(SHADOW_BOLT.toString())), "setProfile makes it a dark_caster");
            check(h, chantGoal(husk) != null, "the chant goal was added");
            check(h, near(maxMana(husk), 40) && near(mana(husk), 40), "its mana pool is the profile's, filled; got " + mana(husk) + "/" + maxMana(husk));
            var root = husk.getPersistentData().getCompound(CasterProfileResolver.ROOT);
            check(h, root.getInt("v") == 1 && root.getCompound("caster").getString("profile").equals(DARK_CASTER.toString()), "the profile reference is saved on the entity, versioned");
            var caster = root.getCompound("caster");
            caster.putFloat("max_mana", 60);
            caster.putInt("cast_interval", 20);
            caster.putString("target", "nearest_player");
            helper.refresh();
            var prof = helper.profile();
            check(h, prof.maxMana == 60 && prof.castInterval == 20 && prof.targetPolicy == CasterProfile.TargetPolicy.NEAREST_PLAYER && prof.signDelay == 10,
                    "entity NBT overrides the profile, the rest stays the profile's");
            check(h, near(maxMana(husk), 60), "the mana pool follows the override");
            helper.grantChant(DARK_REBUKE.toString());
            check(h, helper.chants().equals(List.of(SHADOW_BOLT.toString(), DARK_REBUKE.toString())), "grantChant adds to the rotation, got " + helper.chants());
            helper.clearProfile();
            check(h, helper.isCaster() && helper.chants().equals(List.of(DARK_REBUKE.toString())), "without the profile the mob keeps its own chant, got " + helper.chants());
            husk.getPersistentData().remove(CasterProfileResolver.ROOT);
            helper.refresh();
            check(h, !helper.isCaster() && chantGoal(husk) == null && near(maxMana(husk), base), "no sources left: a plain mob again, goal removed, default pool");
            boolean threw = false;
            try {
                EUApi.caster(EntityType.ARMOR_STAND.create(h.getLevel()));
            } catch (IllegalArgumentException e) {
                threw = true;
            }
            check(h, threw, "caster(entity) refuses a non-mob");
            h.succeed();
        } finally {
            husk.discard();
        }
    }

    private static void mobEquipmentGrant(GameTestHelper h) {
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        Runnable done = husk::discard;
        guard(done, () -> {
            var stick = new ItemStack(Items.STICK);
            CasterProfileResolver.writeGrant(stick, DARK_CASTER, List.of(), null);
            stick.getTag().getCompound(CasterProfileResolver.ROOT).getCompound("caster_grant").putFloat("max_mana_add", 20);
            check(h, CasterProfileResolver.grantOf(stick) != null, "the item carries a caster grant");
            husk.setItemSlot(EquipmentSlot.MAINHAND, stick);
            after(h, 3, done, () -> {
                var prof = CasterProfileResolver.cached(husk);
                check(h, prof != null && prof.spells.equals(List.of(SHADOW_BOLT)), "holding the item makes the mob a caster (LivingEquipmentChangeEvent)");
                check(h, prof.maxMana == 60 && near(maxMana(husk), 60), "max_mana_add raises the pool to 60, got " + prof.maxMana);
                check(h, chantGoal(husk) != null, "the chant goal was added");
                husk.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                after(h, 3, done, () -> {
                    check(h, CasterProfileResolver.cached(husk) == null && chantGoal(husk) == null, "dropping the item ends the caster");
                    check(h, near(maxMana(husk), EUConfig.MOB_DEFAULT_MAX_MANA.get().floatValue()), "back to the default pool");
                    done.run();
                    h.succeed();
                });
            });
        });
    }

    private static void mobRegen(GameTestHelper h) {
        var caster = noAi(h, EntityType.HUSK, 2, 1, 7);
        var plain = noAi(h, EntityType.HUSK, 6, 1, 7);
        Runnable done = () -> { caster.discard(); plain.discard(); };
        guard(done, () -> {
            EUApi.caster(caster).setProfile(DARK_CASTER.toString());
            setMana(caster, 40, 0);
            setMana(plain, EUConfig.MOB_DEFAULT_MAX_MANA.get().floatValue(), 0);
            float regen = EUConfig.MOB_DEFAULT_MANA_REGEN.get().floatValue();
            after(h, 25, done, () -> {
                check(h, mana(caster) > 0 && mana(caster) <= 4.01, "the caster regenerates 2 per second (one or two steps in 25 ticks), got " + mana(caster));
                if (regen > 0) check(h, mana(plain) > 0 && mana(plain) <= 2 * regen + 0.01, "a plain mob regenerates the default rate, got " + mana(plain));
                done.run();
                h.succeed();
            });
        });
    }

    private static void mobGoalCasts(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 8);
        try {
            var bolt = Spells.find(SHADOW_BOLT);
            EUApi.caster(husk).setProfile(DARK_CASTER.toString());
            husk.setTarget(p);
            var goal = chantGoal(husk);
            check(h, goal != null, "the caster has the chant goal");
            setMana(husk, 40, 0);
            check(h, !goal.canUse(), "without mana the mob does not start the chant");
            setMana(husk, 40, 40);
            check(h, goal.canUse(), "target in range and sight, mana ready: the chant starts");
            goal.start();
            check(h, logged(husk).contains("mob_started:" + SHADOW_BOLT), "mobChantStarted hook fired");
            for (int n = 0; goal.canContinueToUse() && n < 200; n++) goal.tick();
            goal.stop();
            var log = logged(husk);
            var signs = log.stream().filter(s -> s.startsWith("mob_sign:")).toList();
            check(h, signs.equals(List.of("mob_sign:eidolon:wicked", "mob_sign:eidolon:wicked", "mob_sign:eidolon:soul")), "the mob built the chant sign by sign, got " + signs);
            check(h, log.contains("mob_cast:" + SHADOW_BOLT) && log.stream().noneMatch(s -> s.startsWith("mob_interrupted")), "then cast it, uninterrupted: " + log);
            check(h, near(mana(husk), 40 - bolt.getCost()), "the mob paid the chant's mana, got " + mana(husk));
            var shots = h.getLevel().getEntities(EUEntities.CHANT_PROJECTILE.get(), husk.getBoundingBox().inflate(3), e -> e.getOwner() == husk);
            check(h, shots.size() == 1 && SHADOW_BOLT.toString().equals(shots.get(0).getChantId()) && shots.get(0).getColor() == ((90 << 16) | (30 << 8) | 140),
                    "the mob path (targetCast) shot one tagged chant projectile owned by the mob, got " + shots.size());
            shots.forEach(Entity::discard);
            check(h, !goal.canUse(), "castInterval: no new chant right after a cast");
            h.succeed();
        } finally {
            husk.discard();
            cleanup(p);
        }
    }

    private static void mobGoalInterrupts(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 8);
        try {
            EUApi.caster(husk).setProfile(DARK_CASTER.toString());
            husk.setTarget(p);
            setMana(husk, 40, 40);
            var goal = chantGoal(husk);
            var src = p.damageSources().playerAttack(p);
            double frac = EUConfig.MOB_CHANT_INTERRUPT_FRACTION.get();
            float threshold = (float) (husk.getMaxHealth() * frac);
            check(h, goal.canUse(), "the chant starts");
            goal.start();
            goal.tick();
            check(h, logged(husk).stream().filter(s -> s.startsWith("mob_sign:")).count() == 1, "the first sign is built");
            if (frac > 0 && frac <= 1) {
                husk.hurt(src, Math.min(1f, threshold / 2));
                check(h, goal.canContinueToUse(), "a small hit does not interrupt");
            }
            if (frac <= 1) {
                husk.invulnerableTime = 0;
                husk.hurt(src, threshold + 1);
                check(h, !goal.canContinueToUse(), "a hit of >= " + frac + " of max health interrupts (D34)");
                goal.stop();
                check(h, logged(husk).contains("mob_interrupted:hit"), "mobChantInterrupted with reason 'hit'");
                check(h, near(mana(husk), 40), "an interrupted chant costs no mana");
            }
            husk.setHealth(husk.getMaxHealth());
            check(h, goal.canUse(), "the mob may start again");
            goal.start();
            goal.tick();
            var home = p.position();
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 30);   // well beyond the profile's max range 16, wherever the player stood
            check(h, !goal.canContinueToUse(), "the target out of range ends the chant (distance " + husk.distanceTo(p) + ", husk target " + husk.getTarget() + ")");
            goal.stop();
            check(h, logged(husk).contains("mob_interrupted:target_lost"), "reason 'target_lost'");
            p.teleportTo(home.x, home.y, home.z);
            CANCEL.add(husk.getUUID() + "/mob_cast");
            check(h, goal.canUse(), "a third chant starts");
            goal.start();
            for (int n = 0; goal.canContinueToUse() && n < 200; n++) goal.tick();
            goal.stop();
            check(h, logged(husk).contains("mob_cast_cancelled") && logged(husk).contains("mob_interrupted:cancelled"), "a cancelled mobChantCast ends as 'cancelled'");
            check(h, near(mana(husk), 40), "and costs no mana, got " + mana(husk));
            h.succeed();
        } finally {
            husk.discard();
            cleanup(p);
        }
    }

    /** Real AI: a caster with an attack target casts on its own. A husk's melee goal (priority 2) shows the reported bug. */
    private static <E extends Mob> void aiCasts(GameTestHelper h, EntityType<E> type) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var mob = h.spawn(type, new BlockPos(1, 1, 1));
        Runnable done = () -> { mob.discard(); cleanup(p); };
        guard(done, () -> {
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));   // no sunburn
            EUApi.caster(mob).setProfile(DARK_CASTER.toString());
            setMana(mob, 40, 40);
            mob.setTarget(p);
            h.runAtTickTime(239, done);
            h.succeedWhen(() -> {
                check(h, logged(mob).contains("mob_cast:" + SHADOW_BOLT), "the " + type.getDescriptionId() + " casts shadow_bolt at its attack target by itself");
                done.run();
            });
        });
    }

    // ---- projectiles ----

    private static void projectileBuilder(GameTestHelper h) {
        var p = player(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        int[] expired = {0}, hits = {0};
        LivingEntity[] hit = {null};
        guard(done, () -> {
            var e1 = EUApi.projectile(p).towards(p.getX(), p.getY() + 60, p.getZ()).speed(0.02).color(0x123456).size(0.5f).lifetime(4)
                    .chant("eu_examples:test").onExpire((l, pr, en, pos) -> expired[0]++).shoot();
            check(h, e1 instanceof ChantProjectileEntity cp && cp.getOwner() == p && cp.getColor() == 0x123456 && Math.abs(cp.getSize() - 0.5f) < 1e-4
                    && "eu_examples:test".equals(cp.getChantId()), "the scripted projectile carries owner, colour, size and chant tag");
            var e2 = EUApi.projectile(p).entity("minecraft:snowball").shoot();
            check(h, e2 instanceof Snowball sb && sb.getOwner() == p, ".entity(id) shoots that projectile type with the caster as owner");
            e2.discard();
            boolean threw = false;
            try {
                EUApi.projectile(p).entity("minecraft:no_such_entity");
            } catch (IllegalArgumentException e) {
                threw = true;
            }
            check(h, threw, "an unknown entity type is refused");
            var e3 = EUApi.projectile(p).at(husk).speed(1.0).onHit((l, pr, en, pos) -> { hits[0]++; hit[0] = en; }).shoot();
            after(h, 10, done, () -> {
                check(h, e1.isRemoved() && expired[0] == 1, "after its lifetime the projectile expired once (onExpire), expired " + expired[0]);
                check(h, hits[0] == 1 && hit[0] == husk && e3.isRemoved(), ".at(target) hit the husk once (onHit) and vanished, hits " + hits[0]);
                done.run();
                h.succeed();
            });
        });
    }

    // ---- optional: reported bugs ----

    /** /eu chant assign reports success with the slot's old sign when the new one cannot be assigned. */
    private static void cmdAssignReportsFailure(GameTestHelper h) {
        var p = player(h);
        try {
            KnowledgeUtil.grantSign(p, W);
            check(h, command(p, "eu chant assign 3 eidolon:wicked") == 1, "slot 3 = wicked");
            check(h, command(p, "eu chant assign 3 eidolon:no_such_sign") == 0, "assigning an unknown sign over it reports failure");
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    /** SCRIPT_API / D42: the resolver still reads the old {@code spells[]} key. */
    private static void legacySpellsKey(GameTestHelper h) {
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        try {
            var list = new ListTag();
            list.add(StringTag.valueOf(SHADOW_BOLT.toString()));
            var caster = new CompoundTag();
            caster.put("spells", list);
            var root = new CompoundTag();
            root.putInt("v", 1);
            root.put("caster", caster);
            husk.getPersistentData().put(CasterProfileResolver.ROOT, root);
            check(h, EUApi.caster(husk).refresh().isCaster(), "an entity with the legacy spells[] key is a caster");
            h.succeed();
        } finally {
            husk.discard();
        }
    }

    // ================= option coverage: signs, runes, chants, helper, caster profiles =================

    private static void signOptions(GameTestHelper h) {
        var a = Signs.find(OPT_A);
        var b = Signs.find(OPT_B);
        var c = Signs.find(OPT_C);
        check(h, a != null && b != null && c != null, "the option signs are registered");
        var sprite = rl("eu_examples:particle/storm_sign");
        check(h, sprite.equals(a.getSprite()) && sprite.equals(b.getSprite()) && sprite.equals(c.getSprite()), ".sprite(id) is the sign's block-atlas sprite");
        check(h, SpriteSources.all().contains(sprite), "a declared sign sprite is added to the atlas sources");
        check(h, rgbOf(a) == 0x10AA20, ".color(packed) sets the colour, got " + Integer.toHexString(rgbOf(a)));
        check(h, rgbOf(b) == ((200 << 16) | (100 << 8) | 50), ".color(r, g, b), got " + Integer.toHexString(rgbOf(b)));
        check(h, rgbOf(c) == 0x010203, ".color(r, g, b) with small channels, got " + Integer.toHexString(rgbOf(c)));
        check(h, !CodexDecls.isHidden(OPT_A) && !CodexDecls.isHidden(rl("eu_examples:storm")) && CodexDecls.isHidden(OPT_C), ".hidden() keeps only that sign off the fallback codex page");
        // the builder itself (not declarable after startup: a bare builder, no declaration)
        var sb = bare(SignBuilder.class);
        check(h, thrown(() -> sb.color(256, 0, 0)) instanceof IllegalArgumentException, "a colour channel above 255 is refused");
        check(h, thrown(() -> sb.color(0, -1, 0)) instanceof IllegalArgumentException, "a negative colour channel is refused");
        var probe = rl("eu_examples:opt_probe");
        check(h, msg(thrown(() -> register(sb, probe))).contains(".sprite"), "a sign without .sprite is refused");
        sb.sprite("storm_probe");
        check(h, rl(EidolonUnchained.MOD_ID + ":storm_probe").equals(getField(sb, "sprite")), "a bare sprite id gets this mod's namespace");
        check(h, msg(thrown(() -> register(sb, probe))).contains(".color"), "a sign without .color is refused");
        sb.color(0x445566);
        check(h, Integer.valueOf(Ids.rgb(0x445566)).equals(getField(sb, "color")) && ((int) getField(sb, "color") >>> 24) == 255, ".color(packed) is stored opaque");
        check(h, msg(thrown(() -> register(sb, rl("eu_examples:storm")))).contains("already exists"), "a sign id that exists is refused");
        h.succeed();
    }

    private static void runeOptions(GameTestHelper h) {
        var rune = Runes.find(rl("eu_examples:opt_rune"));
        var len = Runes.find(rl("eu_examples:opt_rune_len"));
        check(h, rune instanceof RuneBuilder.ScriptedRune && len instanceof RuneBuilder.ScriptedRune, "the option runes are registered");
        check(h, rl("eu_examples:rune/opt_rune").equals(rune.getSprite()), "a rune without .sprite defaults to <ns>:rune/<path>, got " + rune.getSprite());
        check(h, rl("eu_examples:rune/tempest").equals(len.getSprite()), ".sprite(id) sets it");
        check(h, SpriteSources.all().contains(rl("eu_examples:rune/opt_rune")), "the default sprite is added to the atlas sources");
        check(h, rune.doEffect(new SignSequence(W)) == Rune.RuneResult.PASS && rune.doEffect(new SignSequence(W, S)) == Rune.RuneResult.PASS, "a rune without .effect always passes");
        check(h, len.doEffect(new SignSequence(W)) == Rune.RuneResult.PASS && len.doEffect(new SignSequence(W, S)) == Rune.RuneResult.FAIL, ".effect gets the sign sequence (one sign passes, two fail)");
        // what an effect may return
        check(h, scriptedRune(s -> "pass").doEffect(new SignSequence(W)) == Rune.RuneResult.PASS, "'pass' passes");
        check(h, scriptedRune(s -> "fail").doEffect(new SignSequence(W)) == Rune.RuneResult.FAIL, "'fail' fails");
        check(h, scriptedRune(s -> "FAIL").doEffect(new SignSequence(W)) == Rune.RuneResult.FAIL, "'FAIL' fails (any case)");
        check(h, scriptedRune(s -> Boolean.TRUE).doEffect(new SignSequence(W)) == Rune.RuneResult.PASS, "true passes");
        check(h, scriptedRune(s -> Boolean.FALSE).doEffect(new SignSequence(W)) == Rune.RuneResult.FAIL, "false fails");
        check(h, scriptedRune(s -> null).doEffect(new SignSequence(W)) == Rune.RuneResult.PASS, "null passes");
        check(h, scriptedRune(s -> 5).doEffect(new SignSequence(W)) == Rune.RuneResult.PASS, "anything else passes");
        check(h, scriptedRune(s -> { throw new IllegalStateException("script boom"); }).doEffect(new SignSequence(W)) == Rune.RuneResult.FAIL, "an effect that throws fails the rune");
        var rb = bare(RuneBuilder.class, "id", rl("eu_examples:opt_probe_rune"));
        check(h, msg(thrown(() -> register(rb, rl("eu_examples:tempest")))).contains("already exists"), "a rune id that exists is refused");
        h.succeed();
    }

    private static void chantOptions(GameTestHelper h) {
        var gate = (ScriptedSpell) Spells.find(OPT_GATE);
        var mob = (ScriptedSpell) Spells.find(OPT_MOB);
        var nomob = (ScriptedSpell) Spells.find(OPT_NOMOB);
        var nether = (ScriptedSpell) Spells.find(OPT_NETHER);
        check(h, gate.getCost() == 7 && gate.getDelay() == 3, ".cost(7).delay(3), got " + gate.getCost() + "/" + gate.getDelay());
        check(h, mob.getCost() == 4 && mob.getDelay() == 0, ".delay(0) is allowed");
        check(h, nomob.getDelay() == 10 && nether.getCost() == 0, "defaults: delay 10 (Eidolon), cost 0");
        check(h, APOSTLE.equals(gate.deity()) && gate.minReputation() == 3, ".deity / .minReputation, got " + gate.deity() + "/" + gate.minReputation());
        check(h, mob.deity() == null && mob.minReputation() == 0, "no deity: free for all");
        check(h, gate.isImbuable() && gate.imbueCost() == 4 && gate.protectionCost() == 1, ".imbueCost(9) clamps to 4, .protectionCost(0) to 1; imbuable by default");
        check(h, !mob.isImbuable() && mob.imbueCost() == 1 && mob.protectionCost() == 3, ".notImbuable() / .imbueCost(1) / .protectionCost(3)");
        check(h, !gate.hasMobPath() && !nomob.hasMobPath() && mob.hasMobPath() && ((ScriptedSpell) Spells.find(OPT_NORECIPE)).hasMobPath(), "hasMobPath: .mobCast or .targetCast");
        check(h, ids(ChantSync.sequenceOf(OPT_GATE)).equals(List.of("eu_examples:opt_a", "eu_examples:opt_b", "eu_examples:opt_a")) && gate.matches(new SignSequence(Signs.find(OPT_A), Signs.find(OPT_B), Signs.find(OPT_A))),
                "the chant's signs come from its recipe, scripted signs included");
        check(h, ChantSync.sequenceOf(OPT_NORECIPE).isEmpty() && ChantSync.sequenceOf(OPT_NETHER).isEmpty(), "chants without a recipe have no signs");
        // the .requires(condition object) form: the Nether condition fails in the overworld, for players and mobs
        var level = h.getLevel();
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        try {
            check(h, !nether.requirementsMet(level, husk.blockPosition(), null, null) && !nether.canMobCast(level, husk.blockPosition(), husk, null), ".requires(conditions.dimension('minecraft:the_nether')) fails in the overworld");
            var imbuedFree = (ScriptedSpell) Spells.find(OPT_SHORT);
            check(h, imbuedFree.requirementsMet(level, husk.blockPosition(), null, null), "no .requires: always met");
        } finally {
            husk.discard();
        }
        // the builder (bare, nothing is declared): validation, clamps and register errors
        var sb = bare(SpellBuilder.class, "id", rl("eu_examples:opt_probe_spell"));
        check(h, thrown(() -> sb.cost(-1)) instanceof IllegalArgumentException, "a negative cost is refused");
        check(h, thrown(() -> sb.delay(-1)) instanceof IllegalArgumentException, "a negative delay is refused");
        sb.imbueCost(99).protectionCost(99);
        check(h, Integer.valueOf(4).equals(getField(sb, "imbueCost")) && Integer.valueOf(4).equals(getField(sb, "protectionCost")), "shard costs clamp to at most 4");
        sb.imbueCost(0).protectionCost(-5);
        check(h, Integer.valueOf(1).equals(getField(sb, "imbueCost")) && Integer.valueOf(1).equals(getField(sb, "protectionCost")), "shard costs clamp to at least 1");
        check(h, msg(thrown(() -> register(sb, rl("eu_examples:opt_probe_spell")))).contains(".cast"), "a chant without .cast is refused");
        setField(sb, "cast", (ScriptedSpell.CastAction) (l, pos, pl) -> { });
        check(h, msg(thrown(() -> register(sb, SHADOW_BOLT))).contains("already exists"), "a spell id that exists is refused");
        setField(sb, "deity", rl("eu_examples:no_such_deity"));
        check(h, msg(thrown(() -> register(sb, rl("eu_examples:opt_probe_spell")))).contains("unknown deity"), "an unknown deity is refused");
        h.succeed();
    }

    private static void playerGates(GameTestHelper h) {
        var p = chanter(h);
        try {
            var level = h.getLevel();
            var pos = p.blockPosition();
            var gate = (ScriptedSpell) Spells.find(OPT_GATE);
            var seq = new SignSequence(Signs.find(OPT_A), Signs.find(OPT_B), Signs.find(OPT_A));
            told(p);
            check(h, !gate.canCast(level, pos, p, seq), "a deity-bound chant refuses a player who did not pledge");
            check(h, has(told(p), "eidolonunchained.spell.not_follower", "does not answer those who do not follow"), "and tells them to follow the deity");
            check(h, Patrons.pledge(p, APOSTLE) == null, "pledged to the Apostle");
            check(h, EUGameTests.reputation(p, APOSTLE) < 3, "a new pledge starts below minReputation 3, got " + EUGameTests.reputation(p, APOSTLE));
            check(h, !gate.canCast(level, pos, p, seq), "pledged but devotion below .minReputation: refused");
            check(h, has(told(p), "eidolonunchained.spell.reputation_too_low", "devotion is too low"), "and told so");
            Patrons.setReputation(p, APOSTLE, 5);
            check(h, EUGameTests.reputation(p, APOSTLE) >= 3, "devotion raised, got " + EUGameTests.reputation(p, APOSTLE));
            check(h, gate.canCast(level, pos, p, seq), "pledged with enough devotion: castable");
            flag(p, "eu_opt_deny", true);
            check(h, !gate.canCast(level, pos, p, seq), "the script's canCast (false) vetoes the cast");
            unflag(p, "eu_opt_deny");
            flag(p, "eu_opt_unmet", true);
            told(p);
            check(h, !gate.canCast(level, pos, p, seq), ".requires (false) vetoes the cast");
            check(h, has(told(p), "eidolonunchained.chant.conditions_unmet", "its conditions are not met"), "and the chanter is told the conditions are unmet");
            unflag(p, "eu_opt_unmet");
            setMana(p, 100, 0);
            check(h, !gate.canCast(level, pos, p, seq), "no mana: Eidolon's mana check refuses");
            setMana(p, 100, 100);
            gate.cast(level, pos, p);
            check(h, "gate".equals(said(p, "eu_opt_cast")), "the cast body ran");
            check(h, near(mana(p), 100 - gate.getCost()), "the cast spent its cost, got " + mana(p));
            h.succeed();
        } finally {
            cleanup(p);
        }
    }

    private static void scriptErrors(GameTestHelper h) {
        var p = chanter(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        try {
            var spell = (ScriptedSpell) Spells.find(OPT_THROWS);
            var level = h.getLevel();
            check(h, !spell.canCast(level, p.blockPosition(), p), "a canCast that throws reads as false");
            float before = mana(p);
            spell.cast(level, p.blockPosition(), p);
            check(h, near(mana(p), before - spell.getCost()), "a cast that throws still spent its mana and did not crash, got " + mana(p));
            check(h, !spell.canMobCast(level, husk.blockPosition(), husk, p), "a mobCanCast that throws reads as false");
            spell.castByMob(level, husk.blockPosition(), husk, p);          // must not throw
            check(h, !spell.castAt(level, husk, p), "no targetCast: castAt is false");
            h.succeed();
        } finally {
            husk.discard();
            cleanup(p);
        }
    }

    private static void helperApi(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        var st = PlayerChantState.of(p);
        var chant = new PlayerHelper(p).chant;
        guard(done, () -> {
            chant.assign(0, "eidolon:wicked");
            check(h, chant.slots().size() == PlayerChantState.SLOTS && chant.slots().get(0).equals("eidolon:wicked"), "assign puts a known sign in slot 0; slots() lists all nine");
            chant.assign(0, null);
            check(h, chant.slots().get(0).isEmpty(), "assign(slot, null) clears the slot");
            chant.addSign("eu_examples:opt_c");
            check(h, chant.sequence().isEmpty(), "addSign ignores a sign the player does not know");
            input(h, p, ChantInputPacket.sign(5));
            check(h, st.sequence().isEmpty(), "pressing an empty slot does nothing");
            input(h, p, ChantInputPacket.assign(2, "eidolon:soul"));
            KnowledgeUtil.removeSign(p, S);
            input(h, p, ChantInputPacket.sign(2));
            check(h, st.sequence().isEmpty(), "a sign the player forgot since assigning it cannot be chanted");
            know(p, OPT_A, OPT_B, OPT_C);
            check(h, thrown(() -> chant.addSign("eidolon:no_such_sign")) instanceof IllegalArgumentException, "addSign refuses an unknown sign id");
            check(h, chant.resolved() == null && !chant.cast(), "nothing chanted: resolved() is null, cast() is false");
            chant.addSign("eu_examples:opt_c");
            check(h, chant.sequence().equals(List.of("eu_examples:opt_c")) && chant.resolved() == null, "sequence() shows the signs chanted so far");
            chant.addSign("eu_examples:opt_c");
            check(h, OPT_SHORT.toString().equals(chant.resolved()) && !st.isBusy(), "resolved() names the chant: opt_c, opt_c waits in its commit window");
            check(h, chant.cast() && st.isWinding() && chant.sequence().isEmpty(), "cast() fires now, skipping the commit window");
            check(h, !chant.cast(), "cast() is false while a chant winds up");
            after(h, 8, done, () -> {
                check(h, "short".equals(said(p, "eu_opt_cast")) && near(mana(p), 98), "the forced cast ran opt_short and spent 2 mana, got " + mana(p));
                unflag(p, "eu_opt_cast");
                chant.addSign("eu_examples:opt_c");
                chant.addSign("eu_examples:opt_c");
                input(h, p, ChantInputPacket.cast());
                check(h, st.isWinding(), "the CAST packet is the same as cast()");
                input(h, p, ChantInputPacket.clear());
                check(h, !st.isBusy(), "the cancel key stops that wind-up");
                after(h, 8, done, () -> {
                    check(h, said(p, "eu_opt_cast").isEmpty() && near(mana(p), 98), "a cancelled wind-up cast nothing, mana " + mana(p));
                    done.run();
                    h.succeed();
                });
            });
        });
    }

    private static void respawnLogout(GameTestHelper h) {
        var p = player(h);
        Runnable done = () -> cleanup(p);
        guard(done, () -> {
            KnowledgeUtil.grantSign(p, W);
            var before = PlayerChantState.of(p);
            before.assign(0, "eidolon:wicked");
            before.addSign(W);
            check(h, before.sequence().size() == 1, "a sign is chanted");
            ChantServerEvents.onRespawn(new PlayerEvent.PlayerRespawnEvent(p, false));
            var again = PlayerChantState.of(p);
            check(h, again != before && again.sequence().isEmpty(), "respawning forgets the old state (the ServerPlayer instance changes)");
            check(h, again.slotIds().get(0).equals("eidolon:wicked"), "the chant slots survive it (persisted NBT)");
            again.addSign(W);
            check(h, again.sequence().size() == 1, "chanting goes on with the new state");
            LOG.remove(p.getUUID());
            leave(p);
            check(h, !logged(p).contains("cleared"), "logging out mid-chant does not fire the chantCleared hook");
            check(h, PlayerChantState.peek(p.getUUID()) == null, "and forgets the state");
            h.succeed();
        });
    }

    private static void casterOptions(GameTestHelper h) {
        var prof = CasterProfile.find(OPT_CASTER);
        check(h, prof != null, "opt_caster is registered");
        check(h, prof.spells.equals(List.of(OPT_MOB, OPT_MOB2, OPT_NOMOB)), ".chants keeps the rotation order, got " + prof.spells);
        check(h, APOSTLE.equals(prof.deity), ".deity");
        check(h, prof.maxMana == 80 && prof.regenPerSecond == 0, ".mana(80, 0)");
        check(h, prof.castInterval == 5 && prof.signDelay == 1, ".castInterval(5) / .signDelay(1)");
        check(h, prof.minRange == 1 && prof.maxRange == 30, ".range(1, 30)");
        check(h, !prof.requireLineOfSight && !prof.suppressMeleeWhileCasting, ".requireLineOfSight(false) / .suppressMeleeWhileCasting(false)");
        check(h, prof.cooldowns.equals(Map.of(OPT_MOB, 200)), ".cooldown(chant, ticks), got " + prof.cooldowns);
        check(h, prof.targetPolicy == CasterProfile.TargetPolicy.NEAREST_PLAYER, ".targetPolicy('NEAREST_PLAYER') is read in any case");
        var clamped = CasterProfile.find(OPT_CLAMPED);
        check(h, clamped.maxMana == 0 && clamped.regenPerSecond == 0 && clamped.castInterval == 0 && clamped.signDelay == 1, "mana/regen/castInterval clamp to 0, signDelay to 1");
        check(h, clamped.minRange == 10 && clamped.maxRange == 10, ".range(10, 4): the max is raised to the min");
        check(h, CasterProfile.find(OPT_ALLIES).targetPolicy == CasterProfile.TargetPolicy.ALLIES, ".targetPolicy('allies')");
        check(h, EUApi.casterProfiles().containsAll(List.of(OPT_CASTER.toString(), OPT_CLAMPED.toString(), OPT_ALLIES.toString(), DARK_CASTER.toString())), "casterProfiles() lists them");
        var d = new CasterProfile(rl("eu_examples:probe"));
        check(h, d.maxMana == 50 && d.regenPerSecond == 1 && d.castInterval == 60 && d.signDelay == 8 && d.minRange == 2 && d.maxRange == 16
                && d.requireLineOfSight && d.suppressMeleeWhileCasting && d.targetPolicy == CasterProfile.TargetPolicy.ATTACK_TARGET && d.deity == null && d.spells.isEmpty() && d.cooldowns.isEmpty(), "profile defaults");
        var copy = prof.copy(rl("eu_examples:probe"));
        check(h, copy.spells.equals(prof.spells) && copy.cooldowns.equals(prof.cooldowns) && copy.maxMana == prof.maxMana && copy.targetPolicy == prof.targetPolicy
                && APOSTLE.equals(copy.deity) && !copy.suppressMeleeWhileCasting && !copy.requireLineOfSight, "copy() carries every field");
        copy.spells.clear();
        copy.cooldowns.clear();
        check(h, prof.spells.size() == 3 && prof.cooldowns.size() == 1, "and shares no list with the original");
        h.succeed();
    }

    private static void casterErrors(GameTestHelper h) {
        var id = rl("eu_examples:opt_probe_caster");
        var prof = new CasterProfile(id);
        var cb = bare(CasterBuilder.class, "profile", prof);
        try {
            check(h, thrown(() -> cb.targetPolicy("bogus")) instanceof IllegalArgumentException, "an unknown target policy is refused");
            cb.targetPolicy("Allies");
            check(h, prof.targetPolicy == CasterProfile.TargetPolicy.ALLIES, "policies are case-insensitive");
            cb.targetPolicy("attack_target");
            check(h, prof.targetPolicy == CasterProfile.TargetPolicy.ATTACK_TARGET, "attack_target");
            cb.range(5, 2).mana(-1, -1).signDelay(0).castInterval(-9);
            check(h, prof.minRange == 5 && prof.maxRange == 5 && prof.maxMana == 0 && prof.regenPerSecond == 0 && prof.signDelay == 1 && prof.castInterval == 0, "range, mana, signDelay and castInterval clamp");
            cb.cooldown("eu_examples:opt_mob", -4);
            check(h, Integer.valueOf(0).equals(prof.cooldowns.get(OPT_MOB)), "a negative cooldown clamps to 0");
            check(h, msg(thrown(() -> register(cb, id))).contains("has no"), "a profile without chants is refused");
            cb.chants("eu_examples:no_such_chant");
            check(h, msg(thrown(() -> register(cb, id))).contains("unknown spell"), "an unknown chant is refused");
            prof.spells.clear();
            cb.chants(OPT_NOMOB.toString());                 // no mob path: only a warning
            cb.deity("eu_examples:no_such_deity");
            check(h, msg(thrown(() -> register(cb, id))).contains("unknown deity"), "an unknown deity is refused");
            prof.deity = null;
            register(cb, id);
            check(h, CasterProfile.find(id) == prof, "a valid profile registers (a chant without a mob path only logs a warning)");
            h.succeed();
        } finally {
            CasterProfile.REGISTRY.remove(id);
        }
    }

    // ---- reflection helpers for builders that can only be declared at startup ----

    /** An instance without running its constructor (which would declare it, and declaring is closed once the game is up). */
    private static <T> T bare(Class<T> type, Object... fieldAndValue) {
        try {
            var f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            f.setAccessible(true);
            var unsafe = f.get(null);
            @SuppressWarnings("unchecked")
            T o = (T) unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
            for (int i = 0; i < fieldAndValue.length; i += 2) setField(o, (String) fieldAndValue[i], fieldAndValue[i + 1]);
            return o;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot build a bare " + type.getSimpleName(), e);
        }
    }

    private static void setField(Object o, String name, Object value) {
        try {
            var f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(o, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object getField(Object o, String name) {
        try {
            var f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A builder's private {@code register(id)}; its RuntimeException comes out as itself. */
    private static void register(Object builder, ResourceLocation id) {
        try {
            var m = builder.getClass().getDeclaredMethod("register", ResourceLocation.class);
            m.setAccessible(true);
            m.invoke(builder, id);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Rune scriptedRune(Function<SignSequence, Object> effect) {
        try {
            var c = RuneBuilder.ScriptedRune.class.getDeclaredConstructor(ResourceLocation.class, ResourceLocation.class, Function.class);
            c.setAccessible(true);
            return c.newInstance(rl("eu_examples:probe"), rl("eu_examples:rune/probe"), effect);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int rgbOf(Sign s) {
        return (Math.round(s.getRed() * 255) << 16) | (Math.round(s.getGreen() * 255) << 8) | Math.round(s.getBlue() * 255);
    }

    private static Throwable thrown(Runnable r) {
        try {
            r.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }

    private static String msg(Throwable t) {
        return t == null ? "(nothing thrown)" : String.valueOf(t.getMessage());
    }

    private static boolean has(List<String> lines, String... needles) {
        for (var l : lines) for (var n : needles) if (l.contains(n)) return true;
        return false;
    }

    private static void know(ServerPlayer p, ResourceLocation... signs) {
        for (var s : signs) KnowledgeUtil.grantSign(p, Signs.find(s));
    }

    private static void move(GameTestHelper h, Entity e, int x, int y, int z) {
        var at = h.absolutePos(new BlockPos(x, y, z));
        e.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    /** Edits the mob's {@code eidolonunchained.caster} entity NBT and re-resolves its profile. */
    private static void editCaster(Mob mob, Consumer<CompoundTag> edit) {
        var root = mob.getPersistentData().getCompound(CasterProfileResolver.ROOT);
        root.putInt("v", 1);
        var caster = root.getCompound("caster");
        edit.accept(caster);
        root.put("caster", caster);
        mob.getPersistentData().put(CasterProfileResolver.ROOT, root);
        EUApi.caster(mob).refresh();
    }

    private static CompoundTag grant(ItemStack stack) {
        return stack.getTag().getCompound(CasterProfileResolver.ROOT).getCompound("caster_grant");
    }

    /** One whole chant of the goal (as the AI would run it), without timing. */
    private static void castOnce(GameTestHelper h, MobChantGoal goal, String what) {
        check(h, goal.canUse(), what + ": the chant starts");
        goal.start();
        for (int n = 0; goal.canContinueToUse() && n < 200; n++) goal.tick();
        goal.stop();
    }

    private static void tickUntilSigns(MobChantGoal goal, Mob mob, int signs) {
        for (int n = 0; n < 300 && logged(mob).stream().filter(s -> s.startsWith("mob_sign:")).count() < signs; n++) goal.tick();
    }

    private static String lastTarget(Mob mob) {
        String last = "";
        for (var s : logged(mob)) if (s.startsWith("mob_target:")) last = s.substring("mob_target:".length());
        return last;
    }

    // ================= option coverage: resolver, mob goal, projectiles, commands, config =================

    private static ListTag listOf(ResourceLocation... ids) {
        var l = new ListTag();
        for (var id : ids) l.add(StringTag.valueOf(id.toString()));
        return l;
    }

    private static CasterProfile prof(Mob m) {
        return CasterProfileResolver.cached(m);
    }

    private static ItemStack granting(List<ResourceLocation> chants, ResourceLocation profile, ResourceLocation deity, float manaAdd) {
        var s = new ItemStack(Items.STICK);
        CasterProfileResolver.writeGrant(s, profile, chants, deity);
        if (manaAdd != 0) grant(s).putFloat("max_mana_add", manaAdd);
        return s;
    }

    private static List<String> startedChants(Mob m) {
        return logged(m).stream().filter(s -> s.startsWith("mob_started:")).map(s -> s.substring("mob_started:".length())).toList();
    }

    private static int signCount(Mob m) {
        return (int) logged(m).stream().filter(s -> s.startsWith("mob_sign:")).count();
    }

    /** The goal tick index at which each sign of one whole chant appeared. */
    private static List<Integer> signTicks(GameTestHelper h, MobChantGoal goal) {
        check(h, goal.canUse(), "the chant starts");
        var mob = (Mob) getField(goal, "mob");
        var at = new ArrayList<Integer>();
        goal.start();
        for (int n = 0; goal.canContinueToUse() && n < 300; n++) {
            int before = signCount(mob);
            goal.tick();
            if (signCount(mob) > before) at.add(n);
        }
        goal.stop();
        return at;
    }

    private static int commandAs(ServerPlayer p, int level, String cmd) {
        return p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(level), cmd);
    }

    private static void resolverKeys(GameTestHelper h) {
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        var withProfile = noAi(h, EntityType.HUSK, 6, 1, 7);
        var ghost = noAi(h, EntityType.HUSK, 2, 1, 7);
        Runnable done = () -> { husk.discard(); withProfile.discard(); ghost.discard(); };
        guard(done, () -> {
            check(h, prof(husk) == null, "a plain mob has no profile");
            editCaster(husk, c -> c.put("chants", listOf(OPT_MOB)));
            var d = prof(husk);
            check(h, d != null && d.spells.equals(List.of(OPT_MOB)), "the NBT key chants alone makes a caster");
            check(h, d.maxMana == 50 && d.regenPerSecond == 1 && d.castInterval == 60 && d.signDelay == 8 && d.minRange == 2 && d.maxRange == 16
                    && d.requireLineOfSight && d.targetPolicy == CasterProfile.TargetPolicy.ATTACK_TARGET && d.deity == null, "keys left out keep the profile defaults");
            check(h, near(maxMana(husk), 50) && near(mana(husk), 50), "a new caster's pool is its max_mana, full; got " + mana(husk) + "/" + maxMana(husk));
            editCaster(husk, c -> {
                c.putFloat("regen", 3);
                c.putString("deity", "eidolon:dark");
                c.putFloat("max_mana", 70);
                c.putInt("cast_interval", 9);
                c.putInt("sign_delay", 4);
                c.putDouble("min_range", 1.5);
                c.putDouble("max_range", 22);
                c.putBoolean("line_of_sight", false);
                c.putString("target", "Allies");
            });
            d = prof(husk);
            check(h, d.regenPerSecond == 3 && DARK.equals(d.deity) && d.maxMana == 70 && d.castInterval == 9 && d.signDelay == 4, "regen, deity, max_mana, cast_interval and sign_delay are read");
            check(h, d.minRange == 1.5 && d.maxRange == 22 && !d.requireLineOfSight && d.targetPolicy == CasterProfile.TargetPolicy.ALLIES, "min_range, max_range, line_of_sight and target (any case) are read");
            check(h, near(maxMana(husk), 70), "the pool follows max_mana");
            setMana(husk, 70, 20);
            editCaster(husk, c -> c.putFloat("max_mana", 90));
            check(h, near(maxMana(husk), 90) && near(mana(husk), 20), "raising max_mana keeps what the caster spent, got " + mana(husk) + "/" + maxMana(husk));
            editCaster(husk, c -> c.putString("target", "bogus"));
            check(h, prof(husk).targetPolicy == CasterProfile.TargetPolicy.ATTACK_TARGET, "an unknown target policy is ignored (the profile's stays)");
            editCaster(husk, c -> {
                var l = listOf(OPT_MOB, OPT_MOB);
                l.add(StringTag.valueOf("not a valid id!"));
                c.put("chants", l);
            });
            check(h, prof(husk).spells.equals(List.of(OPT_MOB)), "duplicate and invalid chant ids are dropped, got " + prof(husk).spells);
            // on top of a profile: chants are added, the other keys override
            EUApi.caster(withProfile).setProfile(OPT_CASTER.toString());
            editCaster(withProfile, c -> {
                c.put("chants", listOf(OPT_MOB2, SHADOW_BOLT));
                c.putInt("cast_interval", 1);
            });
            var wp = prof(withProfile);
            check(h, wp.spells.equals(List.of(OPT_MOB, OPT_MOB2, OPT_NOMOB, SHADOW_BOLT)), "NBT chants add to the profile's rotation, got " + wp.spells);
            check(h, wp.castInterval == 1 && wp.signDelay == 1 && wp.maxMana == 80 && wp.targetPolicy == CasterProfile.TargetPolicy.NEAREST_PLAYER, "NBT keys override, the rest stays the profile's");
            check(h, wp.cooldowns.equals(Map.of(OPT_MOB, 200)), "profile cooldowns carry over");
            // an unknown profile reference
            editCaster(ghost, c -> c.putString("profile", "eu_examples:ghost_profile"));
            check(h, prof(ghost) == null, "an unknown profile reference with no chants is no caster");
            editCaster(ghost, c -> c.put("chants", listOf(OPT_MOB)));
            check(h, prof(ghost) != null && prof(ghost).maxMana == 50 && prof(ghost).spells.equals(List.of(OPT_MOB)), "with chants it falls back to the defaults");
            done.run();
            h.succeed();
        });
    }

    private static void resolverGrants(GameTestHelper h) {
        var husk = noAi(h, EntityType.HUSK, 4, 1, 7);
        Runnable done = husk::discard;
        guard(done, () -> {
            check(h, CasterProfileResolver.grantOf(ItemStack.EMPTY) == null && CasterProfileResolver.grantOf(new ItemStack(Items.STICK)) == null, "items without a grant have none");
            var tagged = new ItemStack(Items.STICK);
            tagged.getOrCreateTag().putString("other", "x");
            check(h, CasterProfileResolver.grantOf(tagged) == null, "an item with unrelated NBT has none");
            for (var slot : EquipmentSlot.values()) {
                husk.setItemSlot(slot, granting(List.of(OPT_MOB2), null, null, 0));
                EUApi.caster(husk).refresh();
                check(h, prof(husk) != null && prof(husk).spells.equals(List.of(OPT_MOB2)), "a grant in " + slot + " makes the mob a caster");
                husk.setItemSlot(slot, ItemStack.EMPTY);
                EUApi.caster(husk).refresh();
                check(h, prof(husk) == null, "taking it away from " + slot + " ends it");
            }
            husk.setItemSlot(EquipmentSlot.MAINHAND, granting(List.of(), null, null, 20));
            EUApi.caster(husk).refresh();
            check(h, prof(husk) == null, "a grant with only max_mana_add and no chants makes no caster");
            // several grants add up
            husk.setItemSlot(EquipmentSlot.MAINHAND, granting(List.of(OPT_MOB), DARK_CASTER, DARK, 10));
            husk.setItemSlot(EquipmentSlot.OFFHAND, granting(List.of(OPT_MOB2, OPT_MOB), OPT_CASTER, APOSTLE, 15));
            husk.setItemSlot(EquipmentSlot.HEAD, granting(List.of(SHADOW_BOLT), null, rl("eidolon:light"), 5));
            EUApi.caster(husk).refresh();
            var p = prof(husk);
            check(h, p.spells.size() == 3 && p.spells.containsAll(List.of(SHADOW_BOLT, OPT_MOB, OPT_MOB2)), "chants of all grants are merged without duplicates, got " + p.spells);
            check(h, p.maxMana == 70 && near(maxMana(husk), 70), "max_mana_add adds up on the base profile's 40: 40+10+15+5, got " + p.maxMana);
            check(h, p.signDelay == 10 && DARK.equals(p.deity), "the first grant that names a profile is the base (dark_caster); its deity stays");
            husk.setItemSlot(EquipmentSlot.MAINHAND, granting(List.of(OPT_MOB), null, DARK, 10));
            EUApi.caster(husk).refresh();
            p = prof(husk);
            check(h, p.signDelay == 1 && p.maxMana == 110 && APOSTLE.equals(p.deity), "without a profile in the main hand the off-hand's opt_caster is the base: 80+10+15+5, deity its own, got " + p.maxMana);
            // deity from a grant only when nothing else names one
            husk.setItemSlot(EquipmentSlot.OFFHAND, granting(List.of(OPT_MOB2), null, APOSTLE, 0));
            husk.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            EUApi.caster(husk).refresh();
            check(h, DARK.equals(prof(husk).deity), "no profile: the first grant with a deity (main hand before off hand) gives it");
            husk.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            EUApi.caster(husk).refresh();
            check(h, APOSTLE.equals(prof(husk).deity), "then the next grant's");
            editCaster(husk, c -> c.putString("deity", "eidolon:light"));
            check(h, rl("eidolon:light").equals(prof(husk).deity), "the entity's own deity beats a grant's");
            husk.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            husk.getPersistentData().remove(CasterProfileResolver.ROOT);
            EUApi.caster(husk).refresh();
            check(h, prof(husk) == null && near(maxMana(husk), EUConfig.MOB_DEFAULT_MAX_MANA.get().floatValue()), "no source left: plain mob, default pool");
            done.run();
            h.succeed();
        });
    }

    private static void mobDeityPatron(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        var skeleton = noAi(h, EntityType.SKELETON, 6, 1, 3);
        Runnable done = () -> { husk.discard(); skeleton.discard(); cleanup(p); };
        guard(done, () -> {
            var level = h.getLevel();
            var curse = (ScriptedSpell) Spells.find(GRAVE_CURSE);
            check(h, curse.deity() != null && APOSTLE.equals(curse.deity()), "grave_curse is the Apostle's");
            check(h, Patrons.patronOf(husk) == null, "a plain husk follows no one");
            check(h, !curse.canMobCast(level, husk.blockPosition(), husk, p), "a mob that is not a follower cannot cast a deity-bound chant");
            check(h, APOSTLE.equals(Patrons.patronOf(skeleton)) && curse.canMobCast(level, skeleton.blockPosition(), skeleton, p), "skeletons follow the Apostle (deity .followers): they may");
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            check(h, APOSTLE.equals(Patrons.patronOf(husk)), "a caster profile's .deity makes its mobs that deity's followers");
            Patrons.setMobPatron(husk, DARK);
            check(h, DARK.equals(Patrons.patronOf(husk)), "a patron set on the mob itself comes first");
            Patrons.setMobPatron(husk, null);
            check(h, APOSTLE.equals(Patrons.patronOf(husk)), "cleared: the profile's deity again");
            editCaster(husk, c -> c.putString("deity", "eidolon:dark"));
            check(h, DARK.equals(Patrons.patronOf(husk)), "the NBT deity key overrides the profile's deity");
            // the goal honours it: a chant of a deity the mob does not follow is never picked
            var plain = noAi(h, EntityType.HUSK, 2, 1, 3);
            try {
                EUApi.caster(plain).grantChant(GRAVE_CURSE.toString());
                setMana(plain, 50, 50);
                move(h, p, 2, 1, 8);
                plain.setTarget(p);
                var goal = chantGoal(plain);
                check(h, goal != null && !goal.canUse(), "the goal skips a deity chant its mob does not follow");
                Patrons.setMobPatron(plain, APOSTLE);
                check(h, goal.canUse(), "once the mob follows the Apostle it is picked");
                goal.start();
                goal.stop();
                check(h, startedChants(plain).equals(List.of(GRAVE_CURSE.toString())), "and started");
            } finally {
                plain.discard();
            }
            done.run();
            h.succeed();
        });
    }

    private static void rangeAndSight(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 2);
        var wall = new ArrayList<BlockPos>();
        Runnable done = () -> { husk.discard(); for (var b : wall) h.setBlock(b, Blocks.AIR); cleanup(p); };
        guard(done, () -> {
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> c.putString("target", "attack_target"));
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            double[] away = {0.5, 3, 29, 31};
            boolean[] want = {false, true, true, false};
            for (int i = 0; i < away.length; i++) {
                p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + away[i]);
                check(h, goal.canUse() == want[i], "opt_caster range 1..30: a target " + away[i] + " blocks away " + (want[i] ? "is" : "is not") + " in range");
            }
            editCaster(husk, c -> c.putDouble("max_range", 10));
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 9);
            check(h, goal.canUse(), "max_range 10 (NBT): 9 blocks is in range");
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 11);
            check(h, !goal.canUse(), "max_range 10 (NBT): 11 blocks is out");
            editCaster(husk, c -> { c.putDouble("max_range", 30); c.putDouble("min_range", 5); });
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 4);
            check(h, !goal.canUse(), "min_range 5 (NBT): 4 blocks is too close");
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 6);
            check(h, goal.canUse(), "min_range 5 (NBT): 6 blocks is fine");
            // line of sight: a stone wall between them
            editCaster(husk, c -> c.putDouble("min_range", 1));
            for (int x = 2; x <= 6; x++) for (int y = 1; y <= 3; y++) {
                var b = new BlockPos(x, y, 5);
                h.setBlock(b, Blocks.STONE);
                wall.add(b);
            }
            p.teleportTo(husk.getX(), husk.getY(), husk.getZ() + 6);
            check(h, goal.canUse(), "requireLineOfSight(false): a wall does not matter");
            editCaster(husk, c -> c.putBoolean("line_of_sight", true));
            check(h, !goal.canUse(), "line_of_sight true (NBT): the wall hides the target");
            for (var b : wall) h.setBlock(b, Blocks.AIR);
            check(h, goal.canUse(), "the wall gone: it sees the target");
            done.run();
            h.succeed();
        });
    }

    private static void mobRotation(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> { c.putString("target", "attack_target"); c.putInt("cast_interval", 0); });
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            castOnce(h, goal, "first");
            check(h, startedChants(husk).equals(List.of(OPT_MOB.toString())) && "mobCast:T".equals(said(husk, "eu_opt_mob")), "the rotation starts with its first chant; .mobCast got the target, got " + startedChants(husk));
            check(h, near(mana(husk), 76), "opt_mob cost 4, got " + mana(husk));
            castOnce(h, goal, "second");
            check(h, startedChants(husk).equals(List.of(OPT_MOB.toString(), OPT_MOB2.toString())) && "mob2".equals(said(husk, "eu_opt_mob")), "the next cast is the next chant, got " + startedChants(husk));
            castOnce(h, goal, "third");
            check(h, startedChants(husk).equals(List.of(OPT_MOB.toString(), OPT_MOB2.toString(), OPT_MOB2.toString())),
                    "opt_nomob (no mob path) is skipped and opt_mob is on cooldown, so opt_mob2 again, got " + startedChants(husk));
            @SuppressWarnings("unchecked")
            var ready = (Map<ResourceLocation, Long>) getField(goal, "readyAt");
            check(h, ready.get(OPT_MOB) - ready.get(OPT_MOB2) == 200, ".cooldown(opt_mob, 200) holds it 200 ticks longer than a chant without one");
            check(h, near(mana(husk), 72), "three chants cost 4+2+2, got " + mana(husk));
            check(h, !startedChants(husk).contains(OPT_NOMOB.toString()), "a chant with no mob path never starts");
            // cast interval
            editCaster(husk, c -> c.putInt("cast_interval", 5));
            castOnce(h, goal, "fourth");
            check(h, !goal.canUse(), "castInterval 5: no new chant right after a cast");
            after(h, 7, done, () -> {
                check(h, goal.canUse(), "castInterval over: the mob may chant again");
                done.run();
                h.succeed();
            });
        });
    }

    private static void mobGates(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            husk.setTarget(p);
            editCaster(husk, c -> c.put("chants", listOf(OPT_NOMOB)));
            var goal = chantGoal(husk);
            setMana(husk, 50, 50);
            check(h, goal != null && !goal.canUse(), "a chant with no mob path is skipped (nothing else to cast)");
            editCaster(husk, c -> c.put("chants", listOf(OPT_NORECIPE)));
            check(h, !goal.canUse(), "a chant with a mob path but no recipe (no signs) cannot be chanted");
            editCaster(husk, c -> c.put("chants", listOf(rl("eu_examples:ghost_chant"))));
            check(h, !goal.canUse(), "an unknown chant id is skipped without an error");
            editCaster(husk, c -> c.put("chants", listOf(OPT_MOB)));
            setMana(husk, 50, 3);
            check(h, !goal.canUse(), "mana 3 < cost 4: not started");
            setMana(husk, 50, 4);
            check(h, goal.canUse(), "mana 4 = cost 4: started");
            flag(husk, "eu_opt_mob_block", true);
            check(h, !goal.canUse(), "a mobCanCast that says no keeps the chant from starting");
            unflag(husk, "eu_opt_mob_block");
            flag(p, "eu_opt_unmet", true);
            check(h, !goal.canUse(), "a .requires that fails on the target keeps the chant from starting");
            unflag(p, "eu_opt_unmet");
            check(h, goal.canUse(), "both gates open: started");
            editCaster(husk, c -> c.put("chants", listOf(OPT_NOMOB, OPT_MOB)));
            check(h, goal.canUse(), "a skipped chant does not block the next one");
            goal.start();
            goal.stop();
            check(h, startedChants(husk).equals(List.of(OPT_MOB.toString())), "the one that started is opt_mob, got " + startedChants(husk));
            done.run();
            h.succeed();
        });
    }

    private static void goalFinishReasons(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        var victim = noAi(h, EntityType.PIG, 4, 1, 9);
        Runnable done = () -> { husk.discard(); victim.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> { c.putString("target", "attack_target"); c.putInt("cast_interval", 0); });
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            // refused: mobCanCast turns false after the chant was built
            check(h, goal.canUse(), "chant 1 starts");
            goal.start();
            tickUntilSigns(goal, husk, 3);
            flag(husk, "eu_opt_mob_block", true);
            for (int n = 0; goal.canContinueToUse() && n < 20; n++) goal.tick();
            goal.stop();
            unflag(husk, "eu_opt_mob_block");
            check(h, logged(husk).contains("mob_interrupted:refused") && !logged(husk).contains("mob_cast:" + OPT_MOB), "a mobCanCast that turns false at release ends as 'refused': " + logged(husk));
            check(h, near(mana(husk), 80), "a refused chant costs no mana");
            // no_mana: the pool is empty at release
            int base = signCount(husk);
            check(h, goal.canUse(), "chant 2 starts");
            goal.start();
            tickUntilSigns(goal, husk, base + 3);
            setMana(husk, 80, 0);
            for (int n = 0; goal.canContinueToUse() && n < 20; n++) goal.tick();
            goal.stop();
            check(h, logged(husk).contains("mob_interrupted:no_mana") && !logged(husk).contains("mob_cast:" + OPT_MOB2), "mana gone before release ends as 'no_mana': " + logged(husk));
            check(h, near(mana(husk), 0), "and nothing was paid");
            // target dies mid-chant
            setMana(husk, 80, 80);
            husk.setTarget(victim);
            check(h, goal.canUse(), "chant 3 starts at the pig");
            goal.start();
            goal.tick();
            victim.kill();
            check(h, !goal.canContinueToUse(), "a dead target ends the chant");
            goal.stop();
            check(h, Collections.frequency(logged(husk), "mob_interrupted:target_lost") == 1, "reported once as 'target_lost'");
            check(h, near(mana(husk), 80), "nothing paid");
            done.run();
            h.succeed();
        });
    }

    private static void suppressFlags(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var dark = noAi(h, EntityType.HUSK, 3, 1, 3);
        var open = noAi(h, EntityType.HUSK, 5, 1, 3);
        Runnable done = () -> { dark.discard(); open.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(dark).setProfile(DARK_CASTER.toString());
            EUApi.caster(open).setProfile(OPT_CASTER.toString());
            editCaster(open, c -> c.putString("target", "attack_target"));
            for (var m : List.of(dark, open)) { setMana(m, 80, 80); m.setTarget(p); }
            var g1 = chantGoal(dark);
            var g2 = chantGoal(open);
            check(h, g1.canUse() && g1.getFlags().contains(Goal.Flag.LOOK) && g1.getFlags().contains(Goal.Flag.MOVE), "suppressMeleeWhileCasting (default): the goal holds LOOK and MOVE");
            check(h, g2.canUse() && g2.getFlags().contains(Goal.Flag.LOOK) && !g2.getFlags().contains(Goal.Flag.MOVE), "suppressMeleeWhileCasting(false): the goal only holds LOOK");
            editCaster(open, c -> c.put("chants", listOf(OPT_MOB)));
            check(h, prof(open).suppressMeleeWhileCasting == false, "NBT cannot change it: the profile's false stays");
            done.run();
            h.succeed();
        });
    }

    private static void regenZeroProfile(GameTestHelper h) {
        var zero = noAi(h, EntityType.HUSK, 3, 1, 7);
        var dark = noAi(h, EntityType.HUSK, 5, 1, 7);
        Runnable done = () -> { zero.discard(); dark.discard(); };
        guard(done, () -> {
            EUApi.caster(zero).setProfile(OPT_CASTER.toString());
            EUApi.caster(dark).setProfile(DARK_CASTER.toString());
            setMana(zero, 80, 10);
            setMana(dark, 40, 10);
            zero.tickCount = 20;
            dark.tickCount = 20;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(zero));
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(dark));
            check(h, near(mana(zero), 10), ".mana(80, 0): a profile with regen 0 never regenerates, got " + mana(zero));
            check(h, near(mana(dark), 12), "dark_caster regenerates 2 on its once-a-second step, got " + mana(dark));
            setMana(dark, 40, 39);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(dark));
            check(h, near(mana(dark), 40), "regeneration stops at the max, got " + mana(dark));
            editCaster(dark, c -> c.putFloat("regen", 0));
            setMana(dark, 40, 10);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(dark));
            check(h, near(mana(dark), 10), "regen 0 in the entity NBT stops it too, got " + mana(dark));
            editCaster(dark, c -> c.putFloat("regen", 5));
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(dark));
            check(h, near(mana(dark), 15), "regen 5 in the entity NBT, got " + mana(dark));
            dark.tickCount = 7;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(dark));
            check(h, near(mana(dark), 15), "no regeneration between the once-a-second steps");
            done.run();
            h.succeed();
        });
    }

    private static void targetPolicies(GameTestHelper h) {
        var survival = player(h);
        var creative = player(h);
        var spectator = player(h);
        var near = player(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 2);
        Runnable done = () -> { husk.discard(); cleanup(survival); cleanup(creative); cleanup(spectator); cleanup(near); };
        guard(done, () -> {
            survival.setGameMode(GameType.SURVIVAL);
            creative.setGameMode(GameType.CREATIVE);
            spectator.setGameMode(GameType.SPECTATOR);
            near.setGameMode(GameType.SURVIVAL);
            move(h, survival, 4, 1, 12);
            move(h, creative, 4, 1, 6);
            move(h, spectator, 4, 1, 5);
            move(h, near, 4, 1, 40);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> c.putInt("cast_interval", 0));
            setMana(husk, 80, 80);
            var goal = chantGoal(husk);
            check(h, goal.canUse(), "nearest_player: a player is in range");
            goal.start();
            goal.stop();
            check(h, lastTarget(husk).equals(survival.getUUID().toString()), "nearest_player picks the nearest survival player, not the closer creative or spectator ones, got " + lastTarget(husk));
            editCaster(husk, c -> c.putDouble("max_range", 5));
            check(h, !goal.canUse(), "nearest_player: with the creative and spectator players the only ones within 5, nobody is a target");
            move(h, near, 4, 1, 5);
            check(h, goal.canUse(), "a survival player steps within max_range");
            goal.start();
            goal.stop();
            check(h, lastTarget(husk).equals(near.getUUID().toString()), "and is the target, got " + lastTarget(husk));
            move(h, near, 4, 1, 40);
            editCaster(husk, c -> { c.putString("target", "attack_target"); c.putDouble("max_range", 30); });
            check(h, !goal.canUse(), "attack_target: no attack target set, so no chant although players are near");
            husk.setTarget(survival);
            move(h, near, 4, 1, 4);
            check(h, goal.canUse(), "attack_target: the attack target is in range");
            goal.start();
            goal.stop();
            check(h, lastTarget(husk).equals(survival.getUUID().toString()), "attack_target ignores the nearer players, got " + lastTarget(husk));
            editCaster(husk, c -> c.putString("target", "allies"));
            check(h, !goal.canUse(), "allies: the attack target and players with no bond are not allies");
            husk.setTarget(null);
            // opt_caster follows the Apostle, whose .enthrallAt(30) the owner must meet
            ThrallGameTests.pledgeApostle(h, survival);
            com.bluelotuscoding.eidolonunchained.patron.Patrons.setReputation(survival, APOSTLE, 30);
            check(h, com.bluelotuscoding.eidolonunchained.thrall.Thralls.enthrall(survival, husk), "the husk is enthralled to the survival player");
            check(h, goal.canUse(), "allies: its owner is an ally");
            goal.start();
            goal.stop();
            check(h, lastTarget(husk).equals(survival.getUUID().toString()), "allies targets the owner, got " + lastTarget(husk));
            var fellow = noAi(h, EntityType.ZOMBIE, 4, 1, 8);
            try {
                com.bluelotuscoding.eidolonunchained.thrall.Thralls.enthrall(survival, fellow);
                fellow.setHealth(fellow.getMaxHealth() / 2);
                check(h, goal.canUse(), "allies: a fellow thrall");
                goal.start();
                goal.stop();
                check(h, lastTarget(husk).equals(fellow.getUUID().toString()), "allies picks the most hurt ally: the wounded fellow thrall, got " + lastTarget(husk));
            } finally {
                fellow.discard();
            }
            done.run();
            h.succeed();
        });
    }

    /** .goblet(): a filled goblet within 4 blocks of the caster is needed, and the cast empties it (players and mobs). */
    private static void chantGoblet(GameTestHelper h) {
        var spell = (ScriptedSpell) Spells.find(rl("eu_examples:opt_goblet"));
        var p = chanter(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        var level = h.getLevel();
        var cup = h.absolutePos(new net.minecraft.core.BlockPos(4, 1, 5));
        Runnable done = () -> { husk.discard(); cleanup(p); level.setBlockAndUpdate(cup, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()); };
        guard(done, () -> {
            check(h, spell != null, "opt_goblet is declared");
            move(h, p, 4, 1, 7);
            told(p);
            check(h, !spell.canCast(level, p.blockPosition(), p), "no goblet: the chant is refused");
            check(h, told(p).stream().anyMatch(l -> l.contains("goblet of blood") || l.contains("eidolonunchained.chant.no_goblet")), "the player is told it needs a goblet");
            check(h, !spell.canMobCast(level, husk.blockPosition(), husk, p), "no goblet: a mob cannot cast it either");
            level.setBlockAndUpdate(cup, elucent.eidolon.registries.Registry.GOBLET.get().defaultBlockState());
            var goblet = (elucent.eidolon.common.tile.GobletTileEntity) level.getBlockEntity(cup);
            check(h, !spell.canCast(level, p.blockPosition(), p), "an empty goblet is not enough");
            goblet.setEntityType(EntityType.PIG);
            check(h, spell.canCast(level, p.blockPosition(), p), "a filled goblet 2 blocks away lets the chant cast");
            spell.cast(level, p.blockPosition(), p);
            check(h, "goblet".equals(said(p, "eu_opt_cast")) && goblet.getEntityType() == null, "the cast ran and emptied the goblet");
            move(h, p, 4, 1, 12);
            goblet.setEntityType(EntityType.PIG);
            check(h, !spell.canCast(level, p.blockPosition(), p), "7 blocks from the goblet: out of reach");
            check(h, spell.canMobCast(level, husk.blockPosition(), husk, p), "a mob next to the filled goblet can cast it");
            spell.castByMob(level, husk.blockPosition(), husk, p);
            check(h, "goblet".equals(said(husk, "eu_opt_mob")) && goblet.getEntityType() == null, "the mob's cast ran and emptied the goblet");
            done.run();
            h.succeed();
        });
    }

    // ---- optional: reported bugs (intended behaviour) ----

    /** SignDelay is documented as "ticks between signs"; the goal waits signDelay+1. */
    private static void bugSignDelayGap(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> { c.putString("target", "attack_target"); c.putInt("cast_interval", 0); });
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            var first = signTicks(h, goal);
            check(h, first.size() == 3 && first.get(1) - first.get(0) == 1 && first.get(2) - first.get(1) == 1, "signDelay 1: a sign every tick, got sign ticks " + first);
            editCaster(husk, c -> c.putInt("sign_delay", 4));
            var second = signTicks(h, goal);
            check(h, second.size() == 3 && second.get(1) - second.get(0) == 4 && second.get(2) - second.get(1) == 4, "signDelay 4: a sign every 4 ticks, got sign ticks " + second);
            done.run();
            h.succeed();
        });
    }

    /** A script that cancels mobChantCast ends the chant; the mob then starts the same chant again at once. */
    private static void bugCancelledRetry(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> { c.putString("target", "attack_target"); c.putInt("cast_interval", 40); });
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            CANCEL.add(husk.getUUID() + "/mob_cast");
            castOnce(h, goal, "cancelled");
            check(h, logged(husk).contains("mob_interrupted:cancelled"), "the chant was cancelled");
            check(h, !goal.canUse(), "castInterval 40: after a cancelled chant the mob waits like after a cast, not chanting again in the same tick");
            done.run();
            h.succeed();
        });
    }

    /** pierce(true): the projectile passes through; onHit should fire once per entity, not every tick it overlaps. */
    private static void bugPierceOnce(GameTestHelper h) {
        var p = player(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 9);
        Runnable done = () -> { husk.discard(); cleanup(p); };
        int[] hits = {0};
        guard(done, () -> {
            var e = EUApi.projectile(p).at(husk).speed(0.4).pierce(true).lifetime(40).onHit((l, pr, en, pos) -> hits[0]++).shoot();
            after(h, 22, done, () -> {
                check(h, !e.isRemoved(), "a piercing projectile survives the hit");
                check(h, hits[0] == 1, "onHit fires once for the husk it passed through, got " + hits[0]);
                e.discard();
                done.run();
                h.succeed();
            });
        });
    }

    /** The register error for a profile without chants names a method that does not exist (.spells). */
    private static void bugCasterMessage(GameTestHelper h) {
        var id = rl("eu_examples:opt_probe_caster2");
        var cb = bare(CasterBuilder.class, "profile", new CasterProfile(id));
        check(h, msg(thrown(() -> register(cb, id))).contains(".chants"), "the error should tell the author to add .chants(...), got " + msg(thrown(() -> register(cb, id))));
        h.succeed();
    }

    // ---- projectiles ----

    private static ChantProjectileEntity shot(List<Entity> keep, ProjectileBuilder b) {
        var e = (ChantProjectileEntity) b.shoot();
        keep.add(e);
        return e;
    }

    private static void projectileDefaults(GameTestHelper h) {
        var p = player(h);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 9);
        var keep = new ArrayList<Entity>();
        Runnable done = () -> { keep.forEach(Entity::discard); husk.discard(); cleanup(p); };
        guard(done, () -> {
            p.setYRot(0);
            p.setXRot(0);
            var look = p.getLookAngle();
            var d = shot(keep, EUApi.projectile(p));
            check(h, d.getOwner() == p && d.getColor() == 0xFFFFFF && near(d.getSize(), 0.35f), "defaults: owner the caster, white, size 0.35");
            check(h, Integer.valueOf(60).equals(getField(d, "lifetime")) && Float.valueOf(0f).equals(getField(d, "gravity")) && Float.valueOf(0f).equals(getField(d, "homing"))
                    && Boolean.FALSE.equals(getField(d, "pierce")) && trail(d), "defaults: lifetime 60, no gravity, no homing, no pierce, trail on");
            check(h, d.getDeltaMovement().distanceTo(look.scale(1.2)) < 1e-6, "defaults: speed 1.2 along the caster's look, got " + d.getDeltaMovement());
            check(h, shot(keep, EUApi.projectile(p).color(1, 2, 3)).getColor() == 0x010203, ".color(r, g, b)");
            check(h, shot(keep, EUApi.projectile(p).color(0xFFABCDEF)).getColor() == 0xABCDEF, ".color(packed) drops the alpha byte");
            check(h, thrown(() -> EUApi.projectile(p).color(256, 0, 0)) instanceof IllegalArgumentException, "a colour channel above 255 is refused");
            check(h, near(shot(keep, EUApi.projectile(p).size(0f)).getSize(), 0.05f), "size is at least 0.05");
            check(h, near(shot(keep, EUApi.projectile(p).size(1.5f)).getSize(), 1.5f), ".size(1.5)");
            check(h, Integer.valueOf(1).equals(getField(shot(keep, EUApi.projectile(p).lifetime(0)), "lifetime")), "lifetime is at least 1 tick");
            check(h, Integer.valueOf(77).equals(getField(shot(keep, EUApi.projectile(p).lifetime(77)), "lifetime")), ".lifetime(77)");
            check(h, Float.valueOf(0f).equals(getField(shot(keep, EUApi.projectile(p).homing(-3f)), "homing")), "homing is at least 0");
            check(h, Float.valueOf(0.4f).equals(getField(shot(keep, EUApi.projectile(p).homing(0.4f)), "homing")), ".homing(0.4)");
            check(h, Float.valueOf(0.03f).equals(getField(shot(keep, EUApi.projectile(p).gravity(0.03f)), "gravity")), ".gravity(0.03)");
            check(h, !trail(shot(keep, EUApi.projectile(p).trail(false))), ".trail(false)");
            check(h, Boolean.TRUE.equals(getField(shot(keep, EUApi.projectile(p).pierce(true)), "pierce")), ".pierce(true)");
            check(h, near((float) shot(keep, EUApi.projectile(p).speed(0.5)).getDeltaMovement().length(), 0.5f), ".speed(0.5)");
            check(h, "tag".equals(shot(keep, EUApi.projectile(p).chant("tag")).getChantId()), ".chant(id) tags it");
            check(h, shot(keep, EUApi.projectile(p).inaccuracy(0f)).getDeltaMovement().distanceTo(look.scale(1.2)) < 1e-6, "inaccuracy 0 is exact");
            check(h, shot(keep, EUApi.projectile(p).inaccuracy(500f)).getDeltaMovement().distanceTo(look.scale(1.2)) > 1e-3, "inaccuracy spreads the aim");
            check(h, shot(keep, EUApi.projectile(p).towards(p.getX(), p.getEyeY() + 10, p.getZ())).getDeltaMovement().distanceTo(new Vec3(0, 1.2, 0)) < 1e-6, ".towards(x, y, z) aims at that point");
            var toHusk = husk.getEyePosition().subtract(p.getEyePosition()).normalize().scale(1.2);
            check(h, shot(keep, EUApi.projectile(p).at(husk)).getDeltaMovement().distanceTo(toHusk) < 1e-6, ".at(entity) aims at its eyes");
            check(h, thrown(() -> EUApi.projectile(null)) instanceof IllegalArgumentException, "projectile(null) is refused");
            done.run();
            h.succeed();
        });
    }

    private static boolean trail(ChantProjectileEntity e) {
        try {
            var f = ChantProjectileEntity.class.getDeclaredField("TRAIL");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            var acc = (EntityDataAccessor<Boolean>) f.get(null);
            return e.getEntityData().get(acc);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void projectileFlight(GameTestHelper h) {
        var p = player(h);
        var target = noAi(h, EntityType.HUSK, 4, 5, 1);
        var keep = new ArrayList<Entity>();
        Runnable done = () -> { keep.forEach(Entity::discard); target.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 5, 4);
            var ahead = new double[]{p.getX(), p.getEyeY(), p.getZ() + 10};
            var falling = shot(keep, EUApi.projectile(p).towards(ahead[0], ahead[1], ahead[2]).speed(0).gravity(0.2f));
            var level = shot(keep, EUApi.projectile(p).towards(ahead[0], ahead[1], ahead[2]).speed(0));
            double y0 = falling.getY();
            check(h, Math.abs(level.getY() - y0) < 1e-6, "both start at the same height");
            // homing: shot east, the target is north of the shooter
            var east = new double[]{p.getX() + 10, p.getEyeY(), p.getZ()};
            var homing = shot(keep, EUApi.projectile(p).at(target).towards(east[0], east[1], east[2]).speed(0.5).homing(0.5f));
            var straight = shot(keep, EUApi.projectile(p).at(target).towards(east[0], east[1], east[2]).speed(0.5));
            var noTarget = shot(keep, EUApi.projectile(p).towards(east[0], east[1], east[2]).speed(0.5).homing(0.9f));
            after(h, 3, done, () -> {
                check(h, falling.getY() < level.getY() - 0.3, ".gravity pulls it down: " + falling.getY() + " vs " + level.getY());
                check(h, Math.abs(level.getY() - y0) < 1e-6, "no gravity: it stays level");
                check(h, homing.getDeltaMovement().z < -0.05, ".homing steers toward the .at target (north) although shot east, got " + homing.getDeltaMovement());
                check(h, Math.abs(straight.getDeltaMovement().z) < 1e-6, "without .homing it keeps its heading");
                check(h, Math.abs(noTarget.getDeltaMovement().z) < 1e-6, ".homing without an .at target steers nowhere");
                done.run();
                h.succeed();
            });
        });
    }

    private static void projectileBlockHit(GameTestHelper h) {
        var p = player(h);
        var keep = new ArrayList<Entity>();
        var block = new BlockPos(4, 2, 9);
        Runnable done = () -> { keep.forEach(Entity::discard); h.setBlock(block, Blocks.AIR); cleanup(p); };
        int[] hits = {0}, expired = {0};
        LivingEntity[] hitEntity = {null};
        Vec3[] where = {null};
        guard(done, () -> {
            h.setBlock(block, Blocks.STONE);
            var abs = h.absolutePos(block);
            var e = shot(keep, EUApi.projectile(p).towards(abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5).speed(1.0)
                    .onHit((l, pr, en, pos) -> { hits[0]++; hitEntity[0] = en; where[0] = pos; }).onExpire((l, pr, en, pos) -> expired[0]++));
            var bare = shot(keep, EUApi.projectile(p).towards(abs.getX() + 0.5, abs.getY() + 0.5, abs.getZ() + 0.5).speed(1.0));   // no hooks: must not crash
            after(h, 12, done, () -> {
                check(h, hits[0] == 1 && hitEntity[0] == null, "hitting a block calls onHit once with no entity, got " + hits[0]);
                check(h, where[0] != null && Math.abs(where[0].z - abs.getZ()) < 0.2, "at the block's face, got " + where[0]);
                check(h, e.isRemoved() && bare.isRemoved(), "the projectile is gone after the block (with or without hooks)");
                check(h, expired[0] == 0, "a block hit is not an expiry");
                done.run();
                h.succeed();
            });
        });
    }

    private static void projectileEntityPaths(GameTestHelper h) {
        var p = player(h);
        var keep = new ArrayList<Entity>();
        Runnable done = () -> { keep.forEach(Entity::discard); cleanup(p); };
        guard(done, () -> {
            p.setYRot(0);
            p.setXRot(0);
            var look = p.getLookAngle();
            var fire = EUApi.projectile(p).entity("minecraft:small_fireball").shoot();
            keep.add(fire);
            check(h, fire instanceof Projectile pr && pr.getOwner() == p, ".entity('minecraft:small_fireball') is shot with the caster as owner");
            var stand = EUApi.projectile(p).entity("minecraft:armor_stand").speed(1.2).shoot();
            keep.add(stand);
            check(h, stand.getDeltaMovement().distanceTo(look.scale(1.2)) < 1e-6 && stand.position().distanceTo(p.getEyePosition().add(look.scale(0.6)).subtract(0, 0, 0)) < 1e-3,
                    "an entity that is no projectile is spawned ahead of the caster with the velocity set, got " + stand.getDeltaMovement());
            var soul = rl("eidolon:soulfire_projectile");
            if (ForgeRegistries.ENTITY_TYPES.containsKey(soul)) {
                var e = EUApi.projectile(p).entity(soul.toString()).shoot();
                keep.add(e);
                check(h, e instanceof SpellProjectileEntity && !e.isRemoved(), "Eidolon's own projectile goes through its own shoot()");
            }
            check(h, thrown(() -> EUApi.projectile(p).entity("")) instanceof IllegalArgumentException, "a blank entity id is refused");
            check(h, thrown(() -> EUApi.projectile(p).entity("minecraft:no_such_entity")) instanceof IllegalArgumentException, "an unknown entity type is refused");
            done.run();
            h.succeed();
        });
    }

    // ---- commands ----

    private static void cmdChant(GameTestHelper h) {
        var p = chanter(h);
        Runnable done = () -> cleanup(p);
        guard(done, () -> {
            var st = PlayerChantState.of(p);
            for (int i = 0; i < 9; i++) st.assign(i, null);
            told(p);
            check(h, command(p, "eu chant slots") == 1, "/eu chant slots works for a player");
            var lines = told(p);
            check(h, lines.size() == 9 && lines.get(0).equals("1: -") && lines.get(8).equals("9: -"), "it lists the nine slots, - for empty; got " + lines);
            check(h, command(p, "eu chant assign 1 eidolon:wicked") == 1 && command(p, "eu chant assign 3 eidolon:soul") == 1, "assign 1 and 3");
            told(p);
            command(p, "eu chant slots");
            lines = told(p);
            check(h, lines.get(0).equals("1: eidolon:wicked") && lines.get(1).equals("2: -") && lines.get(2).equals("3: eidolon:soul"), "slots shows what was assigned; got " + lines);
            check(h, command(p, "eu chant assign 0 eidolon:wicked") == 0 && command(p, "eu chant unassign 0") == 0 && command(p, "eu chant unassign 10") == 0, "slot numbers 0 and 10 are refused");
            told(p);
            check(h, command(p, "eu chant assign 4 eidolon:no_such_sign") == 0 && slot(p, 3).isEmpty(), "an unknown sign is refused and leaves the slot empty");
            check(h, !told(p).isEmpty(), "and the player is told");
            check(h, command(p, "eu chant") == 0 && command(p, "eu chant nonsense") == 0, "no subcommand / an unknown one does nothing");
            // clear
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.sequence().size() == 1, "a sign is chanted");
            check(h, command(p, "eu chant clear") == 1 && st.sequence().isEmpty(), "/eu chant clear drops the sequence");
            check(h, logged(p).contains("cleared"), "the chantCleared hook fired");
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(2));
            boolean longer = ChantSync.hasLongerSequenceStartingWith(List.of(W, W, S));
            if (longer) st.cast();
            check(h, st.isWinding(), "wicked, wicked, soul winds up");
            check(h, command(p, "eu chant clear") == 1 && !st.isBusy(), "/eu chant clear also stops a wind-up");
            // scroll (level 2)
            int before = (int) p.getInventory().items.stream().filter(s -> !s.isEmpty()).count();
            check(h, command(p, "eu scroll eu_examples:opt_gate") == 0, "/eu scroll needs permission level 2");
            check(h, commandAs(p, 2, "eu scroll eu_examples:opt_gate") == 1, "/eu scroll gives a chant scroll");
            check(h, (int) p.getInventory().items.stream().filter(s -> !s.isEmpty()).count() == before + 1, "the scroll is in the inventory");
            check(h, commandAs(p, 2, "eu scroll eu_examples:opt_norecipe") == 0, "a chant without a recipe has no scroll");
            check(h, commandAs(p, 2, "eu scroll eu_examples:no_such_chant") == 0, "an unknown chant has none");
            done.run();
            h.succeed();
        });
    }

    private static void cmdManaMobs(GameTestHelper h) {
        var p = chanter(h);
        var a = noAi(h, EntityType.HUSK, 2, 1, 7);
        var b = noAi(h, EntityType.HUSK, 6, 1, 7);
        var cow = noAi(h, EntityType.COW, 4, 1, 7);
        Runnable done = () -> { a.discard(); b.discard(); cow.discard(); cleanup(p); };
        guard(done, () -> {
            a.addTag("eu_mana_cmd");
            b.addTag("eu_mana_cmd");
            setMana(a, 100, 50);
            check(h, commandAs(p, 2, "eu mana set " + a.getUUID() + " 12") == 1 && near(mana(a), 12), "/eu mana set on a mob, got " + mana(a));
            check(h, commandAs(p, 2, "eu mana add " + a.getUUID() + " 5") == 1 && near(mana(a), 17), "add, got " + mana(a));
            check(h, commandAs(p, 2, "eu mana take " + a.getUUID() + " 20") == 1 && near(mana(a), 0), "take is floored at 0, got " + mana(a));
            check(h, commandAs(p, 2, "eu mana max " + a.getUUID() + " 30") == 1 && near(maxMana(a), 30), "max, got " + maxMana(a));
            check(h, commandAs(p, 2, "eu mana set " + a.getUUID() + " 999") == 1 && near(mana(a), 30), "set above max is capped, got " + mana(a));
            check(h, commandAs(p, 2, "eu mana get " + a.getUUID()) == 1, "get");
            check(h, commandAs(p, 2, "eu mana set @e[tag=eu_mana_cmd] 7") == 2 && near(mana(a), 7) && near(mana(b), 7), "a selector hits every target and reports their count");
            check(h, commandAs(p, 2, "eu mana set " + cow.getUUID() + " 3") == 1 && near(mana(cow), 3), "every mob has a pool (any living entity)");
            check(h, commandAs(p, 2, "eu mana set " + UUID.randomUUID() + " 5") == 0, "no matching entity: nothing done");
            check(h, commandAs(p, 2, "eu mana set " + a.getUUID() + " -1") == 0 && near(mana(a), 7), "a negative amount is refused");
            check(h, commandAs(p, 2, "eu mana get") == 0, "/eu mana get needs targets");
            float own = mana(p);
            check(h, command(p, "eu mana set @s 1") == 0 && near(mana(p), own), "level 0: /eu mana is not available");
            check(h, command(p, "eu mana get @s") == 0, "level 0: get neither");
            done.run();
            h.succeed();
        });
    }

    // ---- config values (each in its own batch: a config value is global) ----

    private static void cfgMaxLength(GameTestHelper h) {
        var p = chanter(h);
        int old = EUConfig.MAX_CHANT_LENGTH.get();
        try {
            var st = PlayerChantState.of(p);
            input(h, p, ChantInputPacket.assign(0, "eidolon:wicked"));
            input(h, p, ChantInputPacket.assign(2, "eidolon:soul"));
            EUGameTests.cfg(EUConfig.MAX_CHANT_LENGTH, 2);
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.sequence().size() == 2 && !st.isBusy(), "two signs wait (a longer chant starts that way)");
            input(h, p, ChantInputPacket.sign(2));
            check(h, st.sequence().isEmpty() && !st.isBusy() && logged(p).contains("cleared"), "maxChantLength 2: a third sign fizzles the chant");
            check(h, !logged(p).stream().anyMatch(s -> s.startsWith("matched:")), "and nothing was cast");
            EUGameTests.cfg(EUConfig.MAX_CHANT_LENGTH, 3);
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(2));
            check(h, logged(p).contains("matched:[eidolon:wicked, eidolon:wicked, eidolon:soul]"), "maxChantLength 3: the three-sign chant is complete, got " + logged(p));
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.MAX_CHANT_LENGTH, old);
            cleanup(p);
        }
    }

    private static void cfgCommitDelay(GameTestHelper h) {
        var p = chanter(h);
        int old = EUConfig.CHANT_COMMIT_DELAY_TICKS.get();
        try {
            know(p, OPT_C);
            var st = PlayerChantState.of(p);
            input(h, p, ChantInputPacket.assign(0, OPT_C.toString()));
            EUGameTests.cfg(EUConfig.CHANT_COMMIT_DELAY_TICKS, 12);
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            check(h, st.resolved() != null && OPT_SHORT.equals(st.resolved().getRegistryName()) && !st.isBusy(), "opt_c, opt_c matches opt_short, but opt_long starts the same way: it waits");
            check(h, (long) getField(st, "commitAt") - p.level().getGameTime() == 12, "chantCommitDelayTicks 12: the window is 12 ticks");
            st.clear(PlayerChantState.ClearReason.PLAYER);
            EUGameTests.cfg(EUConfig.CHANT_COMMIT_DELAY_TICKS, 5);
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            check(h, (long) getField(st, "commitAt") - p.level().getGameTime() == 5, "chantCommitDelayTicks 5: the window is 5 ticks");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.CHANT_COMMIT_DELAY_TICKS, old);
            cleanup(p);
        }
    }

    private static void cfgCommitZero(GameTestHelper h) {
        var p = chanter(h);
        int old = EUConfig.CHANT_COMMIT_DELAY_TICKS.get();
        try {
            EUGameTests.cfg(EUConfig.CHANT_COMMIT_DELAY_TICKS, 0);
            know(p, OPT_A, OPT_C);
            var st = PlayerChantState.of(p);
            input(h, p, ChantInputPacket.assign(0, OPT_C.toString()));
            input(h, p, ChantInputPacket.assign(1, OPT_A.toString()));
            input(h, p, ChantInputPacket.sign(0));
            input(h, p, ChantInputPacket.sign(0));
            check(h, (long) getField(st, "commitAt") == p.level().getGameTime(), "commit delay 0: the match is due at once (the next tick)");
            input(h, p, ChantInputPacket.sign(1));
            check(h, st.isWinding() && st.sequence().isEmpty(), "a third sign in the same tick still reaches the longer chant (opt_long), which winds up at once");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.CHANT_COMMIT_DELAY_TICKS, old);
            cleanup(p);
        }
    }

    private static void cfgBuildDelay(GameTestHelper h) {
        var p = chanter(h);
        int old = EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS.get();
        try {
            var st = PlayerChantState.of(p);
            var spell = Spells.find(OPT_SHORT);
            var signs = ChantSync.sequenceOf(OPT_SHORT);
            EUGameTests.cfg(EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS, 10);
            check(h, st.castSpell(spell, signs), "a scripted cast starts building");
            check(h, !st.castSpell(spell, signs), "a second one is refused while it builds");
            check(h, st.sequence().size() == 1, "the first sign shows at once");
            check(h, (long) getField(st, "nextSignAt") - p.level().getGameTime() == 10, "chantBuildSignDelayTicks 10: the second sign is 10 ticks away");
            st.clear(PlayerChantState.ClearReason.PLAYER);
            check(h, !st.isBusy(), "cancelled");
            EUGameTests.cfg(EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS, 4);
            check(h, st.castSpell(spell, signs), "again");
            check(h, (long) getField(st, "nextSignAt") - p.level().getGameTime() == 4, "chantBuildSignDelayTicks 4: 4 ticks");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS, old);
            cleanup(p);
        }
    }

    /**
     * Sets a config value for the rest of this tick only, without writing the config file: .set saves the file and the
     * watcher reloads it later on another thread, which flips values back and forth under tests running at the same time.
     * Callers set and restore within one synchronous test body.
     */

    /** A script's entity.persistentData: KubeJS keeps it in its own field on the entity (saved as KubeJSPersistentData), not in Forge's tag. */
    private static List<CompoundTag> scriptData(Entity e) {
        return List.of(((dev.latvian.mods.kubejs.core.EntityKJS) e).kjs$getPersistentData());
    }

    private static void flag(Entity e, String key, boolean on) {
        for (var t : scriptData(e)) t.putBoolean(key, on);
    }

    private static void unflag(Entity e, String key) {
        for (var t : scriptData(e)) t.remove(key);
    }

    /** What a script wrote with entity.persistentData.putString(key, ...), "" when nothing. */
    private static String said(Entity e, String key) {
        for (var t : scriptData(e)) if (!t.getString(key).isEmpty()) return t.getString(key);
        return "";
    }

    private static void cfgInterrupt(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        var husk = noAi(h, EntityType.HUSK, 4, 1, 3);
        double old = EUConfig.MOB_CHANT_INTERRUPT_FRACTION.get();
        Runnable done = () -> { EUGameTests.cfg(EUConfig.MOB_CHANT_INTERRUPT_FRACTION, old); husk.discard(); cleanup(p); };
        guard(done, () -> {
            move(h, p, 4, 1, 8);
            EUApi.caster(husk).setProfile(OPT_CASTER.toString());
            editCaster(husk, c -> c.putString("target", "attack_target"));
            setMana(husk, 80, 80);
            husk.setTarget(p);
            var goal = chantGoal(husk);
            float max = husk.getMaxHealth();
            var src = p.damageSources().playerAttack(p);
            // {fraction, damage, interrupts?}
            double[][] cases = {{0.0, 0.5, 1}, {0.5, max * 0.5 - 0.01, 0}, {0.5, max * 0.5, 1}, {2.0, max * 1.9, 0}};
            for (var c : cases) {
                EUGameTests.cfg(EUConfig.MOB_CHANT_INTERRUPT_FRACTION, c[0]);
                check(h, goal.canUse(), "a chant starts");
                goal.start();
                goal.tick();
                MobCasting.onHurt(new LivingHurtEvent(husk, src, (float) c[1]));
                boolean interrupted = !goal.canContinueToUse();
                check(h, interrupted == (c[2] == 1), "mobChantInterruptFraction " + c[0] + ": a hit of " + c[1] + " (max health " + max + ") " + (c[2] == 1 ? "interrupts" : "does not interrupt"));
                goal.stop();
            }
            done.run();
            h.succeed();
        });
    }

    private static void cfgMobMana(GameTestHelper h) {
        double oldMax = EUConfig.MOB_DEFAULT_MAX_MANA.get(), oldRegen = EUConfig.MOB_DEFAULT_MANA_REGEN.get();
        var caster = noAi(h, EntityType.HUSK, 6, 1, 7);
        var spawned = new ArrayList<Mob>();
        Runnable done = () -> {
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MAX_MANA, oldMax);
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MANA_REGEN, oldRegen);
            caster.discard();
            spawned.forEach(Mob::discard);
        };
        guard(done, () -> {
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MAX_MANA, 30.0);
            var plain = noAi(h, EntityType.HUSK, 2, 1, 7);
            spawned.add(plain);
            check(h, near(maxMana(plain), 30) && near(mana(plain), 30), "mobDefaultMaxMana 30: a new mob has a pool of 30, full; got " + mana(plain) + "/" + maxMana(plain));
            EUApi.caster(caster).setProfile(DARK_CASTER.toString());
            check(h, near(maxMana(caster), 40), "a caster profile's pool does not depend on it");
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MAX_MANA, 0.0);
            var none = noAi(h, EntityType.HUSK, 4, 1, 7);
            spawned.add(none);
            check(h, near(maxMana(none), 0), "mobDefaultMaxMana 0: only caster profiles have mana, got " + maxMana(none));
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MANA_REGEN, 4.0);
            setMana(plain, 30, 5);
            plain.tickCount = 20;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(plain));
            check(h, near(mana(plain), 9), "mobDefaultManaRegen 4: +4 per second, got " + mana(plain));
            EUGameTests.cfg(EUConfig.MOB_DEFAULT_MANA_REGEN, 0.0);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(plain));
            check(h, near(mana(plain), 9), "mobDefaultManaRegen 0: none, got " + mana(plain));
            setMana(caster, 40, 10);
            caster.tickCount = 20;
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(caster));
            check(h, near(mana(caster), 12), "a caster uses its profile's regen, not the default, got " + mana(caster));
            done.run();
            h.succeed();
        });
    }

    // ---- recorder: wraps the script hooks once, logs per entity, cancels on request ----

    static final Map<UUID, List<String>> LOG = new ConcurrentHashMap<>();
    static final Set<String> CANCEL = ConcurrentHashMap.newKeySet();     // "<uuid>/sign|matched|pre|mob_cast"
    private static boolean hooked;

    static synchronized void hook() {
        if (hooked) return;
        hooked = true;
        var sign = PlayerChantState.onSign;
        PlayerChantState.onSign = (p, s) -> {
            if (CANCEL.contains(p.getUUID() + "/sign")) return false;
            boolean ok = sign.apply(p, s);
            if (ok) log(p, "sign:" + s.getRegistryName());
            return ok;
        };
        var cast = PlayerChantState.onCast;
        PlayerChantState.onCast = (p, signs) -> {
            if (CANCEL.contains(p.getUUID() + "/matched")) { log(p, "matched_cancelled"); return false; }
            log(p, "matched:" + ids(signs));
            return cast.apply(p, signs);
        };
        var cleared = PlayerChantState.onCleared;
        PlayerChantState.onCleared = p -> { log(p, "cleared"); return cleared.apply(p); };
        var started = MobChantGoal.onStarted;
        MobChantGoal.onStarted = (m, s, t, sg, ss, r) -> { log(m, "mob_started:" + s.getRegistryName()); log(m, "mob_target:" + (t == null ? "-" : t.getUUID())); return started.on(m, s, t, sg, ss, r); };
        var mobSign = MobChantGoal.onSign;
        MobChantGoal.onSign = (m, s, t, sg, ss, r) -> { log(m, "mob_sign:" + sg.getRegistryName()); return mobSign.on(m, s, t, sg, ss, r); };
        var mobCast = MobChantGoal.onCast;
        MobChantGoal.onCast = (m, s, t, sg, ss, r) -> {
            if (CANCEL.contains(m.getUUID() + "/mob_cast")) { log(m, "mob_cast_cancelled"); return false; }
            log(m, "mob_cast:" + s.getRegistryName());
            return mobCast.on(m, s, t, sg, ss, r);
        };
        var interrupted = MobChantGoal.onInterrupted;
        MobChantGoal.onInterrupted = (m, s, t, sg, ss, r) -> { log(m, "mob_interrupted:" + r); return interrupted.on(m, s, t, sg, ss, r); };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SpellCastEvent.Pre.class, e -> {
            if (e.player == null || e.world.isClientSide()) return;
            if (CANCEL.contains(e.player.getUUID() + "/pre")) { e.setCanceled(true); log(e.player, "pre_cancelled:" + e.spell.getRegistryName()); return; }
            log(e.player, "pre:" + e.spell.getRegistryName());
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, SpellCastEvent.Post.class, e -> {
            if (e.player != null && !e.world.isClientSide()) log(e.player, "post:" + e.spell.getRegistryName());
        });
    }

    private static void log(Entity e, String what) {
        LOG.computeIfAbsent(e.getUUID(), k -> new CopyOnWriteArrayList<>()).add(what);
    }

    static List<String> logged(Entity e) {
        return LOG.getOrDefault(e.getUUID(), List.of());
    }

    // ---- helpers ----

    private static java.lang.reflect.Constructor<NetworkEvent.Context> context;

    /** Runs a chant input through ChantInputPacket's real server handler, as if the player's client had sent it. */
    static void input(GameTestHelper h, ServerPlayer p, ChantInputPacket packet) {
        NetworkEvent.Context ctx;
        try {
            if (context == null) {
                var c = NetworkEvent.Context.class.getDeclaredConstructor(Connection.class, NetworkDirection.class, int.class);
                c.setAccessible(true);
                context = c;
            }
            ctx = context.newInstance(p.connection.connection, NetworkDirection.PLAY_TO_SERVER, 0);
        } catch (ReflectiveOperationException | RuntimeException e) {
            h.fail("cannot build a NetworkEvent.Context for ChantInputPacket.handle: " + e);
            return;
        }
        final var c = ctx;
        ChantInputPacket.handle(packet, () -> c);
    }

    /** A player who knows wicked and soul, has 100/100 mana, and whose chant state ticks every game tick. */
    static ServerPlayer chanter(GameTestHelper h) {
        var p = player(h);
        p.setGameMode(GameType.SURVIVAL);
        KnowledgeUtil.grantSign(p, W);
        KnowledgeUtil.grantSign(p, S);
        setMana(p, 100, 100);
        tickChant(h, p);
        return p;
    }

    /** Test players have no connection tick, so drive EU's player-tick handler (idle fizzle, commit, wind-up, release). */
    static void tickChant(GameTestHelper h, ServerPlayer p) {
        h.onEachTick(() -> {
            if (!p.isRemoved()) ChantServerEvents.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
        });
    }

    static void cleanup(ServerPlayer p) {
        if (!p.isRemoved()) leave(p);
        LOG.remove(p.getUUID());
        CANCEL.removeIf(k -> k.startsWith(p.getUUID().toString()));
    }

    /** Runs the synchronous part of an async test; on failure cleans up before the framework sees it. */
    static void guard(Runnable cleanup, Runnable body) {
        try {
            body.run();
        } catch (RuntimeException | Error e) {
            cleanup.run();
            throw e;
        }
    }

    static void after(GameTestHelper h, long ticks, Runnable cleanup, Runnable body) {
        h.runAfterDelay(Math.max(1, ticks), () -> guard(cleanup, body));
    }

    /** Ticks a match waits before firing: the commit window when a longer chant starts the same way. */
    static long commit(boolean longer) {
        return longer ? EUConfig.CHANT_COMMIT_DELAY_TICKS.get() : 0;
    }

    /** Ticks a scripted cast of shadow_bolt needs: its signs one by one, the wind-up, slack. */
    static long window(elucent.eidolon.api.spells.Spell spell) {
        return (long) ChantSync.sequenceOf(spell.getRegistryName()).size() * EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS.get() + spell.getDelay() + 4;
    }

    static int command(ServerPlayer p, String cmd) {
        return p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), cmd);
    }

    static String slot(ServerPlayer p, int i) {
        return PlayerChantState.of(p).slotIds().get(i);
    }

    static Sign unknownSign(ServerPlayer p) {
        for (var s : Signs.getSigns()) if (!KnowledgeUtil.knowsSign(p, s)) return s;
        return null;
    }

    static <E extends Mob> E noAi(GameTestHelper h, EntityType<E> type, int x, int y, int z) {
        var mob = h.spawn(type, new BlockPos(x, y, z));
        mob.setNoAi(true);
        return mob;
    }

    static MobChantGoal chantGoal(Mob mob) {
        for (var w : mob.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof MobChantGoal g) return g;
        return null;
    }

    static void setMana(LivingEntity e, float max, float magic) {
        e.getCapability(ISoul.INSTANCE).ifPresent(s -> {
            s.setMaxMagic(max);
            s.setMagic(magic);
        });
    }

    static float mana(LivingEntity e) {
        return e.getCapability(ISoul.INSTANCE).map(ISoul::getMagic).orElse(-1f);
    }

    static float maxMana(LivingEntity e) {
        return e.getCapability(ISoul.INSTANCE).map(ISoul::getMaxMagic).orElse(-1f);
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    static List<String> ids(List<Sign> signs) {
        return signs.stream().map(s -> s.getRegistryName().toString()).toList();
    }
}
