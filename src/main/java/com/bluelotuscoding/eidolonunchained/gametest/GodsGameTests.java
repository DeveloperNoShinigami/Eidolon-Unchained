package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discoveries;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.network.CallingPacket;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.FollowerGate;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.world.WorldEvents;
import elucent.eidolon.api.deity.Deity;
import elucent.eidolon.api.spells.SignSequence;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.capability.IReputation;
import elucent.eidolon.capability.ISoul;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.registries.Runes;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.registries.Spells;
import elucent.eidolon.util.EntityUtil;
import elucent.eidolon.util.KnowledgeUtil;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.api.DeityBuilder;
import com.bluelotuscoding.eidolonunchained.api.DeityHooks;
import com.bluelotuscoding.eidolonunchained.api.EUApi;
import com.bluelotuscoding.eidolonunchained.api.EURegistry;
import com.bluelotuscoding.eidolonunchained.damage.DivineDamages;
import com.bluelotuscoding.eidolonunchained.kubejs.DiscoveriesEventJS;
import com.bluelotuscoding.eidolonunchained.kubejs.PatronEventJS;
import com.bluelotuscoding.eidolonunchained.kubejs.ReputationEventJS;
import com.bluelotuscoding.eidolonunchained.network.DiscoveriesPacket;
import elucent.eidolon.api.deity.ReputationEvent;
import io.netty.buffer.Unpooled;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.award;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.kill;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.notes;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.reputation;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * In-game proofs of gods and progression (D46-D54, D62-D64): pledges and the reputation lock, mana per stage, stage
 * requirements, callings (yes / no / unclear / silence, cooldown, never, bound once per rival), followers and mob
 * patrons, every discovery trigger kind with once / count / repeatable and its rewards, the condition library, and the
 * {@code /eu patron | mana | discoveries} commands. Each test has its own player (EUGameTests.player) and removes it.
 * Test discoveries are gated to their own player, so they never fire for anyone else. The example scripts must be
 * loaded (the dev run folders link {@code examples/kubejs}).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class GodsGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation LIGHT = Deities.LIGHT_DEITY_ID;
    private static final ResourceLocation DARK = Deities.DARK_DEITY_ID;
    private static final ResourceLocation RITES = rl("eu_examples:necromantic_rites");
    /** A free spirit (patronRequired false) registered by the tests: the example pack has none. */
    private static final ResourceLocation SPIRIT = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_spirit");
    private static final ResourceLocation EU_CHANNEL = new ResourceLocation(EidolonUnchained.MOD_ID, "main");
    private static final Conditions C = Conditions.INSTANCE;

    public GodsGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("gods", "lock_without_patron", GodsGameTests::lockWithoutPatron));
        t.add(test("gods", "major_and_minor_pledges", GodsGameTests::majorAndMinor));
        t.add(test("gods", "mana_floor_per_stage", GodsGameTests::manaFloor));
        t.add(test("gods", "stage_requirements_and_hooks", GodsGameTests::stageRequirements));
        t.add(test("gods", "calling_yes_and_unclear", GodsGameTests::callingYes));
        t.add(test("gods", "calling_no_and_cooldown", GodsGameTests::callingNoCooldown));
        t.add(test("gods", "calling_never_and_reset", GodsGameTests::callingNever));
        t.add(test("gods", "calling_bound_once_per_rival", GodsGameTests::callingBound));
        t.add(test("gods", "forgotten_lore_calls_the_apostle", GodsGameTests::forgottenLore));
        t.add(test("gods", "followers_and_mob_patrons", GodsGameTests::followers));
        t.add(test("gods", "discovery_once_count_repeatable", GodsGameTests::onceCountRepeatable));
        t.add(test("gods", "discovery_rewards", GodsGameTests::rewards));
        t.add(test("gods", "discovery_trigger_kinds", GodsGameTests::triggerKinds));
        t.add(test("gods", "discovery_enthrall_and_chant", GodsGameTests::enthrallAndChant));
        t.add(test("gods", "condition_library", GodsGameTests::conditionLibrary));
        t.add(test("gods", "command_patron", GodsGameTests::patronCommands));
        t.add(test("gods", "command_mana", GodsGameTests::manaCommands));
        t.add(test("gods", "command_discoveries", GodsGameTests::discoveryCommands));
        // every-option coverage: deity builder, hooks, callings, discoveries, conditions, helpers, config, commands
        t.add(test("gods", "deity_builder_every_option", GodsGameTests::deityBuilderOptions));
        t.add(test("gods", "deity_builder_errors", GodsGameTests::deityBuilderErrors));
        t.add(test("gods", "deity_extension_merges", GodsGameTests::deityExtensionMerges));
        t.add(test("gods", "deity_extend_plain_deity_hooks", GodsGameTests::extendPlainDeity));
        t.add(test("gods", "example_deity_models", GodsGameTests::exampleModels));
        t.add(test("gods", "devotion_curves", GodsGameTests::devotionCurves));
        t.add(test("gods", "calling_custom_settings", GodsGameTests::callingCustomSettings));
        t.add(test("gods", "calling_custom_no_and_bound", GodsGameTests::callingCustomNoAndBound));
        t.add(test("gods", "calling_defaults", GodsGameTests::callingDefaults));
        t.add(test("gods", "calling_edge_cases", GodsGameTests::callingEdgeCases));
        t.add(test("gods", "discovery_edge_options", GodsGameTests::discoveryEdgeOptions));
        t.add(test("gods", "discovery_reward_edges", GodsGameTests::discoveryRewardEdges));
        t.add(test("gods", "discovery_registry", GodsGameTests::discoveryRegistry));
        t.add(test("gods", "discovery_memory_and_sync", GodsGameTests::discoveryMemoryAndSync));
        t.add(test("gods", "kubejs_event_objects", GodsGameTests::kubejsEventObjects));
        t.add(test("gods", "patron_change_listener", GodsGameTests::patronChangeListener));
        t.add(test("gods", "pledge_announcement", GodsGameTests::pledgeAnnouncement));
        t.add(test("gods", "player_helper_api", GodsGameTests::playerHelperApi));
        t.add(test("gods", "mana_floor_outside_changes", GodsGameTests::manaFloorOutsideChanges));
        t.add(test("gods", "config_patron_required", GodsGameTests::configPatronRequired));
        t.add(test("gods", "condition_edges", GodsGameTests::conditionEdges));
        t.add(test("gods", "command_permissions", GodsGameTests::commandPermissions));
        t.add(test("gods", "command_patron_output", GodsGameTests::commandPatronOutput));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_gods_time", EidolonUnchained.MOD_ID + ".gods.condition_time_weather",
                STRUCTURE, 300, 0, true, GodsGameTests::conditionTimeWeather));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_gods_slow_wait", EidolonUnchained.MOD_ID + ".gods.calling_custom_wait_silence",
                STRUCTURE, 500, 0, true, GodsGameTests::callingWaitSilence));
        // alone in its batch: waits out the Dark's 60 s answer window (+6 s typing grace)
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_gods_slow", EidolonUnchained.MOD_ID + ".gods.calling_silence",
                STRUCTURE, 1600, 0, true, GodsGameTests::callingSilence));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_" + batch, EidolonUnchained.MOD_ID + ".gods." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- pledges and the reputation lock (D47, D54) ----

    private static void lockWithoutPatron(GameTestHelper h) {
        var p = player(h);
        try {
            var rep = rep(p);
            check(h, rep.hasLock(p.getUUID(), APOSTLE, Patrons.LOCK_KEY), "login locked the unpledged major god with EU's key");
            rep.addReputation(p, APOSTLE, 5);
            check(h, reputation(p, APOSTLE) == 0, "no patron, no reputation: got " + reputation(p, APOSTLE));
            check(h, Patrons.pledge(p, APOSTLE) == null, "pledged");
            check(h, !rep.isLocked(p.getUUID(), APOSTLE), "the pledge lifts EU's lock");
            rep.addReputation(p, APOSTLE, 5);
            check(h, reputation(p, APOSTLE) == 5, "a follower gains reputation, got " + reputation(p, APOSTLE));
            check(h, Patrons.revoke(p, APOSTLE, -3).equals(List.of(APOSTLE)), "revoked");
            check(h, reputation(p, APOSTLE) == -3, "revoke leaves the grudge (-3), got " + reputation(p, APOSTLE));
            check(h, rep.hasLock(p.getUUID(), APOSTLE, Patrons.LOCK_KEY), "locked again after the revoke");
            rep.addReputation(p, APOSTLE, 5);
            check(h, reputation(p, APOSTLE) == -3, "locked again: no gain, got " + reputation(p, APOSTLE));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void majorAndMinor(GameTestHelper h) {
        ensureSpirit();
        var p = player(h);
        try {
            check(h, !Patrons.isRequired(SPIRIT) && !rep(p).isLocked(p.getUUID(), SPIRIT), "a free spirit is never locked");
            check(h, Patrons.pledge(p, APOSTLE) == null && APOSTLE.equals(Patrons.majorPatron(p)), "the Apostle is the major patron");
            check(h, new PlayerHelper(p).knowsFact("eu_examples:guide_pledged"), "patronChanged reached the example script (guide fact)");
            check(h, Patrons.pledge(p, ELDRITCH) != null && !Patrons.pledged(p, ELDRITCH), "a second major god is refused");
            check(h, Patrons.pledge(p, SPIRIT) == null && Patrons.minorPledges(p).equals(List.of(SPIRIT)), "a free spirit is a minor pledge beside the major");
            check(h, Patrons.pledge(p, SPIRIT) != null, "pledging twice is refused");
            check(h, Patrons.pledges(p).equals(List.of(APOSTLE, SPIRIT)), "pledges: major then minor, got " + Patrons.pledges(p));
            check(h, Patrons.pledge(p, rl("eu_examples:no_such_god")) != null, "an unknown god is refused");
            check(h, Patrons.revoke(p, SPIRIT, 0).equals(List.of(SPIRIT)) && APOSTLE.equals(Patrons.majorPatron(p)), "revoking the minor keeps the major");
            check(h, Patrons.pledge(p, SPIRIT) == null, "pledged to the spirit again");
            check(h, Patrons.revoke(p, null, 0).size() == 2 && Patrons.pledges(p).isEmpty(), "a bare revoke ends every pledge");
            check(h, Patrons.revoke(p, null, 0).isEmpty(), "nothing left to revoke");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- stages: mana floor (D50.4), requirements (D63), hooks ----

    private static void manaFloor(GameTestHelper h) {
        var p = player(h);
        var soul = soul(p);
        float base = soul.getMaxMagic();
        steps(h, p,
                () -> {
                    award(h, p, "minecraft:adventure/avoid_vibration");          // the Witness stage's proof
                    Patrons.setReputation(p, ELDRITCH, 20);
                    check(h, reputation(p, ELDRITCH) == 20, "reputation set while unpledged, got " + reputation(p, ELDRITCH));
                    Patrons.refresh(p);
                    check(h, Patrons.manaFloor(p) == 0 && soul.getMaxMagic() == base, "an unpledged god gives no mana floor");
                    check(h, Patrons.pledge(p, ELDRITCH) == null, "pledged");
                    check(h, Patrons.manaFloor(p) == 80 && soul.getMaxMagic() == Math.max(base, 80), "Witness held: max mana 80, got " + soul.getMaxMagic());
                    if (base < 80) check(h, soul.getMagic() >= 80 - base, "the new headroom was filled once, mana " + soul.getMagic());
                    award(h, p, "minecraft:adventure/kill_mob_near_sculk_catalyst");   // the Outer Herald's proof
                    Patrons.setReputation(p, ELDRITCH, 60);
                },
                () -> {   // refreshed at the end of the tick the reputation moved (ReputationEvent -> Patrons)
                    check(h, reputation(p, ELDRITCH) == 60, "reputation 60, got " + reputation(p, ELDRITCH));
                    check(h, soul.getMaxMagic() == Math.max(base, 180), "Outer Herald held: max mana 180, got " + soul.getMaxMagic());
                    Patrons.revoke(p, null, 0);
                    check(h, soul.getMaxMagic() == base && soul.getMagic() <= base, "revoked: max mana back to Eidolon's " + base + ", got " + soul.getMaxMagic());
                });
    }

    private static void stageRequirements(GameTestHelper h) {
        var p = player(h);
        var soul = soul(p);
        float base = soul.getMaxMagic();
        var hits = new int[1];
        var stage = discover(p, "stage").on("stage").when(C.deity(APOSTLE.toString())).run(ctx -> hits[0]++);
        Discoveries.endScripted();
        steps(h, p,
                () -> {
                    check(h, Patrons.pledge(p, APOSTLE) == null, "pledged");
                    heard(p);
                    Patrons.setReputation(p, APOSTLE, 20);
                    check(h, reputation(p, APOSTLE) == 10, "Acolyte needs Necromantic Rites and the Storm sign: capped at 10, got " + reputation(p, APOSTLE));
                    check(h, Patrons.manaFloor(p) == 0, "a stage whose requirements are unmet gives no mana floor");
                    check(h, hits[0] == 0, "no stage was passed");
                    KnowledgeUtil.grantResearch(p, Researches.find(RITES));
                    new PlayerHelper(p).grantSign("eu_examples:storm");
                    Patrons.setReputation(p, APOSTLE, 20);
                    check(h, reputation(p, APOSTLE) == 20, "requirements met: past Acolyte, got " + reputation(p, APOSTLE));
                    check(h, heard(p).chatContains("acknowledges you: eu_examples:acolyte"), "the deity's onStageUnlocked script ran for Acolyte");
                    check(h, hits[0] == 1 && Discovery.hasDiscovered(p, stage.id()), "the 'stage' discovery fired once, got " + hits[0]);
                    check(h, C.player().stage(APOSTLE.toString(), "eu_examples:acolyte").test(p), "C.player().stage holds Acolyte");
                    check(h, !C.player().stage(APOSTLE.toString(), "eu_examples:reaper").test(p), "not yet Reaper (40)");
                },
                () -> check(h, Patrons.manaFloor(p) == 60 && soul.getMaxMagic() == Math.max(base, 60), "Acolyte held: max mana 60, got " + soul.getMaxMagic()));
    }

    // ---- callings (D49.3) ----

    private static void callingYes(GameTestHelper h) {
        var p = player(h);
        try {
            heard(p);
            Callings.offer(p, APOSTLE);
            var said = heard(p);
            check(h, said.callings.size() == 1 && said.callings.get(0).awaitAnswer(), "the Apostle speaks and waits, got " + said.callings.size());
            check(h, keys(said.callings.get(0)).equals(List.of("eu_examples.calling.apostle_of_the_soul_deity.greeting", "eu_examples.calling.apostle_of_the_soul_deity.question")),
                    "greeting then question, got " + keys(said.callings.get(0)));
            check(h, Callings.wasCalled(p, APOSTLE), "remembered as called");
            check(h, chat(p, "maybe later"), "an unclear answer is kept private (chat cancelled)");
            said = heard(p);
            check(h, said.chatHasKey("eidolonunchained.calling.you") && said.chatHasKey("eidolonunchained.calling.unclear"), "the player sees their words and 'answer yes or no'");
            check(h, !Patrons.pledged(p, APOSTLE), "unclear is not yes");
            check(h, chat(p, "I serve, my lord."), "the answer is private");
            check(h, APOSTLE.equals(Patrons.majorPatron(p)), "yes ('i serve' + more words) pledges on the spot");
            check(h, heard(p).saidKey("eu_examples.calling.apostle_of_the_soul_deity.accept"), "the Apostle accepts");
            check(h, !chat(p, "hello everyone"), "the conversation is over: chat is public again");
            Callings.offer(p, APOSTLE);
            check(h, heard(p).callings.isEmpty(), "a god never calls its own follower");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void callingNoCooldown(GameTestHelper h) {
        var p = player(h);
        try {
            Callings.offer(p, LIGHT);
            check(h, heard(p).callings.size() == 1, "the Light calls");
            check(h, chat(p, "No."), "the answer is private");
            check(h, !Patrons.pledged(p, LIGHT), "no does not pledge");
            check(h, heard(p).saidKey("eu_examples.calling.light.decline"), "the Light answers the refusal");
            long next = callings(p).getCompound("next").getLong(LIGHT.toString());
            check(h, next == h.getLevel().getGameTime() + 1200 * 20, "call again after 1200 s, got " + next);
            Callings.offer(p, LIGHT);
            check(h, heard(p).callings.isEmpty() && !chat(p, "yes"), "on cooldown: no call, chat stays public");
            callings(p).getCompound("next").putLong(LIGHT.toString(), h.getLevel().getGameTime() - 1);   // the cooldown has run out
            Callings.offer(p, LIGHT);
            check(h, heard(p).callings.size() == 1, "after the cooldown the Light calls again");
            check(h, chat(p, "never") && !Patrons.pledged(p, LIGHT), "declined again");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void callingNever(GameTestHelper h) {
        var p = player(h);
        try {
            Callings.offer(p, APOSTLE);
            check(h, chat(p, "Begone!"), "the answer is private");
            check(h, callings(p).getCompound("next").getLong(APOSTLE.toString()) == -1, "callAgainAfter 'never' is stored as -1");
            check(h, heard(p).saidKey("eu_examples.calling.apostle_of_the_soul_deity.decline"), "the Apostle answers the refusal");
            Callings.offer(p, APOSTLE);
            check(h, heard(p).callings.isEmpty() && !chat(p, "yes"), "after no, the Apostle never calls again");
            check(h, cmd(p, "eu discoveries reset") == 1, "/eu discoveries reset");
            check(h, !Callings.wasCalled(p, APOSTLE), "reset forgets callings");
            Callings.offer(p, APOSTLE);
            check(h, heard(p).callings.size() == 1 && chat(p, "no"), "after the reset the Apostle can call again");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void callingBound(GameTestHelper h) {
        var p = player(h);
        try {
            check(h, Patrons.pledge(p, APOSTLE) == null, "bound to the Apostle");
            heard(p);
            Callings.offer(p, ELDRITCH);
            var said = heard(p);
            check(h, said.callings.size() == 1 && !said.callings.get(0).awaitAnswer(), "the Eldritch Deity speaks once and does not wait");
            check(h, keys(said.callings.get(0)).equals(List.of("eu_examples.calling.eldritch_deity.greeting", "eidolonunchained.calling.bound")),
                    "greeting then 'you are bound', got " + keys(said.callings.get(0)));
            check(h, !chat(p, "yes") && !Patrons.pledged(p, ELDRITCH), "no conversation while bound");
            Callings.offer(p, ELDRITCH);
            check(h, heard(p).callings.isEmpty(), "told once per rival, then silent");
            if (Patrons.isRequired(DARK)) {   // a new rival: told again
                Patrons.revoke(p, APOSTLE, 0);
                check(h, Patrons.pledge(p, DARK) == null, "bound to the Dark now");
                heard(p);
                Callings.offer(p, ELDRITCH);
                check(h, heard(p).callings.size() == 1, "a different rival is told again");
            }
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void callingSilence(GameTestHelper h) {
        var p = player(h);
        long start = h.getLevel().getGameTime();
        Callings.offer(p, DARK);
        if (heard(p).callings.size() != 1) { leave(p); h.fail("the Dark calls"); return; }
        h.runAfterDelay(1380, () -> {      // 6 s typing grace + 60 s wait, checked once a second
            try {
                var said = heard(p);
                check(h, said.saidKey("eu_examples.calling.dark.silence"), "silence is answered");
                long next = callings(p).getCompound("next").getLong(DARK.toString());
                check(h, next >= start + 1320 + 600 * 20, "silence declines with the Dark's 600 s cooldown, got " + (next - start));
                check(h, !chat(p, "yes") && !Patrons.pledged(p, DARK), "the conversation is over");
                h.succeed();
            } finally {
                leave(p);
            }
        });
    }

    /** The example pack end to end: killing The Forgotten teaches Necromantic Rites and the Apostle calls, once. */
    private static void forgottenLore(GameTestHelper h) {
        var p = player(h);
        try {
            heard(p);
            killForgotten(h, p);
            check(h, KnowledgeUtil.knowsResearch(p, RITES), "forgotten_lore granted Necromantic Rites");
            check(h, Discovery.hasDiscovered(p, rl("eu_examples:forgotten_lore")) && Discovery.hasDiscovered(p, rl("eu_examples:apostle_of_the_soul_deity_calls")), "both discoveries remembered");
            var said = heard(p);
            check(h, said.chatHasKey("eu_examples.discovery.forgotten"), "the discovery's message line");
            check(h, said.callings.size() == 1 && said.callings.get(0).awaitAnswer(), "the Apostle calls");
            check(h, chat(p, "i accept") && APOSTLE.equals(Patrons.majorPatron(p)), "the player accepts in chat");
            heard(p);
            killForgotten(h, p);
            check(h, heard(p).callings.isEmpty(),"no second calling (once, and now a follower)");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- followers and mob patrons (D47.7, D55) ----

    private static void followers(GameTestHelper h) {
        var p = player(h);
        try {
            var level = h.getLevel();
            check(h, LIGHT.equals(FollowerGate.deityOf(Spells.LIGHT_PRAYER)), "Eidolon's Light prayer is bound to the Light");
            var pre = new SpellCastEvent.Pre(Spells.LIGHT_PRAYER, level, p.blockPosition(), p, new SignSequence());
            MinecraftForge.EVENT_BUS.post(pre);
            check(h, pre.isCanceled() == Patrons.isRequired(LIGHT), "a non-follower's prayer to a major god is cancelled (free god: allowed)");
            check(h, Patrons.pledge(p, LIGHT) == null, "pledged to the Light");
            var again = new SpellCastEvent.Pre(Spells.LIGHT_PRAYER, level, p.blockPosition(), p, new SignSequence());
            MinecraftForge.EVENT_BUS.post(again);
            check(h, !again.isCanceled(), "a follower may pray");

            var golem = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(1, 1, 1));
            var skeleton = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(7, 1, 1));
            var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 7));
            check(h, LIGHT.equals(Patrons.patronOf(golem)) && Patrons.isFollower(golem, LIGHT), "iron golems follow the Light (extendDeity followers)");
            check(h, APOSTLE.equals(Patrons.patronOf(skeleton)), "skeletons follow the Apostle (#minecraft:skeletons)");
            check(h, Patrons.patronOf(zombie) == null && !Patrons.isFollower(zombie, APOSTLE), "a zombie follows no one");
            check(h, C.entity().patron(APOSTLE.toString()).test(skeleton) && !C.entity().patron(APOSTLE.toString()).test(zombie), "C.entity().patron");
            check(h, LIGHT.equals(Patrons.patronOf(p)) == Patrons.isRequired(LIGHT), "a player's patron is their major god (a free Light is a minor pledge)");

            check(h, cmd(p, "eu patron set " + skeleton.getStringUUID() + " eidolon:light") == 1, "/eu patron set <mob> <god>");
            check(h, LIGHT.equals(Patrons.patronOf(skeleton)), "a patron set on the mob beats its type");
            check(h, cmd(p, "eu patron get " + skeleton.getStringUUID()) == 1, "/eu patron get <mob>");
            check(h, cmd(p, "eu patron revoke " + skeleton.getStringUUID()) == 1 && APOSTLE.equals(Patrons.patronOf(skeleton)), "revoke clears it: the type's god again");
            check(h, cmd(p, "eu patron get " + zombie.getStringUUID()) == 0, "/eu patron get: none");
            check(h, cmd(p, "eu patron set " + zombie.getStringUUID() + " eu_examples:no_such_god") == 0 && Patrons.patronOf(zombie) == null, "an unknown god is refused");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- discoveries (D46, Phase 4) ----

    private static void onceCountRepeatable(GameTestHelper h) {
        var p = player(h);
        try {
            var n = new HashMap<String, Integer>();
            var once = discover(p, "once").on("kill", "minecraft:pig").run(ctx -> n.merge("once", 1, Integer::sum));
            discover(p, "third").on("kill", "minecraft:pig").count(3).run(ctx -> n.merge("third", 1, Integer::sum));
            discover(p, "every").on("kill", "minecraft:pig").repeatable().run(ctx -> n.merge("every", 1, Integer::sum));
            var twice = discover(p, "twice").on("kill", "minecraft:pig").repeatable(2).run(ctx -> n.merge("twice", 1, Integer::sum));
            discover(p, "every_second").on("kill", "minecraft:pig").count(2).repeatable().run(ctx -> n.merge("every_second", 1, Integer::sum));
            discover(p, "cows").on("kill", "minecraft:cow").run(ctx -> n.merge("cows", 1, Integer::sum));
            Discoveries.endScripted();
            for (int i = 0; i < 6; i++) kill(h, p, EntityType.PIG);
            check(h, n.getOrDefault("once", 0) == 1 && Discovery.hasDiscovered(p, once.id()), "once: the first kill only, got " + n);
            check(h, n.getOrDefault("third", 0) == 1, ".count(3) (once): the third kill, got " + n);
            check(h, n.getOrDefault("every", 0) == 6, ".repeatable(): every kill, got " + n);
            check(h, n.getOrDefault("twice", 0) == 2 && Discovery.count(p, twice.id()) == 2, ".repeatable(2): two times, got " + n);
            check(h, n.getOrDefault("every_second", 0) == 3, ".count(2).repeatable(): every second kill, got " + n);
            check(h, !n.containsKey("cows"), "a pig is not a cow");
            Discovery.forget(p, once.id());
            kill(h, p, EntityType.PIG);
            check(h, n.getOrDefault("once", 0) == 2, "forgotten (/eu discoveries reset <id>): it can fire again, got " + n);
            try {
                new Discovery(rl("eidolonunchained:gametest/bad")).on("teleport");
                h.fail("an unknown trigger kind is a script error");
            } catch (IllegalArgumentException expected) {
            }
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void rewards(GameTestHelper h) {
        var p = player(h);
        try {
            check(h, Patrons.pledge(p, APOSTLE) == null, "pledged (reputation needs a patron)");
            var ran = new int[1];
            var d = discover(p, "rewards").on("craft", "minecraft:stick")
                    .grantResearch(RITES.toString())
                    .grantNotes(RITES.toString())
                    .grantFact("eidolonunchained:gametest_reward")
                    .grantSign(Signs.WICKED_SIGN.getRegistryName().toString())
                    .grantRune("eidolon:sin")
                    .reputation(APOSTLE.toString(), 4)
                    .reputation(APOSTLE.toString(), -1)
                    .message("eidolonunchained.gametest.reward")
                    .run(ctx -> ran[0]++)
                    .offersPatronage(ELDRITCH.toString());
            Discoveries.endScripted();
            heard(p);
            craft(p, Items.STONE);
            check(h, ran[0] == 0, "crafting stone is not crafting a stick");
            craft(p, Items.STICK);
            check(h, ran[0] == 1, ".run ran once, got " + ran[0]);
            var helper = new PlayerHelper(p);
            check(h, KnowledgeUtil.knowsResearch(p, RITES), "grantResearch");
            check(h, notes(p).size() == 1, "grantNotes: one set of notes, got " + notes(p).size());
            check(h, helper.knowsFact("eidolonunchained:gametest_reward"), "grantFact");
            check(h, KnowledgeUtil.knowsSign(p, Signs.WICKED_SIGN), "grantSign");
            check(h, KnowledgeUtil.knowsRune(p, Runes.find(rl("eidolon:sin"))), "grantRune");
            check(h, reputation(p, APOSTLE) == 3, "reputation +4 then -1 = 3, got " + reputation(p, APOSTLE));
            check(h, heard(p).chatHasKey("eidolonunchained.gametest.reward"), "message (action bar)");
            var told = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(EidolonUnchained.MOD_ID).getCompound("callings").getCompound("bound_told");
            check(h, !Callings.wasCalled(p, ELDRITCH) && APOSTLE.toString().equals(told.getString(ELDRITCH.toString())),
                    "offersPatronage reached the god: bound to the Apostle, it is told so (no question, so not a calling)");
            craft(p, Items.STICK);
            check(h, ran[0] == 1 && notes(p).size() == 1 && Discovery.hasDiscovered(p, d.id()), "once: the second stick gives nothing");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Every trigger kind except kill/stage/chant/enthrall (covered above and below), through EU's own handlers. */
    private static void triggerKinds(GameTestHelper h) {
        var p = player(h);
        try {
            var level = h.getLevel();
            var n = new HashMap<String, Integer>();
            var ids = new HashMap<String, String>();
            Consumer<String> d = kind -> discover(p, "kind_" + kind).on(kind).repeatable().run(ctx -> {
                n.merge(kind, 1, Integer::sum);
                ids.put(kind, ctx.getId());
            });
            for (var kind : List.of("pickup", "craft", "equip", "tame", "dimension", "ritual", "biome", "biome_left",
                    "structure", "structure_left", "research", "fact", "sign", "rune")) d.accept(kind);
            var nether = discover(p, "nether").on("dimension", "minecraft:the_nether").run(ctx -> n.merge("nether", 1, Integer::sum));
            Discoveries.endScripted();

            var emerald = new ItemStack(Items.EMERALD);
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemPickupEvent(p, new ItemEntity(level, p.getX(), p.getY(), p.getZ(), emerald), emerald));
            craft(p, Items.STICK);
            var brazier = new ItemStack(ForgeRegistries.ITEMS.getValue(rl("eidolon:brazier")));
            MinecraftForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(p, EquipmentSlot.MAINHAND, ItemStack.EMPTY, brazier));
            var wolf = h.spawnWithNoFreeWill(EntityType.WOLF, new BlockPos(2, 1, 2));
            MinecraftForge.EVENT_BUS.post(new AnimalTameEvent(wolf, p));
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(p, Level.OVERWORLD, Level.NETHER));
            WorldEvents.ritualCompleted(level, p.blockPosition(), rl("eidolonunchained:gametest_rite"));
            check(h, "minecraft:emerald".equals(ids.get("pickup")), "pickup, got " + ids.get("pickup"));
            check(h, "minecraft:stick".equals(ids.get("craft")), "craft, got " + ids.get("craft"));
            check(h, "eidolon:brazier".equals(ids.get("equip")), "equip, got " + ids.get("equip"));
            check(h, Discovery.hasDiscovered(p, rl("eu_examples:guide_brazier")), "the example's .on('equip', 'eidolon:brazier') fired");
            check(h, "minecraft:wolf".equals(ids.get("tame")), "tame, got " + ids.get("tame"));
            check(h, "minecraft:the_nether".equals(ids.get("dimension")) && n.getOrDefault("nether", 0) == 1, "dimension, got " + ids.get("dimension"));
            check(h, "eidolonunchained:gametest_rite".equals(ids.get("ritual")), "ritual: the nearest player performed it, got " + ids.get("ritual"));
            check(h, Discovery.hasDiscovered(p, rl("eu_examples:guide_first_ritual")), "the example's .on('ritual') fired");

            // the tracker: location every second (tick % 20 == 5), knowledge every half second (tick % 10 == 0)
            playerTick(p, 25);
            var biome = level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse("?");
            check(h, biome.equals(ids.get("biome")) && n.getOrDefault("biome", 0) == 1, "biome: joining counts as entering " + biome + ", got " + ids.get("biome"));
            playerTick(p, 45);
            check(h, n.getOrDefault("biome", 0) == 1, "the same biome a second later: no new event");
            playerTick(p, 50);                                                    // first knowledge snapshot only records
            var fact = rl("eidolonunchained:gametest_fact");
            KnowledgeUtil.grantFact(p, fact);
            KnowledgeUtil.grantSign(p, Signs.WICKED_SIGN);
            KnowledgeUtil.grantRune(p, Runes.find(rl("eidolon:sin")));
            KnowledgeUtil.grantResearchNoToast(p, Researches.FROST_SPELL.getRegistryName());
            playerTick(p, 60);
            check(h, fact.toString().equals(ids.get("fact")), "fact, got " + ids.get("fact"));
            check(h, Signs.WICKED_SIGN.getRegistryName().toString().equals(ids.get("sign")), "sign, got " + ids.get("sign"));
            check(h, "eidolon:sin".equals(ids.get("rune")), "rune, got " + ids.get("rune"));
            check(h, Researches.FROST_SPELL.getRegistryName().toString().equals(ids.get("research")), "research, got " + ids.get("research"));
            playerTick(p, 70);
            check(h, n.getOrDefault("fact", 0) == 1 && n.getOrDefault("sign", 0) == 1, "known things are not learned twice");

            // left/structure detection needs a real walk (walk-through); the contexts it fires are matched here
            var city = rl("minecraft:ancient_city");
            WorldEvents.fire(new EventContext("structure").player(p).id(city).with("structure", city));
            EUGameTests.dismissSeers(p);
            WorldEvents.fire(new EventContext("structure_left").player(p).id(city).with("structure", city));
            var plains = rl("minecraft:plains");
            WorldEvents.fire(new EventContext("biome_left").player(p).id(plains).with("biome", plains));
            check(h, city.toString().equals(ids.get("structure")) && city.toString().equals(ids.get("structure_left")), "structure / structure_left");
            check(h, plains.toString().equals(ids.get("biome_left")), "biome_left");
            check(h, Discovery.hasDiscovered(p, nether.id()), "an id-bound trigger is remembered");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Enthralling through Eidolon's spell events: the example thrall_master (enthrall + grantNotes) and chant triggers. */
    private static void enthrallAndChant(GameTestHelper h) {
        var p = player(h);
        try {
            var level = h.getLevel();
            var chants = new int[1];
            discover(p, "enthrall_chant").on("chant", Spells.ENTHRALL_UNDEAD.getRegistryName().toString()).run(ctx -> chants[0]++);
            Discoveries.endScripted();
            var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 6));
            p.setYRot(0);                       // facing south, at the zombie two blocks away
            p.setXRot(0);
            p.setYHeadRot(0);
            var pre = new SpellCastEvent.Pre(Spells.ENTHRALL_UNDEAD, level, p.blockPosition(), p, new SignSequence());
            MinecraftForge.EVENT_BUS.post(pre);
            check(h, !pre.isCanceled(), "the enthrall chant is free to cast");
            EntityUtil.enthrall(p, zombie);     // what ThrallSpell.cast does to the target
            MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(Spells.ENTHRALL_UNDEAD, level, p.blockPosition(), p, new SignSequence()));
            check(h, chants[0] == 1, "chant trigger with the chant id, got " + chants[0]);
            check(h, Discovery.hasDiscovered(p, rl("eu_examples:guide_first_chant")), "the example's .on('chant') fired");
            check(h, Discovery.hasDiscovered(p, rl("eu_examples:thrall_master")), "the example's .on('enthrall') + C.entity().undead() fired");
            check(h, new PlayerHelper(p).knowsFact("eu_examples:thrall_master"), "thrall_master: grantFact");
            check(h, notes(p).size() == 1, "thrall_master: grantNotes gave Necromantic Rites notes, got " + notes(p).size());
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- the condition library ----

    private static void conditionLibrary(GameTestHelper h) {
        var p = player(h);
        try {
            var level = h.getLevel();
            var dim = level.dimension().location().toString();
            check(h, C.dimension(dim).test(p) && !C.dimension("minecraft:the_end").test(p), "dimension " + dim);
            var biome = level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse("?");
            check(h, C.biome(biome).test(p), "biome " + biome);
            check(h, !C.structure("minecraft:fortress").test(p), "not in a fortress");
            h.setBlock(new BlockPos(5, 1, 5), Blocks.GOLD_BLOCK);
            check(h, C.near("minecraft:gold_block", 2).test(p) && !C.near("minecraft:diamond_block", 2).test(p), "near");
            check(h, C.day().test(p) != C.night().test(p), "day xor night");
            check(h, C.raining().test(p) == level.isRaining(), "raining");

            var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 6));
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 1, 6));
            var skeleton = EntityType.SKELETON.create(level);
            check(h, C.entity("minecraft:zombie").test(zombie) && !C.entity("minecraft:zombie").test(pig), "entity id");
            check(h, C.entity("#minecraft:skeletons").test(skeleton) && !C.entity("#minecraft:skeletons").test(zombie), "entity tag");
            zombie.setCustomName(Component.literal("Bob"));
            check(h, C.entity().named("Bob").test(zombie) && !C.entity().named("Bob").test(pig), "named");
            zombie.getPersistentData().putBoolean("eu_test", true);
            check(h, C.entity().nbt("{ForgeData:{eu_test:1b}}").test(zombie) && !C.entity().nbt("{ForgeData:{eu_test:1b}}").test(pig), "nbt");
            check(h, C.entity().boss().test(EntityType.WITHER.create(level)) && !C.entity().boss().test(zombie), "boss");
            check(h, C.entity().category("monster").test(zombie) && C.entity().category("creature").test(pig), "category");
            var wolf = EntityType.WOLF.create(level);
            check(h, !C.entity().tamed().test(wolf), "an untamed wolf");
            wolf.tame(p);
            check(h, C.entity().tamed().test(wolf), "tamed");
            check(h, !C.entity().enthralled().test(zombie), "not enthralled yet");
            EntityUtil.enthrall(p, zombie);
            check(h, C.entity().enthralled().test(zombie), "enthralled");
            check(h, C.entity().undead().test(zombie) && !C.entity().undead().test(pig), "undead");
            zombie.setHealth(zombie.getMaxHealth() * 0.25f);
            check(h, C.entity().healthBelow(0.5).test(zombie) && !C.entity().healthBelow(0.5).test(pig), "healthBelow");

            var sword = new ItemStack(Items.DIAMOND_SWORD);
            check(h, C.item("minecraft:diamond_sword").test(sword) && !C.item("minecraft:stick").test(sword), "item id");
            check(h, C.item("#minecraft:logs").test(new ItemStack(Items.OAK_LOG)), "item tag");
            sword.setHoverName(Component.literal("Edge"));
            sword.enchant(Enchantments.SHARPNESS, 3);
            check(h, C.item("minecraft:diamond_sword").named("Edge").test(sword), "item named");
            check(h, C.item("minecraft:diamond_sword").enchanted("minecraft:sharpness", 2).test(sword)
                    && !C.item("minecraft:diamond_sword").enchanted("minecraft:sharpness", 4).test(sword), "enchanted");
            var tagged = new ItemStack(Items.STICK, 5);
            tagged.getOrCreateTag().putBoolean("eu", true);
            check(h, C.item("minecraft:stick").nbt("{eu:1b}").test(tagged) && C.item("minecraft:stick").count(5).test(tagged)
                    && !C.item("minecraft:stick").count(6).test(tagged), "item nbt / count");

            check(h, C.player().test(p) && !C.player().test(zombie), "player");
            check(h, !C.player().hasPatron().test(p) && !C.player().pledged(APOSTLE.toString()).test(p), "no patron yet");
            check(h, Patrons.pledge(p, APOSTLE) == null, "pledged");
            check(h, C.player().hasPatron().test(p) && C.player().patron(APOSTLE.toString()).test(p) && C.player().pledged(APOSTLE.toString()).test(p), "patron / pledged");
            check(h, C.player().reputation(APOSTLE.toString(), 0).test(p) && !C.player().reputation(APOSTLE.toString(), 1).test(p), "reputation");
            KnowledgeUtil.grantFact(p, rl("eidolonunchained:gametest_cond"));
            check(h, C.player().knowsFact("eidolonunchained:gametest_cond").test(p) && !C.player().knowsResearch(RITES.toString()).test(p), "knows");
            KnowledgeUtil.grantSign(p, Signs.WICKED_SIGN);
            check(h, C.player().knowsSign(Signs.WICKED_SIGN.getRegistryName().toString()).test(p) && !C.player().knowsRune("eidolon:sin").test(p), "knowsSign / knowsRune");
            check(h, !C.player().advancement("minecraft:adventure/avoid_vibration").test(p), "no advancement yet");
            award(h, p, "minecraft:adventure/avoid_vibration");
            check(h, C.player().advancement("minecraft:adventure/avoid_vibration").test(p), "advancement");
            p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
            check(h, C.player().effect("minecraft:glowing").test(p) && !C.player().effect("minecraft:levitation").test(p), "effect");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            check(h, C.player().holding(C.item("minecraft:diamond_sword")).test(p) && !C.player().holding(C.item("minecraft:stick")).test(p), "holding");
            check(h, C.player().wearing(C.item("minecraft:iron_helmet")).test(p) && !C.player().wearing(C.item("minecraft:gold_helmet")).test(p), "wearing");
            check(h, C.player().creative().test(p) == p.isCreative(), "creative");

            var chant = rl("eidolon:enthrall_spell");
            var ctx = new EventContext("chant").player(p).id(chant).with("chant", chant).with("deity", APOSTLE).with("ritual", RITES);
            check(h, C.chant(chant.toString()).matches(ctx) && !C.chant("eidolon:frost_touch").matches(ctx), "chant");
            check(h, C.deity(APOSTLE.toString()).matches(ctx) && C.ritual(RITES.toString()).matches(ctx), "deity / ritual ids");

            var yes = C.always();
            var no = C.always().not();
            check(h, C.all(yes, yes).test(p) && !C.all(yes, no).test(p), "all");
            check(h, C.any(no, yes).test(p) && !C.any(no, no).test(p), "any");
            check(h, C.not(no).test(p) && yes.and(yes).test(p) && !yes.and(no).test(p) && no.or(yes).test(p), "not / and / or");
            check(h, C.test(c -> c.getPlayer() == p).test(p) && !C.test(c -> c.getPlayer() == p).test(zombie), "test(fn) sees ctx.player");
            check(h, !C.test(c -> { throw new IllegalStateException("boom"); }).test(p), "a throwing script test is false, not a crash");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- /eu commands (ids without quotes) ----

    private static void patronCommands(GameTestHelper h) {
        var p = player(h);
        try {
            check(h, cmd(p, "eu patron set @s eu_examples:apostle_of_the_soul_deity") == 1 && Patrons.pledged(p, APOSTLE), "/eu patron set");
            check(h, cmd(p, "eu patron set @s eu_examples:eldritch_deity") == 0 && !Patrons.pledged(p, ELDRITCH), "a second major god is refused");
            check(h, cmd(p, "eu patron get @s") == 1, "/eu patron get: has a patron");
            check(h, cmd(p, "eu patron revoke @s eu_examples:apostle_of_the_soul_deity -5") == 1 && !Patrons.pledged(p, APOSTLE), "/eu patron revoke <god> <rep>");
            check(h, reputation(p, APOSTLE) == -5 && rep(p).hasLock(p.getUUID(), APOSTLE, Patrons.LOCK_KEY), "a grudge of -5, locked again, got " + reputation(p, APOSTLE));
            check(h, cmd(p, "eu patron revoke @s") == 0, "nothing to revoke");
            check(h, cmd(p, "eu patron get @s") == 0, "/eu patron get: none");
            check(h, cmd(p, "eu patron set @s eu_examples:no_such_god") == 0, "an unknown god is refused");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void manaCommands(GameTestHelper h) {
        var p = player(h);
        try {
            var soul = soul(p);
            check(h, cmd(p, "eu mana max @s 50") == 1 && soul.getMaxMagic() == 50, "/eu mana max, got " + soul.getMaxMagic());
            check(h, cmd(p, "eu mana set @s 30") == 1 && soul.getMagic() == 30, "/eu mana set, got " + soul.getMagic());
            check(h, cmd(p, "eu mana add @s 5") == 1 && soul.getMagic() == 35, "/eu mana add, got " + soul.getMagic());
            check(h, cmd(p, "eu mana take @s 10") == 1 && soul.getMagic() == 25, "/eu mana take, got " + soul.getMagic());
            check(h, cmd(p, "eu mana set @s 999") == 1 && soul.getMagic() == 50, "mana is capped by max, got " + soul.getMagic());
            check(h, cmd(p, "eu mana get @s") == 1, "/eu mana get");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void discoveryCommands(GameTestHelper h) {
        var p = player(h);
        try {
            var whispers = rl("eu_examples:deep_dark_whispers");
            check(h, cmd(p, "eu discoveries list") == Discoveries.all().size(), "/eu discoveries list counts the active set");
            check(h, !Discovery.hasDiscovered(p, whispers), "fresh player");
            check(h, cmd(p, "eu discoveries grant eu_examples:deep_dark_whispers") == 1, "/eu discoveries grant");
            check(h, Discovery.hasDiscovered(p, whispers) && new PlayerHelper(p).knowsSign("eu_examples:storm"), "its rewards (the Storm sign) and remembered");
            check(h, cmd(p, "eu discoveries reset eu_examples:deep_dark_whispers") == 1 && !Discovery.hasDiscovered(p, whispers), "/eu discoveries reset <id>");
            check(h, cmd(p, "eu discoveries grant eu_examples:no_such_discovery") == 0, "an unknown discovery is refused");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // =====================================================================================================
    // Every-option coverage. Gods the example pack does not declare are built here through the real DeityBuilder
    // (its constructor and register step reached by reflection: scripts declare in startup, the tests run after it).
    // =====================================================================================================

    private static final ResourceLocation BUILDER_GOD = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_builder_god");
    private static final ResourceLocation FREE_GOD = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_free_god");
    private static final ResourceLocation BAD_CURVE_GOD = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_bad_curve_god");
    private static final ResourceLocation MERGE_GOD = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_merge_god");
    private static final ResourceLocation CALLER = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_caller");
    private static final ResourceLocation WAITER = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_waiter");
    private static final ResourceLocation PLAIN = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_plain");
    private static final List<String> LOG = new ArrayList<>(), MLOG = new ArrayList<>(), SLOG = new ArrayList<>();
    private static final AtomicBoolean GATE = new AtomicBoolean(), SGATE = new AtomicBoolean();
    private static boolean godsBuilt, spiritExtended;

    private static Map<String, Object> opts(Object... keyValues) {
        var m = new LinkedHashMap<String, Object>();
        for (int i = 0; i < keyValues.length; i += 2) m.put((String) keyValues[i], keyValues[i + 1]);
        return m;
    }

    @SuppressWarnings("unchecked")
    private static List<String> followerSpecs(ResourceLocation god) {
        try {
            var f = Patrons.class.getDeclaredField("FOLLOWERS");
            f.setAccessible(true);
            return List.copyOf(((Map<ResourceLocation, List<String>>) f.get(null)).get(god));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean throwsA(Class<? extends RuntimeException> type, Runnable r) {
        try {
            r.run();
            return false;
        } catch (RuntimeException e) {
            return type.isInstance(e);
        }
    }

    /** A DeityBuilder as a startup script makes one: EURegistry refuses declarations once registered, so its flag is lifted for the call. */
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

    /** What EURegistry does with the builder's declaration at startup. */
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

    /** Registers the test gods once: one with every builder option, a free one, a caller, a waiter, a plain one, a merged pair. */
    private static void ensureGods() {
        if (godsBuilt) return;
        godsBuilt = true;
        registerBuilt(newBuilder(BUILDER_GOD, false)
                .color(12, 200, 99)
                .model("eidolonunchained:gt_model_g")
                .followers("minecraft:cow", "#minecraft:raiders")
                .patronRequired(true)
                .requiresCalling(true)
                .stage("eidolonunchained:gt_first", 10, true).requireResearch(RITES.toString()).maxMana(30)
                .stage("eidolonunchained:gt_second", 20, false).requireSign("eu_examples:storm").maxMana(60)
                .stage("eidolonunchained:gt_third", 30, true).require(C.player().knowsFact("eidolonunchained:gametest_builder")).maxMana(90)
                .stage("eidolonunchained:gt_fourth", 40, true).require(ctx -> GATE.get()).maxMana(120)
                .maxReputation(100)
                .devotion(List.of(List.of(0.0, 1.0), List.of(50.0, 2.0)))
                .onStageUnlocked((pl, s) -> LOG.add("unlock " + s))
                .onStageLocked((pl, s) -> LOG.add("lock " + s))
                .onReputationChanged((pl, o, n) -> LOG.add("rep " + o + ">" + n)), BUILDER_GOD);

        registerBuilt(newBuilder(FREE_GOD, false)
                .color(0x336699)
                .patronRequired(false)
                .requiresCalling(false)
                .stage("eidolonunchained:gt_free1", 1, false)
                .maxReputation(100)
                .devotion((DivineDamages.Curve) rep -> rep * 2 - 5), FREE_GOD);

        registerBuilt(newBuilder(BAD_CURVE_GOD, false)
                .color(1, 2, 3)
                .patronRequired(false)
                .stage("eidolonunchained:gt_bad1", 1, false)
                .maxReputation(100)
                .devotion((DivineDamages.Curve) rep -> {
                    throw new IllegalStateException("curve bug");
                }), BAD_CURVE_GOD);

        registerBuilt(newBuilder(CALLER, false)
                .color(200, 10, 10)
                .calling(opts("greeting", "Hail %s", "question", "Will you serve?", "accept", "Welcome %s", "decline", "Leave %s",
                        "silence", "Silence %s", "bound", "Bound %s by %2$s", "yes", List.of("aye", "of course"), "no", List.of("nay"),
                        "wait", 30, "callAgainAfter", 30, "voice", "minecraft:block.note_block.bell")), CALLER);

        registerBuilt(newBuilder(WAITER, false)
                .color(10, 10, 200)
                .calling(opts("silence", "Silence %s", "wait", 2, "callAgainAfter", 45)), WAITER);

        registerBuilt(newBuilder(PLAIN, false).color(9, 9, 9), PLAIN);

        registerBuilt(newBuilder(MERGE_GOD, false)
                .color(30, 30, 30)
                .model("eidolonunchained:gt_model_m")
                .followers("minecraft:pig")
                .patronRequired(false)
                .calling(opts("greeting", "M hello"))
                .stage("eidolonunchained:gt_m1", 10, true).maxMana(33)
                .maxReputation(100)
                .onStageUnlocked((pl, s) -> MLOG.add("base-unlock " + s)), MERGE_GOD);
        // a second builder for the same god (extendDeity): what it leaves unset must keep what the first set
        registerBuilt(newBuilder(MERGE_GOD, true)
                .followers("minecraft:bee")
                .stage("eidolonunchained:gt_m2", 20, false).maxMana(77)
                .onStageUnlocked((pl, s) -> MLOG.add("ext-unlock " + s))
                .onReputationChanged((pl, o, n) -> MLOG.add("ext-rep " + o + ">" + n)), MERGE_GOD);
    }

    /** Extends the test spirit (a plain Eidolon Deity, not a ScriptedDeity) so DeityHooks' Eidolon-event path runs. */
    private static void ensureSpiritExtended() {
        ensureSpirit();
        if (spiritExtended) return;
        spiritExtended = true;
        registerBuilt(newBuilder(SPIRIT, true)
                .stage("eidolonunchained:gt_s1", 10, true)
                .stage("eidolonunchained:gt_s2", 20, false).require(ctx -> SGATE.get())
                .maxReputation(100)
                .onStageUnlocked((pl, s) -> SLOG.add("unlock " + s))
                .onStageLocked((pl, s) -> SLOG.add("lock " + s))
                .onReputationChanged((pl, o, n) -> SLOG.add("rep " + o + ">" + n)), SPIRIT);
    }

    // ---- DeityBuilder: every option, then its errors ----

    private static void deityBuilderOptions(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        try {
            var deity = Deities.find(BUILDER_GOD);
            check(h, deity != null, "a deity built with every option is registered");
            check(h, Math.abs(deity.getRed() * 255 - 12) < 0.6 && Math.abs(deity.getGreen() * 255 - 200) < 0.6 && Math.abs(deity.getBlue() * 255 - 99) < 0.6, ".color(r, g, b)");
            var free = Deities.find(FREE_GOD);
            check(h, free != null && Math.abs(free.getRed() * 255 - 0x33) < 0.6 && Math.abs(free.getGreen() * 255 - 0x66) < 0.6 && Math.abs(free.getBlue() * 255 - 0x99) < 0.6, ".color(packedRgb)");
            check(h, "eidolonunchained:gt_model_g".equals(EUApi.deityModel(BUILDER_GOD.toString())) && rl("eidolonunchained:gt_model_g").equals(DeityHooks.model(BUILDER_GOD)), ".model");
            check(h, EUApi.deities().contains(BUILDER_GOD.toString()), "EidolonUnchained.deities() lists it");
            check(h, EUApi.stages(BUILDER_GOD.toString()).equals(List.of("eidolon:start", "eidolonunchained:gt_first", "eidolonunchained:gt_second", "eidolonunchained:gt_third", "eidolonunchained:gt_fourth", "eidolon:end")),
                    "EidolonUnchained.stages(id) in order (Eidolon adds its own start and end), got " + EUApi.stages(BUILDER_GOD.toString()));
            var steps = deity.getProgression().getSteps();
            check(h, steps.keySet().equals(Set.of(0, 10, 20, 30, 40, 100)), "stage reputations, got " + steps.keySet());
            check(h, steps.get(10).id().equals(rl("eidolonunchained:gt_first")) && steps.get(10).major() && !steps.get(20).major() && steps.get(30).major(), ".stage id and major flag");
            check(h, steps.get(10).reqs().size() == 1 && steps.get(10).reqs().get(0) instanceof Deity.ResearchRequirement, ".requireResearch");
            check(h, steps.get(20).reqs().size() == 1 && steps.get(20).reqs().get(0) instanceof Deity.SignRequirement, ".requireSign");
            check(h, steps.get(30).reqs().size() == 1 && steps.get(40).reqs().size() == 1, ".require(condition) and .require(fn) add one requirement each");
            check(h, deity.getProgression().max == 100, ".maxReputation");
            check(h, Patrons.isRequired(BUILDER_GOD) && Patrons.requiresCalling(BUILDER_GOD), ".patronRequired(true) and .requiresCalling(true)");
            check(h, !Patrons.isRequired(FREE_GOD) && !Patrons.requiresCalling(FREE_GOD), ".patronRequired(false) and .requiresCalling(false)");
            check(h, Patrons.isFollower(h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 1, 7)), FREE_GOD), "a free god answers anyone");

            var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(1, 1, 1));
            var spider = h.spawnWithNoFreeWill(EntityType.PILLAGER, new BlockPos(7, 1, 1));
            var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(7, 1, 7));
            check(h, followerSpecs(BUILDER_GOD).equals(List.of("minecraft:cow", "#minecraft:raiders")), ".followers specs are stored: an entity id and a '#tag'");
            check(h, Patrons.patronOf(cow) != null && Patrons.patronOf(spider) != null, "the id and the tag each match an entity (another god may share it first)");
            check(h, !zombie.getType().is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, rl("minecraft:raiders"))), "a zombie is not a raider");

            var hp = new PlayerHelper(p);
            hp.removeSign("eu_examples:storm");               // a clean slate: nothing the stages ask for is known yet
            hp.removeFact("eidolonunchained:gametest_builder");
            hp.removeResearch(RITES.toString());
            GATE.set(false);
            LOG.clear();
            check(h, Patrons.pledge(p, BUILDER_GOD) == null && BUILDER_GOD.equals(Patrons.majorPatron(p)), "pledged to the god");
            Patrons.setReputation(p, BUILDER_GOD, 15);
            check(h, reputation(p, BUILDER_GOD) == 10, "stage 1 asks for the research: capped at 10, got " + reputation(p, BUILDER_GOD));
            check(h, LOG.contains("lock eidolonunchained:gt_first"), ".onStageLocked ran for the stage that held it back: " + LOG);
            check(h, LOG.contains("rep 0.0>15.0"), ".onReputationChanged(old, new): " + LOG);
            check(h, LOG.stream().noneMatch(s -> s.startsWith("unlock")), "nothing was unlocked yet: " + LOG);
            check(h, Patrons.manaFloor(p) == 0, "no stage is held yet");

            LOG.clear();
            KnowledgeUtil.grantResearch(p, Researches.find(RITES));
            Patrons.setReputation(p, BUILDER_GOD, 15);
            check(h, reputation(p, BUILDER_GOD) == 15 && LOG.contains("unlock eidolonunchained:gt_first"), "research known: stage 1 unlocked (.onStageUnlocked): " + LOG);
            check(h, Patrons.manaFloor(p) == 30, "stage 1's .maxMana(30), got " + Patrons.manaFloor(p));

            LOG.clear();
            Patrons.setReputation(p, BUILDER_GOD, 25);
            check(h, reputation(p, BUILDER_GOD) == 20 && LOG.contains("lock eidolonunchained:gt_second"), "stage 2 asks for the sign: capped at 20, got " + reputation(p, BUILDER_GOD) + " " + LOG);
            check(h, Patrons.manaFloor(p) == 30, "stage 2 not held: floor stays 30");

            LOG.clear();
            hp.grantSign("eu_examples:storm");
            Patrons.setReputation(p, BUILDER_GOD, 35);
            check(h, reputation(p, BUILDER_GOD) == 30 && LOG.contains("unlock eidolonunchained:gt_second"), "sign known: stage 2 unlocked, stage 3 asks for the fact (cap 30): " + reputation(p, BUILDER_GOD) + " " + LOG);
            check(h, Patrons.manaFloor(p) == 60, "stage 2's .maxMana(60), got " + Patrons.manaFloor(p));

            LOG.clear();
            hp.grantFact("eidolonunchained:gametest_builder");
            Patrons.setReputation(p, BUILDER_GOD, 45);
            check(h, reputation(p, BUILDER_GOD) == 40 && LOG.contains("unlock eidolonunchained:gt_third"), "fact known: stage 3 unlocked, stage 4's script gate shut (cap 40): " + reputation(p, BUILDER_GOD) + " " + LOG);
            check(h, Patrons.manaFloor(p) == 90, "stage 3's .maxMana(90), got " + Patrons.manaFloor(p));

            GATE.set(true);
            Patrons.setReputation(p, BUILDER_GOD, 999);
            check(h, reputation(p, BUILDER_GOD) == 100, ".maxReputation(100) clamps, got " + reputation(p, BUILDER_GOD));
            check(h, Patrons.manaFloor(p) == 120, "stage 4 held once its gate opens: .maxMana(120), got " + Patrons.manaFloor(p));
            h.succeed();
        } finally {
            GATE.set(false);
            leave(p);
        }
    }

    private static void deityBuilderErrors(GameTestHelper h) {
        ensureGods();
        var x = rl("eidolonunchained:gametest_never_registered");
        var stage = "eidolonunchained:gt_err";
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, true).color(1, 2, 3)), "an extension cannot recolour: color(r, g, b)");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, true).color(0x112233)), "an extension cannot recolour: color(packed)");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).color(256, 0, 0)), "colour channel above 255");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).color(0, -1, 0)), "colour channel below 0");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, false).requireResearch(RITES.toString())), "requireResearch needs a stage first");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, false).requireSign("eu_examples:storm")), "requireSign needs a stage first");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, false).require(C.always())), "require(condition) needs a stage first");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, false).require(ctx -> true)), "require(fn) needs a stage first");
        check(h, throwsA(IllegalStateException.class, () -> newBuilder(x, false).maxMana(5)), "maxMana needs a stage first");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).stage(stage, 5, true).maxMana(-1)), "maxMana must be 0 or more");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).stage("minecraft:err", 5, true)), "a new stage uses the pack's namespace");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).model("Not A Valid Id!")), "model id must be a resource location");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).followers("Not A Valid Id!")), "followers ids are validated");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).followers("#Not A Valid Id!")), "followers tags are validated");
        // calling(...) options
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("bogus", 1))), "calling: an unknown option");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("yes", List.of()))), "calling: yes needs at least one phrase");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("no", List.of()))), "calling: no needs at least one phrase");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("wait", 0))), "calling: wait must be above 0");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("wait", "soon"))), "calling: wait must be a number");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("callAgainAfter", -3))), "calling: callAgainAfter must be above 0");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("callAgainAfter", "soon"))), "calling: callAgainAfter is a number or 'never'");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("voice", "Not A Sound Id!"))), "calling: voice must be a sound id");
        check(h, !throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).calling(opts("callAgainAfter", "never", "yes", "single phrase", "no", "also single"))),
                "calling: 'never' and a lone string for yes / no are fine");
        // devotion(...)
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).devotion(List.of())), "devotion needs a point");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).devotion(List.of(List.of(1.0)))), "devotion point needs [rep, multiplier]");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).devotion(List.of(List.of(0.0, "x")))), "devotion numbers only");
        check(h, throwsA(IllegalArgumentException.class, () -> newBuilder(x, false).devotion(List.of("nope"))), "devotion points are pairs");
        // registration
        check(h, throwsA(IllegalStateException.class, () -> registerBuilt(newBuilder(rl("eidolonunchained:gametest_missing_god"), true), rl("eidolonunchained:gametest_missing_god"))),
                "extendDeity of a god that is not registered");
        check(h, throwsA(IllegalStateException.class, () -> registerBuilt(newBuilder(BUILDER_GOD, false).color(1, 2, 3), BUILDER_GOD)), "a new deity with an id already taken");
        check(h, throwsA(IllegalStateException.class, () -> registerBuilt(newBuilder(rl("eidolonunchained:gametest_no_color"), false), rl("eidolonunchained:gametest_no_color"))), "a new deity needs .color");
        check(h, Deities.find(rl("eidolonunchained:gametest_no_color")) == null, "a failed registration leaves nothing behind");
        // the script entry points
        check(h, throwsA(IllegalArgumentException.class, () -> EUApi.deity("minecraft:thing")), "a new deity cannot use minecraft:");
        check(h, throwsA(IllegalArgumentException.class, () -> EUApi.deity("eidolon:thing")), "a new deity cannot use eidolon:");
        check(h, throwsA(IllegalStateException.class, () -> EUApi.deity("eidolonunchained:declared_late")), "rule T1: deity(...) after registration is refused");
        check(h, throwsA(IllegalStateException.class, () -> EUApi.extendDeity("eidolon:light")), "rule T1: extendDeity(...) after registration is refused");
        h.succeed();
    }

    private static void deityExtensionMerges(GameTestHelper h) {
        ensureGods();
        ensureSpirit();
        var p = player(h);
        try {
            var m = Deities.find(MERGE_GOD);
            check(h, m != null, "the merged god is registered");
            check(h, !Patrons.isRequired(MERGE_GOD) && !Patrons.requiresCalling(MERGE_GOD), "patronRequired(false) from the first builder survives an extension that sets nothing");
            check(h, "eidolonunchained:gt_model_m".equals(EUApi.deityModel(MERGE_GOD.toString())), "the model survives an extension with no .model");
            check(h, m.getProgression().getSteps().keySet().equals(Set.of(0, 10, 20, 100)), "stages of both builders, got " + m.getProgression().getSteps().keySet());
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 1, 1));
            var bee = h.spawnWithNoFreeWill(EntityType.BEE, new BlockPos(7, 1, 1));
            check(h, MERGE_GOD.equals(Patrons.patronOf(pig)) && MERGE_GOD.equals(Patrons.patronOf(bee)), "followers of both builders");

            heard(p);
            Callings.offer(p, MERGE_GOD);
            var said = heard(p);
            check(h, said.callings.size() == 1 && keys(said.callings.get(0)).equals(List.of("M hello", "eidolonunchained.calling.question")),
                    "the first builder's calling survives: custom greeting, default question; got " + (said.callings.isEmpty() ? "nothing" : keys(said.callings.get(0))));
            check(h, chat(p, "no"), "the answer is private");

            MLOG.clear();
            var hp = new PlayerHelper(p);
            hp.setReputation(MERGE_GOD.toString(), 15);
            check(h, reputation(p, MERGE_GOD) == 15, "a free god gives reputation without a pledge, got " + reputation(p, MERGE_GOD));
            check(h, MLOG.contains("base-unlock eidolonunchained:gt_m1") && MLOG.contains("ext-unlock eidolonunchained:gt_m1"), "both builders' onStageUnlocked ran: " + MLOG);
            check(h, MLOG.contains("ext-rep 0.0>15.0"), "the extension's onReputationChanged ran: " + MLOG);
            check(h, Patrons.manaFloor(p) == 0, "not pledged: no mana floor");
            check(h, Patrons.pledge(p, MERGE_GOD) == null && Patrons.minorPledges(p).contains(MERGE_GOD) || MERGE_GOD.equals(Patrons.majorPatron(p)), "pledged to the free god");
            check(h, Patrons.manaFloor(p) == 33, "stage 1 held: the first builder's maxMana, got " + Patrons.manaFloor(p));
            hp.setReputation(MERGE_GOD.toString(), 25);
            check(h, Patrons.manaFloor(p) == 77, "stage 2 held: the extension's maxMana (maps merge), got " + Patrons.manaFloor(p));
            award(h, p, "minecraft:adventure/avoid_vibration");
            check(h, Patrons.pledge(p, ELDRITCH) == null, "pledged to the Eldritch Deity too");
            Patrons.setReputation(p, ELDRITCH, 20);
            check(h, Patrons.manaFloor(p) >= 77, "the highest floor among the pledged gods wins, got " + Patrons.manaFloor(p));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** An extension of a plain Eidolon Deity: its hooks are driven by Eidolon's reputation events (DeityHooks.onUnlock / onLock / onChange). */
    private static void extendPlainDeity(GameTestHelper h) {
        ensureSpiritExtended();
        var p = player(h);
        try {
            SGATE.set(false);
            SLOG.clear();
            check(h, EUApi.stages(SPIRIT.toString()).containsAll(List.of("eidolonunchained:gt_s1", "eidolonunchained:gt_s2")), "the extension's stages, got " + EUApi.stages(SPIRIT.toString()));
            var hp = new PlayerHelper(p);
            hp.setReputation(SPIRIT.toString(), 15);
            check(h, reputation(p, SPIRIT) == 15, "reputation 15, got " + reputation(p, SPIRIT));
            check(h, SLOG.contains("unlock eidolonunchained:gt_s1"), "onStageUnlocked reported the stage just reached, not the next one: " + SLOG);
            check(h, SLOG.contains("rep 0.0>15.0"), "onReputationChanged: " + SLOG);
            SLOG.clear();
            hp.setReputation(SPIRIT.toString(), 25);
            check(h, reputation(p, SPIRIT) == 20, "stage 2's gate is shut: capped at 20, got " + reputation(p, SPIRIT));
            check(h, SLOG.contains("lock eidolonunchained:gt_s2"), "onStageLocked: " + SLOG);
            h.succeed();
        } finally {
            SGATE.set(false);
            leave(p);
        }
    }

    private static void exampleModels(GameTestHelper h) {
        check(h, rl("eu_examples:apostle_of_the_soul_deity_avatar").equals(DeityHooks.model(APOSTLE)), "the Apostle's .model");
        check(h, rl("eu_examples:eldritch_avatar").equals(DeityHooks.model(ELDRITCH)), "the Eldritch Deity's .model");
        check(h, rl("eu_examples:light_avatar").equals(DeityHooks.model(LIGHT)) && "eu_examples:light_avatar".equals(EUApi.deityModel("eidolon:light")), "an extension's .model on the Light");
        check(h, DeityHooks.model(DARK) == null && EUApi.deityModel("eidolon:dark") == null, "the Dark has no .model");
        for (var avatar : List.of("light_avatar", "dark_avatar", "apostle_of_the_soul_deity_avatar", "eldritch_avatar"))
            check(h, ForgeRegistries.ENTITY_TYPES.containsKey(rl("eu_examples:" + avatar)), "avatar entity " + avatar + " is registered");
        check(h, EUApi.deities().containsAll(List.of(APOSTLE.toString(), ELDRITCH.toString(), LIGHT.toString(), DARK.toString())), "EidolonUnchained.deities()");
        check(h, EUApi.stages("eidolon:light").contains("eu_examples:sun_champion"), "the Light's extension stage");
        check(h, EUApi.stages("eu_examples:no_such_god").isEmpty() && EUApi.deityModel("eu_examples:no_such_god") == null, "unknown god: no stages, no model");
        h.succeed();
    }

    private static void devotionCurves(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        try {
            var unsorted = DivineDamages.points(new double[][]{{50, 2}, {0, 1}});
            check(h, unsorted.at(-5) == 1 && unsorted.at(0) == 1 && unsorted.at(25) == 1.5 && unsorted.at(50) == 2 && unsorted.at(80) == 2, "points sort themselves, interpolate and stay flat beyond the ends");
            check(h, DivineDamages.points(new double[][]{{10, 3}}).at(0) == 3 && DivineDamages.points(new double[][]{{10, 3}}).at(99) == 3, "a single point is a constant curve");
            var curves = curves();
            check(h, curves.get(BUILDER_GOD).at(25) == 1.5, ".devotion([[0,1],[50,2]]) at 25 = 1.5");
            check(h, curves.get(FREE_GOD).at(4) == 3, ".devotion(fn): rep => rep * 2 - 5");
            check(h, devotion(FREE_GOD, p) >= 0, "the multiplier is never negative, got " + devotion(FREE_GOD, p));
            new PlayerHelper(p).setReputation(FREE_GOD.toString(), 4);
            check(h, devotion(FREE_GOD, p) == 3, "the multiplier follows the player's reputation, got " + devotion(FREE_GOD, p));
            new PlayerHelper(p).setReputation(BAD_CURVE_GOD.toString(), 4);
            check(h, devotion(BAD_CURVE_GOD, p) == 1, "a throwing curve gives 1, got " + devotion(BAD_CURVE_GOD, p));
            check(h, devotion(PLAIN, p) == 1, "a god with no curve gives 1, got " + devotion(PLAIN, p));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, DivineDamages.Curve> curves() {
        try {
            var f = DivineDamages.class.getDeclaredField("CURVES");
            f.setAccessible(true);
            return (Map<ResourceLocation, DivineDamages.Curve>) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static double devotion(ResourceLocation deity, ServerPlayer p) {
        try {
            var m = DivineDamages.class.getDeclaredMethod("devotion", ResourceLocation.class, ServerPlayer.class);
            m.setAccessible(true);
            return (Double) m.invoke(null, deity, p);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- callings: every setting ----

    private static void callingCustomSettings(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        try {
            var name = p.getDisplayName().getString();
            heard(p);
            Callings.offer(p, CALLER);
            var said = heard(p);
            check(h, said.callings.size() == 1, "the god speaks, got " + said.callings.size());
            var pkt = said.callings.get(0);
            var lines = pkt.lines().stream().map(Component::getString).toList();
            check(h, pkt.awaitAnswer() && rl("minecraft:block.note_block.bell").equals(pkt.voice()), ".voice and waiting for the answer");
            check(h, lines.equals(List.of("Hail " + name, "Will you serve?")), "plain-text greeting (%s = the player) and question, got " + lines);
            check(h, pkt.speaker().getString().equals(Patrons.deityName(CALLER).getString()) && pkt.color() == ((200 << 16) | (10 << 8) | 10), "speaker name and colour");
            check(h, Callings.wasCalled(p, CALLER), "remembered as called");
            check(h, chat(p, "yes"), "the answer is private");
            check(h, heard(p).chatHasKey("eidolonunchained.calling.unclear") && !Patrons.pledged(p, CALLER), "'yes' is not in the custom yes list: unclear, not accepted");
            check(h, chat(p, "no") && !Patrons.pledged(p, CALLER) && heard(p).chatHasKey("eidolonunchained.calling.unclear"), "'no' is not in the custom no list either");
            check(h, chat(p, "Of course, my lord!") && CALLER.equals(Patrons.majorPatron(p)), "a custom yes phrase (case, punctuation and more words) pledges");
            var after = heard(p);
            check(h, after.saidText("Welcome " + name), "the plain-text accept line, got " + after.callings);
            check(h, !chat(p, "hello"), "the conversation is over");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void callingCustomNoAndBound(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        var p2 = player(h);
        try {
            var name = p.getDisplayName().getString();
            Callings.offer(p, CALLER);
            heard(p);
            long t0 = h.getLevel().getGameTime();
            check(h, chat(p, "Nay, never"), "the answer is private");
            check(h, !Patrons.pledged(p, CALLER) && heard(p).saidText("Leave " + name), "a custom no phrase: the plain-text decline line");
            check(h, !Callings.wasSilent(p, CALLER), "after a no, wasSilent is false");
            long next = callings(p).getCompound("next").getLong(CALLER.toString());
            check(h, next >= t0 + 30 * 20 && next <= h.getLevel().getGameTime() + 30 * 20, "callAgainAfter 30 s = 600 ticks, got " + (next - t0));
            Callings.offer(p, CALLER);
            check(h, heard(p).callings.isEmpty() && !chat(p, "aye"), "cooling down: no new call");

            check(h, Patrons.pledge(p2, APOSTLE) == null, "the second player is bound to the Apostle");
            heard(p2);
            Callings.offer(p2, CALLER);
            var said = heard(p2);
            var name2 = p2.getDisplayName().getString();
            check(h, said.callings.size() == 1 && !said.callings.get(0).awaitAnswer(), "a bound player is told, not asked");
            var lines = said.callings.get(0).lines().stream().map(Component::getString).toList();
            check(h, lines.equals(List.of("Hail " + name2, "Bound " + name2 + " by " + Patrons.deityName(APOSTLE).getString())),
                    "custom 'bound' line gets the player (%s) and the other god (%2$s), got " + lines);
            check(h, !chat(p2, "aye") && !Patrons.pledged(p2, CALLER), "no conversation while bound");
            h.succeed();
        } finally {
            leave(p);
            leave(p2);
        }
    }

    private static void callingDefaults(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        var p2 = player(h);
        try {
            heard(p);
            Callings.offer(p, PLAIN);
            var said = heard(p);
            check(h, said.callings.size() == 1 && keys(said.callings.get(0)).equals(List.of("eidolonunchained.calling.greeting", "eidolonunchained.calling.question")),
                    "a god with no .calling uses the default lines");
            check(h, said.callings.get(0).awaitAnswer() && rl("eidolon:chant_word").equals(said.callings.get(0).voice()), "default voice eidolon:chant_word");
            check(h, said.callings.get(0).color() == ((9 << 16) | (9 << 8) | 9), "the god's colour");
            check(h, chat(p, "Y") && PLAIN.equals(Patrons.majorPatron(p)), "'y' is a default yes");
            check(h, heard(p).saidKey("eidolonunchained.calling.accept"), "default accept line");

            Callings.offer(p2, PLAIN);
            heard(p2);
            check(h, chat(p2, "n") && !Patrons.pledged(p2, PLAIN), "'n' is a default no");
            check(h, heard(p2).saidKey("eidolonunchained.calling.decline"), "default decline line");
            check(h, callings(p2).getCompound("next").getLong(PLAIN.toString()) == -1, "default callAgainAfter: never (-1)");
            Callings.offer(p2, PLAIN);
            check(h, heard(p2).callings.isEmpty(), "never calls again");
            h.succeed();
        } finally {
            leave(p);
            leave(p2);
        }
    }

    private static void callingEdgeCases(GameTestHelper h) {
        ensureSpirit();
        var p = player(h);
        var p2 = player(h);
        var p3 = player(h);
        try {
            heard(p);
            Callings.offer(p, rl("eidolonunchained:no_such_god"));
            check(h, heard(p).callings.isEmpty() && Callings.called(p).isEmpty(), "an unknown god does not call");

            Callings.offer(p, APOSTLE);
            check(h, heard(p).callings.size() == 1, "the Apostle calls");
            Callings.offer(p, LIGHT);
            check(h, heard(p).callings.isEmpty() && !Callings.wasCalled(p, LIGHT), "mid-conversation, a second god cannot call");
            check(h, Callings.called(p).equals(List.of(APOSTLE)) && Callings.cooldowns(p).isEmpty(), "Callings.called / cooldowns while asking");
            check(h, chat(p, "no"), "the answer is private");
            check(h, Callings.cooldowns(p).equals(Map.of(APOSTLE, -1L)), "after a no: the Apostle's 'never' is -1, got " + Callings.cooldowns(p));

            heard(p2);
            Callings.offer(p2, APOSTLE);
            heard(p2);
            check(h, cmd(p2, "eu discoveries reset") == 1, "/eu discoveries reset in the middle of a conversation");
            var said = heard(p2);
            check(h, said.callings.stream().anyMatch(c -> c.lines().isEmpty() && !c.awaitAnswer()), "reset ends the conversation with an empty packet (clears the hint)");
            check(h, !chat(p2, "yes") && !Patrons.pledged(p2, APOSTLE), "and the player is free to chat");

            check(h, Patrons.pledge(p3, APOSTLE) == null, "bound to the Apostle");
            heard(p3);
            Callings.offer(p3, SPIRIT);
            said = heard(p3);
            check(h, said.callings.size() == 1 && said.callings.get(0).awaitAnswer(), "a free spirit still asks a player bound to a major god");
            check(h, chat(p3, "yes") && Patrons.minorPledges(p3).contains(SPIRIT) && APOSTLE.equals(Patrons.majorPatron(p3)), "yes: a minor pledge beside the major");
            heard(p3);
            Callings.offer(p3, SPIRIT);
            check(h, heard(p3).callings.isEmpty(), "a minor follower is not called again");
            h.succeed();
        } finally {
            leave(p);
            leave(p2);
            leave(p3);
        }
    }

    /** WAITER: wait 2 s (so 6 s typing + 2 s = 160 ticks, not the default 60 s), silence line, callAgainAfter 45 s. */
    private static void callingWaitSilence(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        long start = h.getLevel().getGameTime();
        var name = p.getDisplayName().getString();
        heard(p);
        Callings.offer(p, WAITER);
        if (heard(p).callings.size() != 1) {
            leave(p);
            h.fail("the waiter calls");
            return;
        }
        h.runAfterDelay(100, () -> {
            try {
                check(h, chat(p, "umm") && !Patrons.pledged(p, WAITER), "still waiting at 5 s (unclear answers are private)");
            } catch (RuntimeException e) {
                leave(p);
                throw e;
            }
            h.runAfterDelay(140, () -> {   // 240 ticks: past 160 plus the once-a-second check; the default 60 s would still be waiting
                try {
                    var said = heard(p);
                    check(h, said.saidText("Silence " + name), "wait: 2 -> silence is answered long before 60 s, got " + said.callings);
                    long next = callings(p).getCompound("next").getLong(WAITER.toString());
                    check(h, next >= start + 160 + 45 * 20 && next < start + 300 + 45 * 20, "callAgainAfter 45 s counted from the silence, got " + (next - start));
                    check(h, !chat(p, "yes") && !Patrons.pledged(p, WAITER), "the conversation is over");
                    check(h, Callings.wasSilent(p, WAITER), "after silence, wasSilent is true");
                    heard(p);
                    cmd(p, "eu patron get @s");
                    var shown = new ArrayList<TranslatableContents>();
                    for (var line : heard(p).chat()) collectKeys(line, shown);
                    check(h, shown.stream().anyMatch(t -> t.getKey().equals("command.eidolonunchained.patron.calling_silence")), "/eu patron get says it stayed silent");
                    h.succeed();
                } finally {
                    leave(p);
                }
            });
        });
    }

    // ---- discoveries: odd options, rewards, the registry, memory ----

    private static void discoveryEdgeOptions(GameTestHelper h) {
        var p = player(h);
        try {
            var n = new HashMap<String, Integer>();
            var flaky = new boolean[]{true};
            var flakyD = discover(p, "flaky").on("craft", "minecraft:stick").run(ctx -> {
                if (flaky[0]) {
                    flaky[0] = false;
                    throw new IllegalStateException("script bug");
                }
                n.merge("flaky", 1, Integer::sum);
            });
            var badResearch = discover(p, "bad_research").on("craft", "minecraft:stone").grantResearch("eidolonunchained:no_such_research");
            var badNotes = discover(p, "bad_notes").on("craft", "minecraft:dirt").grantNotes("eidolonunchained:no_such_research");
            var badSign = discover(p, "bad_sign").on("craft", "minecraft:sand").grantSign("eidolonunchained:no_such_sign");
            var one = discover(p, "repeatable_one").on("craft", "minecraft:gravel").repeatable(1).run(ctx -> n.merge("one", 1, Integer::sum));
            var onceAgain = discover(p, "once_again").on("craft", "minecraft:gravel").repeatable().once().run(ctx -> n.merge("onceAgain", 1, Integer::sum));
            discover(p, "upper_kind").on("CRAFT", "minecraft:glass").run(ctx -> n.merge("upper", 1, Integer::sum));
            discover(p, "multi").on("kill").when(C.entity("minecraft:cow")).when(C.player().creative().not()).run(ctx -> n.merge("multi", 1, Integer::sum));
            discover(p, "not_cow").on("kill").when(C.entity("minecraft:cow").not()).run(ctx -> n.merge("notCow", 1, Integer::sum));
            var third = discover(p, "third_reset").on("craft", "minecraft:granite").count(3).repeatable().run(ctx -> n.merge("third", 1, Integer::sum));
            Discoveries.endScripted();

            craft(p, Items.STICK);
            check(h, !Discovery.hasDiscovered(p, flakyD.id()) && n.isEmpty(), "a script that throws is not counted");
            craft(p, Items.STICK);
            check(h, n.getOrDefault("flaky", 0) == 1 && Discovery.hasDiscovered(p, flakyD.id()), "once the script works it counts, got " + n);
            craft(p, Items.STONE);
            craft(p, Items.DIRT);
            craft(p, Items.SAND);
            check(h, !Discovery.hasDiscovered(p, badResearch.id()) && !Discovery.hasDiscovered(p, badNotes.id()) && !Discovery.hasDiscovered(p, badSign.id()),
                    "an unknown research / notes / sign in a reward fails the discovery without a crash and is not counted");
            craft(p, Items.GRAVEL);
            craft(p, Items.GRAVEL);
            check(h, n.getOrDefault("one", 0) == 1 && Discovery.hasDiscovered(p, one.id()), ".repeatable(1) is the same as once, got " + n);
            check(h, n.getOrDefault("onceAgain", 0) == 1 && Discovery.hasDiscovered(p, onceAgain.id()), ".repeatable().once() is once again, got " + n);
            craft(p, Items.GLASS);
            check(h, n.getOrDefault("upper", 0) == 1, ".on('CRAFT', ...) is case-insensitive");

            kill(h, p, EntityType.PIG);
            check(h, !n.containsKey("multi") && n.getOrDefault("notCow", 0) == 1, "several .when must all hold; .not() inverts: a pig, got " + n);
            kill(h, p, EntityType.COW);
            check(h, n.getOrDefault("multi", 0) == 1 && n.getOrDefault("notCow", 0) == 1, "a cow passes C.entity('cow') and C.player().creative().not(), got " + n);

            craft(p, Items.GRANITE);
            craft(p, Items.GRANITE);
            check(h, !n.containsKey("third"), "two of three");
            Discovery.forget(p, null);
            craft(p, Items.GRANITE);
            craft(p, Items.GRANITE);
            check(h, !n.containsKey("third"), "forgetting everything also resets the .count progress");
            craft(p, Items.GRANITE);
            check(h, n.getOrDefault("third", 0) == 1, "the third match after the reset fires, got " + n);

            check(h, throwsA(IllegalArgumentException.class, () -> new Discovery(rl("eidolonunchained:gametest/bad")).repeatable(0)), "repeatable(0)");
            check(h, throwsA(IllegalArgumentException.class, () -> new Discovery(rl("eidolonunchained:gametest/bad")).count(0)), "count(0)");
            check(h, throwsA(IllegalArgumentException.class, () -> new Discovery(rl("eidolonunchained:gametest/bad")).on("kill", "Not A Valid Id!")), ".on(kind, bad id)");
            var shown = new Discovery(rl("eidolonunchained:gametest/shown")).on("kill", "minecraft:pig").when(C.always());
            check(h, shown.toString().contains("kill") && shown.toString().contains("minecraft:pig"), "Discovery.toString names the trigger, got " + shown);
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void discoveryRewardEdges(GameTestHelper h) {
        var p = player(h);
        try {
            discover(p, "plain_msg").on("craft", "minecraft:cobblestone").message("Plain words, no lang key");
            var full = discover(p, "full_inv").on("craft", "minecraft:andesite").grantNotes(RITES.toString());
            discover(p, "two_offers").on("craft", "minecraft:diorite").offersPatronage(APOSTLE.toString()).offersPatronage(ELDRITCH.toString());
            Discoveries.endScripted();

            heard(p);
            craft(p, Items.COBBLESTONE);
            check(h, heard(p).chatContains("Plain words, no lang key"), ".message with plain text (no lang key) shows as it is");

            for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
            craft(p, Items.ANDESITE);
            var notesItem = elucent.eidolon.registries.Registry.RESEARCH_NOTES.get();
            var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8), e -> e.getItem().is(notesItem));
            check(h, notes(p).isEmpty() && dropped.size() == 1 && Discovery.hasDiscovered(p, full.id()), "grantNotes with a full inventory drops the notes, got " + dropped.size());
            dropped.forEach(Entity::discard);

            heard(p);
            craft(p, Items.DIORITE);
            check(h, heard(p).callings.size() == 1, "two .offersPatronage: one conversation at a time");
            check(h, Callings.wasCalled(p, APOSTLE) && !Callings.wasCalled(p, ELDRITCH), "the first god calls; the second is skipped while the first conversation runs");
            check(h, chat(p, "no"), "the answer is private");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Discovery> discoveryMap(String field) {
        try {
            var f = Discoveries.class.getDeclaredField(field);
            f.setAccessible(true);
            return (Map<ResourceLocation, Discovery>) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Runs the body (synchronously) against the discovery registry and puts the real set back afterwards. */
    private static void withDiscoverySnapshot(Runnable body) {
        var scripted = discoveryMap("SCRIPTED");
        var startup = discoveryMap("STARTUP");
        var savedScripted = new LinkedHashMap<>(scripted);
        var savedStartup = new LinkedHashMap<>(startup);
        try {
            body.run();
        } finally {
            scripted.clear();
            scripted.putAll(savedScripted);
            startup.clear();
            startup.putAll(savedStartup);
            Discoveries.endScripted();
        }
    }

    private static void discoveryRegistry(GameTestHelper h) {
        var p = player(h);
        try {
            withDiscoverySnapshot(() -> {
                var id = rl("eidolonunchained:gametest/registry_a");
                var first = Discoveries.create(id).on("craft", "minecraft:stick");
                var second = Discoveries.create(id).on("craft", "minecraft:stone");
                Discoveries.endScripted();
                check(h, Discoveries.all().contains(second) && !Discoveries.all().contains(first), "declared twice: the last one wins");

                var inert = Discoveries.create(rl("eidolonunchained:gametest/registry_inert")).grantFact("eidolonunchained:gametest_inert");
                Discoveries.endScripted();
                Discoveries.handle(new EventContext("craft").player(p).id(rl("minecraft:stick")));
                check(h, Discoveries.all().contains(inert) && !new PlayerHelper(p).knowsFact("eidolonunchained:gametest_inert"), "a discovery with no .on(...) never fires");

                var startupId = rl("eidolonunchained:gametest/registry_startup");
                var permanent = Discoveries.declareStartup(startupId).on("craft", "minecraft:stone");
                var shadow = Discoveries.create(startupId).on("craft", "minecraft:stick");
                Discoveries.endScripted();
                check(h, Discoveries.all().contains(permanent) && !Discoveries.all().contains(shadow), "a startup-script discovery keeps its id over a server script's");

                Discoveries.beginScripted();
                Discoveries.endScripted();
                check(h, Discoveries.all().contains(permanent) && !Discoveries.all().contains(second) && !Discoveries.all().contains(inert),
                        "a new scripted set (server start, /reload) replaces the old one; startup discoveries stay");
            });
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void discoveryMemoryAndSync(GameTestHelper h) {
        var p = player(h);
        var a = rl("eidolonunchained:gametest/mem_a");
        var b = rl("eidolonunchained:gametest/mem_b");
        try {
            outbound(p);
            check(h, !Discovery.hasDiscovered(p, a), "fresh player");
            Discovery.markDiscovered(p, a);
            Discovery.markDiscovered(p, b);
            var sent = outbound(p).synced;
            check(h, !sent.isEmpty() && sent.get(sent.size() - 1).containsAll(List.of(a.toString(), b.toString())), "each mark sends the whole set to the client, got " + sent);
            Discovery.forget(p, a);
            sent = outbound(p).synced;
            check(h, !sent.isEmpty() && sent.get(sent.size() - 1).contains(b.toString()) && !sent.get(sent.size() - 1).contains(a.toString())
                    && Discovery.hasDiscovered(p, b) && !Discovery.hasDiscovered(p, a), "forgetting one id keeps the other and re-syncs, got " + sent);
            Discovery.forget(p, null);
            sent = outbound(p).synced;
            check(h, !sent.isEmpty() && !sent.get(sent.size() - 1).contains(b.toString()) && !Discovery.hasDiscovered(p, b) && Discovery.count(p, b) == 0, "forgetting everything empties the client's set");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- KubeJS event objects, patron listener, announcement ----

    private static void kubejsEventObjects(GameTestHelper h) {
        var p = player(h);
        try {
            var granted = new PatronEventJS(p, APOSTLE, null, true);
            check(h, granted.getEntity() == p && granted.getDeity().equals(APOSTLE.toString()) && granted.getPrevious() == null && granted.isGranted(), "PatronEventJS: a pledge");
            var revoked = new PatronEventJS(p, SPIRIT, APOSTLE, false);
            check(h, APOSTLE.toString().equals(revoked.getPrevious()) && !revoked.isGranted() && revoked.getDeity().equals(SPIRIT.toString()), "PatronEventJS: a revoke with the previous major patron");

            var deity = Deities.find(APOSTLE);
            var change = new ReputationEventJS(new ReputationEvent.Change(deity, p, 2.0, 7.5));
            check(h, change.getEntity() == p && change.getDeity().equals(APOSTLE.toString()) && change.getOldRep() == 2.0 && change.getNewRep() == 7.5
                    && change.getStage() == null && !change.isMajor(), "ReputationEventJS: a change");
            var acolyte = deity.getProgression().getSteps().firstEntry().getValue();
            var unlock = new ReputationEventJS(new ReputationEvent.Unlock(deity, p, acolyte));
            check(h, acolyte.id().toString().equals(unlock.getStage()) && unlock.isMajor() == acolyte.major(), "ReputationEventJS: a stage unlock");

            withDiscoverySnapshot(() -> {
                var d = new DiscoveriesEventJS(p.server).discover("gametest/evjs_" + p.getUUID().toString().substring(0, 8));
                check(h, d.id().getNamespace().equals(EidolonUnchained.MOD_ID) && d.id().getPath().startsWith("gametest/evjs_"), "event.discover('bare/path') gets this mod's namespace, got " + d.id());
                check(h, !Discoveries.all().contains(d), "it joins the live set when the event ends (endScripted), not before");
                Discoveries.endScripted();
                check(h, Discoveries.all().contains(d), "and then it is live");
            });
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void patronChangeListener(GameTestHelper h) {
        ensureSpirit();
        var log = new ArrayList<String>();
        var previousListener = Patrons.onChanged;
        Patrons.onChanged = (pl, deity, previous, granted) -> {
            log.add(deity + "|" + previous + "|" + granted);
            previousListener.changed(pl, deity, previous, granted);
        };
        var p = player(h);
        try {
            check(h, Patrons.pledge(p, APOSTLE) == null && log.equals(List.of(APOSTLE + "|null|true")), "a pledge: no previous major, granted, got " + log);
            check(h, Patrons.pledge(p, SPIRIT) == null && log.size() == 2 && log.get(1).equals(SPIRIT + "|" + APOSTLE + "|true"), "a minor pledge reports the current major as previous, got " + log);
            Patrons.revoke(p, SPIRIT, 0);
            check(h, log.get(log.size() - 1).equals(SPIRIT + "|" + APOSTLE + "|false"), "a revoke is granted=false, got " + log);
            Patrons.revoke(p, APOSTLE, 0);
            check(h, log.get(log.size() - 1).endsWith("|false") && log.get(log.size() - 1).startsWith(APOSTLE.toString()), "revoking the major, got " + log);
            Patrons.onChanged = (pl, deity, previous, granted) -> {
                throw new IllegalStateException("script bug");
            };
            check(h, Patrons.pledge(p, ELDRITCH) == null && Patrons.pledged(p, ELDRITCH), "a throwing patronChanged listener does not break a pledge");
            h.succeed();
        } finally {
            Patrons.onChanged = previousListener;
            leave(p);
        }
    }

    private static void pledgeAnnouncement(GameTestHelper h) {
        var p = player(h);
        try {
            outbound(p);
            Patrons.pledge(p, APOSTLE);
            var o = outbound(p);
            check(h, o.titles.size() == 1 && o.titles.get(0).getString().equals(Patrons.deityName(APOSTLE).getString()), "a pledge shows the god's name as a title");
            check(h, o.titles.get(0).getStyle().getColor() != null && o.titles.get(0).getStyle().getColor().getValue() == Patrons.deityColor(APOSTLE), "...in the god's colour");
            check(h, o.subtitles.size() == 1 && key(o.subtitles.get(0)).equals("eidolonunchained.patron.title.pledged"), "...with 'pledged' beneath");
            Patrons.revoke(p, APOSTLE, 0);
            o = outbound(p);
            check(h, o.titles.size() == 1 && o.subtitles.size() == 1 && key(o.subtitles.get(0)).equals("eidolonunchained.patron.title.revoked"), "a revoke shows 'revoked'");
            check(h, Patrons.deityName(rl("eidolonunchained:some_odd_god")).getString().equals("Some Odd God"), "deityName falls back to the id's path in title case");
            check(h, Patrons.deityColor(rl("eidolonunchained:nobody")) == 0xFFFFFF, "unknown god: white");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private record Outbound(List<Component> titles, List<Component> subtitles, List<List<String>> synced) {
    }

    private static Component textOf(Packet<?> packet) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.write(buf);
            return buf.readComponent();
        } finally {
            buf.release();
        }
    }

    /** Everything the player was sent since last asked (this drains the channel): titles, subtitles and discovery syncs. */
    private static Outbound outbound(ServerPlayer p) {
        var channel = (EmbeddedChannel) p.connection.connection.channel();
        var titles = new ArrayList<Component>();
        var subtitles = new ArrayList<Component>();
        var synced = new ArrayList<List<String>>();
        for (Object m; (m = channel.readOutbound()) != null; ) {
            if (m instanceof ClientboundSetTitleTextPacket t) titles.add(textOf(t));
            else if (m instanceof ClientboundSetSubtitleTextPacket s) subtitles.add(textOf(s));
            else if (m instanceof ClientboundCustomPayloadPacket c && EU_CHANNEL.equals(c.getIdentifier())) {
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    buf.readUnsignedByte();
                    var packet = DiscoveriesPacket.decode(buf);
                    if (buf.readableBytes() == 0) synced.add(packet.ids());
                } catch (RuntimeException notDiscoveries) {
                } finally {
                    buf.release();
                }
            }
        }
        return new Outbound(titles, subtitles, synced);
    }

    // ---- PlayerHelper and its soul ----

    private static void playerHelperApi(GameTestHelper h) {
        ensureGods();
        var p = player(h);
        try {
            var hp = new PlayerHelper(p);
            var storm = "eu_examples:storm";
            hp.removeSign(storm);
            check(h, !hp.knowsSign(storm), "sign unknown");
            hp.grantSign(storm);
            check(h, hp.knowsSign(storm) && hp.knownSigns().contains(storm), "grantSign / knowsSign / knownSigns");
            hp.removeSign(storm);
            check(h, !hp.knowsSign(storm) && !hp.knownSigns().contains(storm), "removeSign");
            hp.grantRune("eidolon:sin");
            check(h, hp.knowsRune("eidolon:sin"), "grantRune / knowsRune");
            hp.removeRune("eidolon:sin");
            check(h, !hp.knowsRune("eidolon:sin"), "removeRune");
            var fact = "eidolonunchained:gametest_helper_fact";
            hp.grantFact(fact);
            check(h, hp.knowsFact(fact), "grantFact / knowsFact");
            hp.removeFact(fact);
            check(h, !hp.knowsFact(fact), "removeFact");
            hp.removeResearch(RITES.toString());
            check(h, !hp.knowsResearch(RITES.toString()), "research unknown");
            hp.grantResearch(RITES.toString());
            check(h, hp.knowsResearch(RITES.toString()), "grantResearch / knowsResearch");
            hp.removeResearch(RITES.toString());
            check(h, !hp.knowsResearch(RITES.toString()), "removeResearch");
            hp.grantResearchSilently(RITES.toString());
            check(h, hp.knowsResearch(RITES.toString()), "grantResearchSilently");

            var god = MERGE_GOD.toString();
            hp.addReputation(god, 5);
            check(h, hp.reputation(god) == 5, "addReputation, got " + hp.reputation(god));
            hp.subtractReputation(god, 2);
            check(h, hp.reputation(god) == 3, "subtractReputation, got " + hp.reputation(god));
            hp.setReputation(god, 15);
            check(h, hp.reputation(god) == 15 && "eidolonunchained:gt_m1".equals(hp.stage(god)), "setReputation; stage(), got " + hp.stage(god));
            hp.setReputation(god, 25);
            check(h, "eidolonunchained:gt_m2".equals(hp.stage(god)), "stage() follows the reputation, got " + hp.stage(god));
            check(h, !hp.isLocked(god) && hp.isLocked(APOSTLE.toString()), "isLocked: a free god is open, an unpledged major god is locked");

            check(h, throwsA(IllegalArgumentException.class, () -> hp.reputation("eidolonunchained:nope")), "reputation: unknown deity");
            check(h, throwsA(IllegalArgumentException.class, () -> hp.addReputation("eidolonunchained:nope", 1)), "addReputation: unknown deity");
            check(h, throwsA(IllegalArgumentException.class, () -> hp.stage("eidolonunchained:nope")), "stage: unknown deity");
            check(h, throwsA(IllegalArgumentException.class, () -> hp.grantSign("eidolonunchained:nope")), "grantSign: unknown sign");
            check(h, throwsA(IllegalArgumentException.class, () -> hp.knowsRune("eidolonunchained:nope")), "knowsRune: unknown rune");
            check(h, throwsA(IllegalArgumentException.class, () -> hp.grantResearch("eidolonunchained:nope")), "grantResearch: unknown research");

            var soul = hp.soul();
            check(h, soul.isPresent(), "a player has a soul");
            soul.setMaxMana(40);
            soul.setMana(30);
            check(h, soul.getMaxMana() == 40 && soul.getMana() == 30 && soul.getHasMana(), "setMaxMana / setMana / getHasMana");
            soul.takeMana(5);
            check(h, soul.getMana() == 25, "takeMana, got " + soul.getMana());
            soul.giveMana(10);
            check(h, soul.getMana() == 35, "giveMana, got " + soul.getMana());
            float before = soul.getMana();
            hp.expendMana(10);
            check(h, soul.getMana() < before, "expendMana spends mana as a spell would, got " + soul.getMana());
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            before = soul.getMana();
            hp.expendMana(10);
            check(h, soul.getMana() == before, "creative players pay nothing");
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            soul.setMaxEtherealHealth(10);
            soul.setEtherealHealth(4);
            check(h, soul.getMaxEtherealHealth() == 10 && soul.getEtherealHealth() == 4, "ethereal health");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- mana floor against changes from outside (D50.4), config ----

    private static void manaFloorOutsideChanges(GameTestHelper h) {
        var p = player(h);
        var soul = soul(p);
        float base = soul.getMaxMagic();
        steps(h, p,
                () -> {
                    award(h, p, "minecraft:adventure/avoid_vibration");
                    check(h, Patrons.pledge(p, ELDRITCH) == null, "pledged");
                    Patrons.setReputation(p, ELDRITCH, 20);
                    Patrons.refresh(p);
                    check(h, soul.getMaxMagic() == Math.max(base, 80), "Witness: max mana 80, got " + soul.getMaxMagic());
                    check(h, cmd(p, "eu mana max @s 200") == 1 && soul.getMaxMagic() == 200, "/eu mana max above the floor is Eidolon's own max now, got " + soul.getMaxMagic());
                },
                () -> {
                    check(h, soul.getMaxMagic() == 200 && Patrons.manaFloor(p) == 80, "the raise stays (floor 80 is below it), got " + soul.getMaxMagic());
                    check(h, cmd(p, "eu mana max @s 20") == 1 && soul.getMaxMagic() == 80, "/eu mana max below the floor is held at the floor, got " + soul.getMaxMagic());
                    check(h, cmd(p, "eu mana set @s 999") == 1 && soul.getMagic() <= 80, "mana is capped by the floor, got " + soul.getMagic());
                },
                () -> {
                    Patrons.revoke(p, null, 0);
                    check(h, soul.getMaxMagic() == 20 && soul.getMagic() <= 20, "revoked: max mana back to the 20 set by the command, got " + soul.getMaxMagic());
                });
    }

    private static void configPatronRequired(GameTestHelper h) {
        var cfg = EUConfig.PATRON_REQUIRED_FOR_EIDOLON_DEITIES;
        boolean was = cfg.get();
        var p = player(h);
        try {
            check(h, Patrons.isRequired(LIGHT) == was && Patrons.isRequired(DARK) == was, "Eidolon's gods follow patronRequiredForEidolonDeities");
            EUGameTests.cfg(cfg, !was);
            check(h, Patrons.isRequired(LIGHT) == !was && Patrons.isRequired(DARK) == !was, "the option is read live");
            check(h, Patrons.isRequired(APOSTLE) && Patrons.isRequired(ELDRITCH), "scripted gods keep their own setting");
            Patrons.refresh(p);
            check(h, rep(p).hasLock(p.getUUID(), LIGHT, Patrons.LOCK_KEY) == !was, "refresh moves EU's lock on the Light with the config");
            EUGameTests.cfg(cfg, was);
            Patrons.refresh(p);
            check(h, rep(p).hasLock(p.getUUID(), LIGHT, Patrons.LOCK_KEY) == was, "and back");
            h.succeed();
        } finally {
            EUGameTests.cfg(cfg, was);
            leave(p);
        }
    }

    // ---- conditions: edges ----

    private static void conditionEdges(GameTestHelper h) {
        var p = player(h);
        try {
            var level = h.getLevel();
            var pos = p.blockPosition();
            check(h, C.biome("#minecraft:is_overworld").test(p) == level.getBiome(pos).is(BiomeTags.IS_OVERWORLD) && !C.biome("#minecraft:is_nether").test(p), "biome '#tag'");
            check(h, !C.structure("#minecraft:village").test(p) && !C.structure("minecraft:no_such_structure").test(p), "structure '#tag' and an unknown id: not inside");
            h.setBlock(new BlockPos(5, 1, 5), Blocks.OAK_LOG);
            check(h, C.near("#minecraft:logs", 2).test(p) && !C.near("#minecraft:planks", 2).test(p), "near '#tag'");
            h.setBlock(new BlockPos(5, 1, 5), Blocks.AIR);
            check(h, throwsA(IllegalArgumentException.class, () -> C.dimension("Not Valid!")), "a bad dimension id is a script error");

            var base = C.entity("minecraft:zombie");
            var named = base.named("Eve");
            var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 6));
            check(h, base.test(zombie) && !named.test(zombie), "narrowing returns a copy: the base condition is unchanged");
            zombie.setCustomName(Component.literal("Eve"));
            check(h, named.test(zombie) && named.describe().contains("zombie") && named.describe().contains("Eve") && !base.describe().contains("Eve"), "describe() names every part");
            check(h, throwsA(IllegalArgumentException.class, () -> C.entity().nbt("{not snbt")) && throwsA(IllegalArgumentException.class, () -> C.item("minecraft:stick").nbt("{not snbt")), "bad SNBT is a script error");

            var stick = new ItemStack(Items.STICK, 3);
            var counted = C.item("minecraft:stick").count(5);
            check(h, C.item("minecraft:stick").test(stick) && !counted.test(stick), "count narrows a copy");
            check(h, !C.item("minecraft:stick").named("x").test(stick) && !C.item("#minecraft:logs").test(stick), "item named / tag: no");
            var sword = new ItemStack(Items.DIAMOND_SWORD);
            check(h, !C.item("minecraft:diamond_sword").enchanted("minecraft:sharpness").test(sword), "not enchanted");
            sword.enchant(Enchantments.SHARPNESS, 1);
            check(h, C.item("minecraft:diamond_sword").enchanted("minecraft:sharpness").test(sword) && !C.item("minecraft:diamond_sword").enchanted("minecraft:no_such_enchantment").test(sword),
                    "enchanted(id) = level 1; an unknown enchantment is false");

            check(h, C.all().test(p) && !C.any().test(p), "all() of nothing holds, any() of nothing does not");
            check(h, C.always().test("anything") && !C.player().test("anything"), "an unknown subject: an empty context");
            var rite = rl("eu_examples:storm_rite");
            var ctx = new EventContext("ritual").id(rite);
            check(h, C.ritual(rite.toString()).matches(ctx) && "eu_examples:storm_rite".equals(ctx.getId()) && "ritual".equals(ctx.getKind()), "EventContext id / kind / ritual");
            ctx.with("deity", null);
            check(h, ctx.idOf("deity") == null && C.deity(APOSTLE.toString()).negate().matches(ctx), "EventContext.with(key, null) adds nothing");
            check(h, EventContext.of(ctx) == ctx, "EventContext.of passes a context through");

            check(h, !C.player().reputation("eidolonunchained:nope", 0).test(p), "reputation with an unknown god is false, not a crash");
            check(h, !C.player().stage(APOSTLE.toString(), "eu_examples:no_such_stage").test(p) && !C.player().stage("eidolonunchained:nope", "a:b").test(p), "stage: unknown stage or god");
            check(h, !C.player().effect("minecraft:no_such_effect").test(p) && !C.player().advancement("minecraft:no/such_advancement").test(p), "unknown effect / advancement: false");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND_SWORD));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            check(h, C.player().holding(C.item("minecraft:diamond_sword")).test(p) && C.player().wearing(C.item("minecraft:iron_chestplate")).test(p), "holding the off hand, wearing a chest piece");
            check(h, C.player().hasPatron().not().test(p) && C.player().creative().not().test(p) == !p.isCreative(), ".not() on narrowed player conditions");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Day, night and rain: own batch (the clock and the weather are the world's). */
    private static void conditionTimeWeather(GameTestHelper h) {
        var level = h.getLevel();
        var p = player(h);
        long t0 = level.getDayTime();
        level.setDayTime(6000);
        h.runAfterDelay(3, () -> {
            try {
                check(h, C.day().test(p) && !C.night().test(p), "noon is day");
                level.setDayTime(18000);
            } catch (RuntimeException e) {
                leave(p);
                level.setDayTime(t0);
                throw e;
            }
            h.runAfterDelay(3, () -> {
                try {
                    check(h, C.night().test(p) && !C.day().test(p), "midnight is night");
                    level.setWeatherParameters(0, 6000, true, false);
                } catch (RuntimeException e) {
                    leave(p);
                    level.setDayTime(t0);
                    throw e;
                }
                h.runAfterDelay(40, () -> {      // the rain level climbs 0.01 a tick; raining is above 0.2
                    try {
                        check(h, C.raining().test(p) && level.isRaining(), "raining");
                        level.setWeatherParameters(6000, 0, false, false);
                    } catch (RuntimeException e) {
                        level.setWeatherParameters(6000, 0, false, false);
                        leave(p);
                        level.setDayTime(t0);
                        throw e;
                    }
                    h.runAfterDelay(60, () -> {
                        try {
                            check(h, !C.raining().test(p), "clear again");
                            h.succeed();
                        } finally {
                            level.setWeatherParameters(6000, 0, false, false);
                            level.setDayTime(t0);
                            leave(p);
                        }
                    });
                });
            });
        });
    }

    // ---- commands: permissions and what they print ----

    private static int cmdAt(ServerPlayer p, int permission, String command) {
        return p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(permission), command);
    }

    private static void commandPermissions(GameTestHelper h) {
        var p = player(h);
        try {
            var soul = soul(p);
            float mana = soul.getMagic();
            var whispers = rl("eu_examples:deep_dark_whispers");
            check(h, cmdAt(p, 0, "eu patron set @s eu_examples:apostle_of_the_soul_deity") == 0 && !Patrons.pledged(p, APOSTLE), "/eu patron needs level 2");
            check(h, cmdAt(p, 0, "eu patron get @s") == 0 && cmdAt(p, 0, "eu patron revoke @s") == 0, "/eu patron get / revoke need level 2");
            check(h, cmdAt(p, 0, "eu mana set @s 3") == 0 && cmdAt(p, 0, "eu mana get @s") == 0 && soul.getMagic() == mana, "/eu mana needs level 2");
            check(h, cmdAt(p, 0, "eu discoveries grant eu_examples:deep_dark_whispers") == 0 && !Discovery.hasDiscovered(p, whispers), "/eu discoveries grant needs level 2");
            Discovery.markDiscovered(p, whispers);
            check(h, cmdAt(p, 0, "eu discoveries reset") == 0 && cmdAt(p, 0, "eu discoveries reset eu_examples:deep_dark_whispers") == 0 && Discovery.hasDiscovered(p, whispers), "/eu discoveries reset needs level 2");
            check(h, cmdAt(p, 0, "eu discoveries list") == Discoveries.all().size(), "/eu discoveries list needs no permission");
            check(h, cmdAt(p, 2, "eu patron set @s eu_examples:apostle_of_the_soul_deity") == 1 && Patrons.pledged(p, APOSTLE), "level 2 may");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void collectKeys(Component c, List<TranslatableContents> out) {
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t);
            for (var arg : t.getArgs()) if (arg instanceof Component inner) collectKeys(inner, out);
        }
        for (var sibling : c.getSiblings()) collectKeys(sibling, out);
    }

    private static void commandPatronOutput(GameTestHelper h) {
        var p = player(h);
        try {
            Callings.offer(p, LIGHT);
            check(h, chat(p, "no"), "the Light is refused (callAgainAfter 1200 s)");
            Callings.offer(p, APOSTLE);
            check(h, chat(p, "begone"), "the Apostle is asked and never answered");
            callings(p).getCompound("next").putLong(DARK.toString(), h.getLevel().getGameTime() - 1);
            heard(p);
            check(h, cmd(p, "eu patron get @s") == 0, "/eu patron get: no major patron");
            var keys = new ArrayList<TranslatableContents>();
            for (var line : heard(p).chat()) collectKeys(line, keys);
            var names = keys.stream().map(TranslatableContents::getKey).toList();
            check(h, names.stream().anyMatch(k -> k.contains("patron.get")), "it prints the patrons and callings, got " + names);
            check(h, names.contains("command.eidolonunchained.patron.calling_no"), "a refused calling reads 'said no', got " + names);
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- helpers ----

    /** A test discovery that only fires for this player (it stays inert after the player leaves). */
    private static Discovery discover(ServerPlayer p, String name) {
        var id = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest/" + name + "_" + p.getUUID().toString().substring(0, 8));
        return Discoveries.create(id).when(ctx -> ctx.getPlayer() == p);
    }

    /** Registers the free test spirit once (declared not required before Eidolon sees it, so no one is ever locked). */
    private static void ensureSpirit() {
        if (Deities.find(SPIRIT) != null) return;
        Patrons.declare(SPIRIT, false, null, Map.of());
        Deities.register(new Deity(SPIRIT, 200, 200, 255) {
            @Override
            public void onReputationUnlock(Player player, ResourceLocation lock) {
            }

            @Override
            public void onReputationLock(Player player, ResourceLocation lock) {
            }
        });
    }

    /** Each step two ticks after the last (end-of-tick refreshes land in between), then success; the player always leaves. */
    private static void steps(GameTestHelper h, ServerPlayer p, Runnable... steps) {
        step(h, p, steps, 0);
    }

    private static void step(GameTestHelper h, ServerPlayer p, Runnable[] steps, int i) {
        try {
            steps[i].run();
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
        if (i + 1 < steps.length) h.runAfterDelay(2, () -> step(h, p, steps, i + 1));
        else {
            leave(p);
            h.succeed();
        }
    }

    /** The player types in chat (Forge's ServerChatEvent, as the server posts it); true when it was kept private. */
    private static boolean chat(ServerPlayer p, String text) {
        var event = new ServerChatEvent(p, text, Component.literal(text));
        MinecraftForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    private static int cmd(ServerPlayer p, String command) {
        return p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), command);
    }

    private static void craft(ServerPlayer p, net.minecraft.world.item.Item item) {
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(p, new ItemStack(item), new SimpleContainer(1)));
    }

    /** One end-of-tick for the player at this tick count (EU's tracker reads location and knowledge by tick count). */
    private static void playerTick(ServerPlayer p, int tickCount) {
        p.tickCount = tickCount;
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
    }

    private static void killForgotten(GameTestHelper h, ServerPlayer p) {
        var mob = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 6));
        mob.setCustomName(Component.literal("The Forgotten"));
        mob.hurt(p.damageSources().playerAttack(p), Float.MAX_VALUE);
        if (mob.isAlive()) mob.kill();
    }

    private static IReputation rep(ServerPlayer p) {
        return p.server.overworld().getCapability(IReputation.INSTANCE).resolve().orElseThrow();
    }

    private static ISoul soul(ServerPlayer p) {
        return p.getCapability(ISoul.INSTANCE).resolve().orElseThrow();
    }

    private static CompoundTag callings(ServerPlayer p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(EidolonUnchained.MOD_ID).getCompound("callings");
    }

    /** What reached the player since last asked: system chat / action-bar lines, and what gods said (CallingPacket). */
    private record Heard(List<Component> chat, List<CallingPacket> callings) {
        boolean chatHasKey(String key) {
            return chat.stream().anyMatch(c -> key(c).equals(key));
        }

        boolean chatContains(String text) {
            return chat.stream().anyMatch(c -> c.getString().contains(text));
        }

        boolean saidText(String text) {
            return callings.stream().flatMap(c -> c.lines().stream()).anyMatch(l -> l.getString().equals(text));
        }

        boolean saidKey(String key) {
            return callings.stream().flatMap(c -> c.lines().stream()).anyMatch(l -> key(l).equals(key));
        }
    }

    private static Heard heard(ServerPlayer p) {
        var channel = (EmbeddedChannel) p.connection.connection.channel();
        var chat = new ArrayList<Component>();
        var callings = new ArrayList<CallingPacket>();
        for (Object m; (m = channel.readOutbound()) != null; ) {
            if (m instanceof ClientboundSystemChatPacket c) chat.add(c.content());
            else if (m instanceof ClientboundCustomPayloadPacket c && EU_CHANNEL.equals(c.getIdentifier())) {
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    buf.readUnsignedByte();                              // SimpleChannel's message index
                    var packet = CallingPacket.decode(buf);
                    if (buf.readableBytes() == 0) callings.add(packet);   // EU's other packets don't decode as one
                } catch (RuntimeException notACalling) {
                } finally {
                    buf.release();
                }
            }
        }
        return new Heard(chat, callings);
    }

    private static List<String> keys(CallingPacket p) {
        return p.lines().stream().map(GodsGameTests::key).toList();
    }

    private static String key(Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey() : c.getString();
    }
}
