package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DialogueBuilder;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discoveries;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.dialogue.Dialogue;
import com.bluelotuscoding.eidolonunchained.dialogue.DialogueProvider;
import com.bluelotuscoding.eidolonunchained.kubejs.EUBinding;
import com.bluelotuscoding.eidolonunchained.network.CallingPacket;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.world.WorldEvents;
import elucent.eidolon.api.deity.Deity;
import elucent.eidolon.api.spells.SignSequence;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.common.spell.PrayerSpell;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.registries.Spells;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.kill;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * In-game proofs of dialogue (Wave C, D64): effigy prayer with kinds, gates, cooldowns, answers, refusals and silence;
 * typed talk with topics, fallback, goodbye and timeout; unprompted speech from discoveries under the speech limit;
 * deed memory with placeholders and conditions; the AI hook; the example gods' dialogue and the Apostle's villager
 * seek-out. A test oracle (patronRequired false) is declared here; each test has its own player and removes it.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class DialogueGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation ORACLE = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_oracle");
    private static final ResourceLocation LIGHT = Deities.LIGHT_DEITY_ID;
    private static final ResourceLocation DARK = Deities.DARK_DEITY_ID;
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation EU_CHANNEL = new ResourceLocation(EidolonUnchained.MOD_ID, "main");
    private static final Conditions C = Conditions.INSTANCE;
    /** What the oracle's callbacks did, per player. */
    private static final Map<UUID, List<String>> RAN = new ConcurrentHashMap<>();
    private static PrayerSpell oraclePrayer;

    public DialogueGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("prayer_at_effigy", DialogueGameTests::prayerAtEffigy));
        t.add(test("prayer_gate_cooldown", DialogueGameTests::prayerGateCooldown));
        t.add(test("prayer_answers_refusal_silence", DialogueGameTests::prayerAnswersRefusalSilence));
        t.add(test("prayer_listen_words", DialogueGameTests::prayerListenWords));
        t.add(test("talk_topics", DialogueGameTests::talkTopics));
        t.add(test("speech_limit", DialogueGameTests::speechLimit));
        t.add(test("deed_memory", DialogueGameTests::deedMemory));
        t.add(test("ai_hook", DialogueGameTests::aiHook));
        t.add(test("builder_errors", DialogueGameTests::builderErrors));
        t.add(test("one_conversation", DialogueGameTests::oneConversation));
        t.add(test("examples", DialogueGameTests::examples));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_dialogue_slow", EidolonUnchained.MOD_ID + ".dialogue.talk_timeout",
                STRUCTURE, 400, 0, true, DialogueGameTests::talkTimeout));
        t.add(test("demand_goblet_met", DialogueGameTests::demandGobletMet));
        t.add(test("demand_timeout", DialogueGameTests::demandTimeout));
        t.add(test("demand_player_kill", DialogueGameTests::demandPlayerKill));
        // alone in its batch: it sets day and night
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_dialogue_night", EidolonUnchained.MOD_ID + ".dialogue.apostle_seeks_villager_killer",
                STRUCTURE, 200, 0, true, DialogueGameTests::apostleSeeksVillagerKiller));
        return EUGameTests.only(t);
    }

    /** Eidolon's effigy is waterlogged by default: its water would wash away a goblet placed beside it. */
    private static net.minecraft.world.level.block.state.BlockState dryEffigy() {
        return Registry.STRAW_EFFIGY.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false);
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_dialogue", EidolonUnchained.MOD_ID + ".dialogue." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- prayer ----

    /** Eidolon's prayer (SpellCastEvent.Post) near an effigy opens the oracle's listen; the kind's context is at the effigy. */
    private static void prayerAtEffigy(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            var name = p.getDisplayName().getString();
            h.setBlock(new BlockPos(6, 1, 4), dryEffigy());
            var effigy = h.absolutePos(new BlockPos(6, 1, 4));
            heard(p);
            MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(oraclePrayer, h.getLevel(), p.blockPosition(), p, new SignSequence()));
            var said = heard(p);
            check(h, said.callings.size() == 1 && said.callings.get(0).awaitAnswer(), "the prayer opens one awaiting line set, got " + said.callings);
            check(h, said.saidText("Oracle hears " + name) && said.callings.get(0).lines().get(1).getString().startsWith("(sign, gated"),
                    "the listen line and the kinds, got " + texts(said));
            check(h, Dialogue.isOpen(p), "listening");
            check(h, chat(p, "show me an omen"), "the answer is private");
            check(h, heard(p).saidText("Oracle at the effigy"), "an extra word chooses the kind");
            check(h, ran(p).contains("sign@" + effigy.toShortString()), "the callback ran with the effigy as the place, got " + ran(p));
            check(h, !Dialogue.isOpen(p), "an answered prayer (not opensTalk) closes");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Reputation gate, cooldown kept in the player's data, too soon = refusal with its cost. */
    private static void prayerGateCooldown(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            long now = h.getLevel().getGameTime();
            heard(p);
            check(h, Dialogue.pray(p, ORACLE, "gated"), "judged");
            check(h, heard(p).saidText("Oracle: not you") && ran(p).contains("cost"), "under the gate: the refusal and its cost");
            check(h, Dialogue.cooldownUntil(p, ORACLE, "gated") == now + 60 * 20, "the cooldown starts, got " + (Dialogue.cooldownUntil(p, ORACLE, "gated") - now));
            check(h, data(p).getCompound("cooldowns").getLong("gated") == now + 60 * 20, "kept in the persisted player data");
            Patrons.setReputation(p, ORACLE, 20);
            ran(p).clear();
            Dialogue.pray(p, ORACLE, "gated");
            check(h, heard(p).saidText("Oracle: not you") && ran(p).equals(List.of("cost")), "too soon: refused, even over the gate");
            check(h, Dialogue.cooldownUntil(p, ORACLE, "gated") == now + 60 * 20, "too soon does not restart the cooldown");
            data(p).getCompound("cooldowns").putLong("gated", now - 1);       // it ran out
            Dialogue.pray(p, ORACLE, "gated");
            var said = heard(p);
            check(h, said.saidText("Oracle: granted 0") && ran(p).contains("gated"), "over the gate and in time: answered, got " + texts(said)
                    + " ran " + ran(p) + " rep " + new PlayerHelper(p).reputation(ORACLE.toString()) + " cd " + (Dialogue.cooldownUntil(p, ORACLE, "gated") - now));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** The first answer whose conditions hold; a refusal with no lines (and a silent answer) is silence. */
    private static void prayerAnswersRefusalSilence(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            heard(p);
            Dialogue.pray(p, ORACLE, "order");
            check(h, heard(p).saidText("Oracle: second") && ran(p).equals(List.of("second")), "without gold the second answer");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLD_INGOT));
            Dialogue.pray(p, ORACLE, "order");
            check(h, heard(p).saidText("Oracle: first"), "holding gold the first answer (the offering)");
            Dialogue.pray(p, ORACLE, "hush");
            var said = heard(p);
            check(h, said.callings.size() == 1 && said.callings.get(0).lines().isEmpty() && said.chatHasKey("eidolonunchained.dialogue.silence"),
                    "refuse() with no lines: silence, got " + texts(said) + " / " + said.chat);
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Listening: unclear words are private and keep listening, goodbye closes; the script API; unknown kinds throw. */
    private static void prayerListenWords(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            check(h, EUBinding.INSTANCE.pray(p, ORACLE.toString()), "EidolonUnchained.pray(player, god) listens");
            heard(p);
            check(h, chat(p, "hmm what") && heard(p).chatHasKey("eidolonunchained.dialogue.unclear") && Dialogue.isOpen(p), "unclear: private, says the kinds, still listening");
            check(h, chat(p, "be well") && heard(p).saidText("Oracle: go well") && !Dialogue.isOpen(p), "a goodbye phrase closes");
            check(h, !chat(p, "hello"), "closed: chat is public again");
            check(h, EUBinding.INSTANCE.pray(p, ORACLE.toString(), "order") && heard(p).saidText("Oracle: second"), "pray(player, god, kind) judges at once");
            try {
                Dialogue.pray(p, ORACLE, "nope");
                h.fail("an unknown kind throws");
            } catch (IllegalArgumentException expected) {
            }
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- demands ----

    /** At an effigy: the god demands a filled goblet; the answer and its .run wait until one stands before the effigy. */
    private static void demandGobletMet(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        h.setBlock(new BlockPos(6, 1, 4), dryEffigy());
        try {
            MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(oraclePrayer, h.getLevel(), p.blockPosition(), p, new SignSequence()));
            heard(p);
            chat(p, "cup");
            var said = heard(p);
            check(h, said.saidText("Oracle: fill the cup") && !said.saidText("Oracle: the cup is full") && Dialogue.hasDemand(p) && !ran(p).contains("cup"),
                    "the demand is said; the answer waits, got " + texts(said));
            check(h, !Dialogue.pray(p, ORACLE, "order") && !Dialogue.pray(p, ORACLE, null), "no other prayer while it waits");
            check(h, !chat(p, "hello"), "chat is public meanwhile");
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
        h.runAfterDelay(25, () -> {
            try {
                check(h, Dialogue.hasDemand(p) && heard(p).callings.isEmpty(), "no goblet yet: still waiting");
                var cup = h.absolutePos(new BlockPos(7, 1, 4));            // beside the effigy
                h.getLevel().setBlockAndUpdate(cup, Registry.GOBLET.get().defaultBlockState());
                ((elucent.eidolon.common.tile.GobletTileEntity) h.getLevel().getBlockEntity(cup)).setEntityType(EntityType.PIG);
            } catch (RuntimeException e) {
                leave(p);
                throw e;
            }
            h.runAfterDelay(25, () -> {                                 // past the once-a-second check
                try {
                    check(h, heard(p).saidText("Oracle: the cup is full") && ran(p).contains("cup") && !Dialogue.hasDemand(p), "filled: the answer and its .run");
                    h.succeed();
                } finally {
                    leave(p);
                }
            });
        });
    }

    /** A demanded kill: the wrong mob does not count; out of time, the refusal and its cost. */
    private static void demandTimeout(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            heard(p);
            Dialogue.pray(p, ORACLE, "slay");
            check(h, heard(p).saidText("Oracle: slay a zombie") && Dialogue.hasDemand(p), "the demand");
            kill(h, p, EntityType.PIG);
            check(h, Dialogue.hasDemand(p) && heard(p).callings.isEmpty(), "a pig is not a zombie");
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
        h.runAfterDelay(70, () -> {
            try {
                var said = heard(p);
                check(h, said.saidText("Oracle: too slow") && ran(p).equals(List.of("slay cost")) && !Dialogue.hasDemand(p), "timed out: refusal and cost, got " + texts(said));
                Dialogue.pray(p, ORACLE, "slay");
                kill(h, p, EntityType.ZOMBIE);
                check(h, heard(p).saidText("Oracle: slain") && ran(p).contains("slay"), "a zombie near the prayer place meets it");
                Dialogue.pray(p, ORACLE, "slay");
            } finally {
                leave(p);
            }
            h.runAfterDelay(25, () -> {
                check(h, !Dialogue.hasDemand(p), "the player left: the demand is cleared");
                h.succeed();
            });
        });
    }

    /** A demanded player kill, with a second real player as the victim. */
    private static void demandPlayerKill(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        var victim = player(h);
        try {
            heard(p);
            Dialogue.pray(p, ORACLE, "hunt");
            check(h, heard(p).saidText("Oracle: bring me a death"), "the demand");
            kill(h, p, EntityType.ZOMBIE);
            check(h, Dialogue.hasDemand(p), "a zombie is not a player");
            var source = p.damageSources().playerAttack(p);
            victim.hurt(source, Float.MAX_VALUE);
            if (victim.isAlive()) MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDeathEvent(victim, source));   // pvp off on the test server
            var said = heard(p);
            check(h, said.saidText("Oracle: a life for a life") && ran(p).contains("hunt") && !Dialogue.hasDemand(p), "the player's death meets it, got " + texts(said));
            check(h, ran(victim).isEmpty() && !Dialogue.hasDemand(victim), "nothing for the victim");
            h.succeed();
        } finally {
            leave(p);
            leave(victim);
        }
    }

    // ---- talk ----

    private static void talkTopics(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            var name = p.getDisplayName().getString();
            check(h, EUBinding.INSTANCE.talk(p, ORACLE.toString()), "EidolonUnchained.talk opens a talk");
            var open = heard(p);
            check(h, open.saidText("Oracle hears " + name) && open.callings.get(0).awaitAnswer(), "the listen line, awaiting");
            check(h, chat(p, "Tell me of the stars!"), "private");
            check(h, heard(p).saidText("Oracle: stars bright") && ran(p).contains("stars"), "a topic word; its first answer that holds; its callback");
            chat(p, "what about the sky today");
            check(h, heard(p).saidText("Oracle: rain"), "a multi-word topic phrase");
            chat(p, "starsign");
            check(h, heard(p).saidText("Oracle: no idea"), "whole words only; nothing matched: the fallback");
            check(h, chat(p, "goodbye") && heard(p).saidText("Oracle: go well") && !Dialogue.isOpen(p), "goodbye closes");
            Dialogue.pray(p, ORACLE, "chat");
            check(h, heard(p).saidText("Oracle: speak") && Dialogue.isOpen(p), "an opensTalk kind opens a talk");
            chat(p, "stars");
            check(h, heard(p).saidText("Oracle: stars bright"), "and the topics answer");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** talkTimeout(3): 3 s plus the 6 s typing grace, then it closes (a clearing packet). */
    private static void talkTimeout(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        Dialogue.talk(p, ORACLE);
        heard(p);
        h.runAfterDelay(150, () -> {
            try {
                check(h, Dialogue.isOpen(p), "still open at 7.5 s");
            } catch (RuntimeException e) {
                leave(p);
                throw e;
            }
            h.runAfterDelay(80, () -> {
                try {
                    var said = heard(p);
                    check(h, !Dialogue.isOpen(p) && said.callings.stream().anyMatch(c -> c.lines().isEmpty()), "closed by 11.5 s, got " + texts(said));
                    check(h, !chat(p, "stars"), "chat is public again");
                    h.succeed();
                } finally {
                    leave(p);
                }
            });
        });
    }

    // ---- unprompted speech ----

    /** A discovery's .speaks under the speaker's hard limit: a speech that can't be said waits (no fire, no count). */
    private static void speechLimit(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            var name = p.getDisplayName().getString();
            var d = discover(p, "speech").on("time").repeatable(100).speaks(ORACLE.toString(), "Oracle speaks to %s").run(ctx -> mark(ctx, "spoke"));
            Discoveries.endScripted();
            heard(p);
            time(p);
            check(h, heard(p).saidText("Oracle speaks to " + name) && ran(p).equals(List.of("spoke")) && Discovery.count(p, d.id()) == 1, "it speaks and its .run runs");
            time(p);
            check(h, heard(p).callings.isEmpty() && Discovery.count(p, d.id()) == 1 && ran(p).size() == 1, "within speechCooldown(30): waits, not counted");
            data(p).putLong("spoke", h.getLevel().getGameTime() - 30 * 20);
            time(p);
            check(h, heard(p).saidText("Oracle speaks to " + name) && Discovery.count(p, d.id()) == 2, "after the limit: speaks again");
            data(p).putLong("spoke", h.getLevel().getGameTime() - 30 * 20);
            Dialogue.talk(p, ORACLE);
            heard(p);
            time(p);
            check(h, heard(p).callings.isEmpty() && Discovery.count(p, d.id()) == 2, "mid-conversation: waits");
            check(h, !EUBinding.INSTANCE.speak(p, ORACLE.toString(), "x"), "EidolonUnchained.speak is limited the same way");
            chat(p, "goodbye");
            check(h, EUBinding.INSTANCE.speak(p, ORACLE.toString(), "Oracle: hello %s") && heard(p).saidText("Oracle: hello " + name), "EidolonUnchained.speak");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- deeds ----

    private static void deedMemory(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        try {
            discover(p, "deed").on("time").repeatable().deed(ORACLE.toString(), "oracle_deed");
            Discoveries.endScripted();
            var helper = new PlayerHelper(p);
            check(h, helper.deeds(ORACLE.toString(), "oracle_deed") == 0 && helper.lastDeed(ORACLE.toString(), "oracle_deed") == -1, "no deeds yet");
            for (int i = 0; i < 3; i++) time(p);
            long now = h.getLevel().getGameTime();
            check(h, helper.deeds(ORACLE.toString(), "oracle_deed") == 3 && helper.deedsSincePrayer(ORACLE.toString(), "oracle_deed") == 3
                    && helper.lastDeed(ORACLE.toString(), "oracle_deed") == now, "discovery .deed records count, since and last");
            var ctx = new EventContext("test").player(p);
            check(h, C.player().deed(ORACLE.toString(), "oracle_deed", 3).matches(ctx) && !C.player().deed(ORACLE.toString(), "oracle_deed", 4).matches(ctx)
                    && C.player().deedSincePrayer(ORACLE.toString(), "oracle_deed", 3).matches(ctx), "deed conditions");
            heard(p);
            Dialogue.pray(p, ORACLE, "deeds");
            var said = heard(p);
            check(h, said.saidText("Oracle: 3 / 3") && "3".equals(said.callings.get(0).vars().get("deed:oracle_deed")),
                    "placeholders filled as judged; the counts travel for lang lines, got " + texts(said));
            check(h, helper.deedsSincePrayer(ORACLE.toString(), "oracle_deed") == 0 && helper.deeds(ORACLE.toString(), "oracle_deed") == 3, "a prayer resets 'since', not the count");
            Dialogue.pray(p, ORACLE, "deeds");
            check(h, heard(p).saidText("Oracle: too few"), "since the last prayer: too few now");
            helper.recordDeed(ORACLE.toString(), "oracle_deed");
            check(h, helper.deeds(ORACLE.toString(), "oracle_deed") == 4, "recordDeed from scripts");
            check(h, CallingPacket.fill("a %deed:x% b %deed_since:y% c %deed:none% %s", Map.of("deed:x", "7", "deed_since:y", "2")).equals("a 7 b 2 c 0 %s"), "fill");
            try {
                helper.recordDeed(ORACLE.toString(), "Bad Name");
                h.fail("a bad deed name throws");
            } catch (IllegalArgumentException expected) {
            }
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- AI hook ----

    /** One step: the provider is global, so nothing else runs while it is set. */
    private static void aiHook(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        var asked = new ArrayList<DialogueProvider.Request>();
        try {
            heard(p);
            Dialogue.setProvider(req -> {
                asked.add(req);
                return CompletableFuture.completedFuture(List.of("AI: " + req.trigger()));
            });
            Dialogue.pray(p, ORACLE, "order");
            check(h, heard(p).saidText("AI: prayer:order") && ran(p).contains("second"), "the provider's words; the scripted reward still runs");
            var r = asked.get(0);
            check(h, r.speaker().equals(ORACLE) && r.player() == p && r.scriptedLines().equals(List.of("Oracle: second")) && r.playerMessage() == null
                    && r.context().getKind().equals("prayer"), "the request: speaker, player, scripted lines, context");
            Dialogue.talk(p, ORACLE);
            heard(p);
            chat(p, "nonsense");
            var last = asked.get(asked.size() - 1);
            check(h, heard(p).saidText("AI: fallback") && "nonsense".equals(last.playerMessage()), "talk: the player's message");
            Dialogue.setProvider(req -> CompletableFuture.completedFuture(null));
            chat(p, "nonsense");
            check(h, heard(p).saidText("Oracle: no idea"), "null: the scripted lines");
            Dialogue.setProvider(req -> { throw new IllegalStateException("offline"); });
            chat(p, "stars");
            check(h, heard(p).saidText("Oracle: stars bright"), "a failing provider: the scripted lines");
            Dialogue.setProvider(req -> CompletableFuture.failedFuture(new IllegalStateException("offline")));
            chat(p, "stars");
            check(h, heard(p).saidText("Oracle: stars bright"), "a failed future: the scripted lines");
            h.succeed();
        } finally {
            Dialogue.setProvider(null);
            leave(p);
        }
    }

    // ---- builder ----

    private static void builderErrors(GameTestHelper h) {
        ensureOracle();
        var d = new DialogueBuilder(rl("eidolonunchained:gametest_unused"));
        d.prayer("blessing");
        expect(h, () -> d.prayer("Blessing"), "a kind declared twice");
        expect(h, () -> d.prayer("  "), "an empty kind");
        expect(h, () -> d.prayer("a").when(C.night()), ".when before .answer");
        expect(h, () -> d.prayer("b").run(ctx -> { }), ".run before .answer");
        expect(h, () -> d.prayer("c").refuse().when(C.night()), ".when after .refuse");
        expect(h, () -> d.prayer("g").answer("x").until(C.night(), 5), ".until before .demand");
        expect(h, () -> d.prayer("h").demand("x"), ".demand before .answer");
        expect(h, () -> d.prayer("i").answer("x").demand("y").until("no_such_kind", C.night(), 5), "an unknown trigger kind");
        expect(h, () -> d.prayer("j").answer("x").demand("y").until(C.night(), 0), "a demand of 0 seconds");
        expect(h, () -> d.talkTimeout(0), "talkTimeout 0");
        expect(h, () -> d.speechCooldown(-1), "a negative speechCooldown");
        expect(h, () -> d.prayer("e").cooldown(-5), "a negative cooldown");
        expect(h, () -> d.goodbye(List.of(" "), "x"), "goodbye without words");
        expect(h, () -> d.topic(), "a topic without words");
        expect(h, () -> Dialogue.god(rl("eidolonunchained:no_such_god")), "an unknown god");
        expect(h, () -> Discoveries.create(rl("eidolonunchained:gametest/bad_deed")).deed(ORACLE.toString(), "No"), "a bad deed name on .deed");
        d.prayer("f").cooldown(0).words("eff", "the letter f").answer().refuse("no");
        check(h, d.prayers.get("f").cooldownTicks == 0 && d.prayers.get("f").words.equals(List.of("f", "eff", "the letter f")), "cooldown 0 and words");
        check(h, Dialogue.of(ORACLE) != null && Dialogue.of(rl("eidolonunchained:gametest_unused")) == null, "only event.god(...) registers");
        h.succeed();
    }

    // ---- one conversation ----

    private static void oneConversation(GameTestHelper h) {
        ensureOracle();
        var p = player(h);
        var p2 = player(h);
        try {
            Callings.offer(p, LIGHT);
            check(h, heard(p).callings.size() == 1 && Callings.inConversation(p), "the Light calls");
            check(h, !Dialogue.pray(p, ORACLE, null) && !Dialogue.talk(p, ORACLE) && !Dialogue.pray(p, ORACLE, "order") && !Dialogue.isOpen(p),
                    "no prayer or talk while a calling waits");
            check(h, heard(p).callings.isEmpty(), "and nothing is said");
            Dialogue.talk(p2, ORACLE);
            heard(p2);
            Callings.offer(p2, LIGHT);
            check(h, heard(p2).callings.isEmpty() && !Callings.inConversation(p2), "no calling while talking");
            check(h, chat(p2, "stars") && heard(p2).saidText("Oracle: stars bright"), "the talk goes on");
            h.succeed();
        } finally {
            leave(p);
            leave(p2);
        }
    }

    // ---- the example gods ----

    private static void examples(GameTestHelper h) {
        var p = player(h);
        try {
            var name = p.getDisplayName().getString();
            check(h, Dialogue.of(LIGHT) != null && List.copyOf(Dialogue.of(LIGHT).prayers.keySet()).equals(List.of("blessing", "gift", "guidance", "talk")),
                    "the Light's kinds (examples/kubejs loaded)");
            check(h, Dialogue.of(DARK) != null && Dialogue.of(DARK).prayers.containsKey("blessing") && Dialogue.of(APOSTLE) != null
                    && Dialogue.of(APOSTLE).speechCooldownTicks == 300 * 20, "the Dark's and the Apostle's dialogue");
            check(h, Dialogue.of(APOSTLE).prayers.get("gift").answers.get(0).until != null
                    && "kill".equals(Dialogue.of(DARK).prayers.get("hunt").answers.get(0).untilKind), "the example demands (goblet, kill)");
            check(h, Dialogue.of(ELDRITCH) != null && Dialogue.of(ELDRITCH).prayers.get("guidance").minReputation == 30, "the Eldritch Deity's high gate");
            h.setBlock(new BlockPos(2, 1, 4), dryEffigy());
            heard(p);
            MinecraftForge.EVENT_BUS.post(new SpellCastEvent.Post(Spells.LIGHT_PRAYER, h.getLevel(), p.blockPosition(), p, new SignSequence()));
            check(h, heard(p).saidText("Speak, " + name + ". The Light listens."), "Eidolon's Light prayer at an effigy: the Light listens");
            chat(p, "guidance");
            check(h, heard(p).saidText("I have a task for you, " + name + "."), "the Light's guidance");
            check(h, com.bluelotuscoding.eidolonunchained.task.Tasks.isActive(p, rl("eu_examples:light_rest_the_dead")), "guidance gives the Light's fate (Wave D)");
            Dialogue.pray(p, LIGHT, "blessing");
            check(h, heard(p).saidText("Not yet."), "blessing under its reputation gate: refused");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /**
     * The coordinator's case: the Apostle counts villager kills; with five or more, at night and out of combat, he seeks
     * the player out once (examples/kubejs apostle_of_the_soul_deity/dialogue.js). A speech that can't be said yet waits.
     */
    private static void apostleSeeksVillagerKiller(GameTestHelper h) {
        ensureOracle();
        var seek = rl("eu_examples:apostle_seeks_the_killer");
        var p = player(h);
        var name = p.getDisplayName().getString();
        h.getLevel().setDayTime(6000);
        steps(h, p,
                () -> {
                },                                                  // the sky darkness follows the time in the next tick
                () -> {
                    // by day: the Dark's example calling (every fifth kill at night) would make the player busy
                    for (int i = 0; i < 5; i++) kill(h, p, EntityType.VILLAGER);
                    check(h, !Callings.inConversation(p), "no calling open");
                    check(h, new PlayerHelper(p).deeds(APOSTLE.toString(), "villagers_slain") == 5, "five villagers remembered");
                    heard(p);
                    playerTick(p, 1015);
                    check(h, heard(p).callings.isEmpty() && !Discovery.hasDiscovered(p, seek), "by day he waits");
                    h.getLevel().setDayTime(18000);
                },
                () -> {
                    var zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
                    p.tickCount = 1100;
                    p.setLastHurtByMob(zombie);
                    playerTick(p, 1115);
                    check(h, heard(p).callings.isEmpty() && !Discovery.hasDiscovered(p, seek), "in combat he waits");
                    zombie.discard();
                    p.setLastHurtByMob(null);
                    Dialogue.talk(p, ORACLE);
                    heard(p);
                    playerTick(p, 1415);
                    check(h, heard(p).callings.isEmpty() && !Discovery.hasDiscovered(p, seek), "talking to another god: he waits");
                    chat(p, "goodbye");
                    heard(p);
                    playerTick(p, 1515);
                    var said = heard(p);
                    check(h, said.saidText("5 living souls, " + name + ". You harvest well.") && said.saidText("Come to my effigy. I have work for such hands.")
                            && Discovery.hasDiscovered(p, seek), "at night, out of combat: he seeks the player out, got " + texts(said));
                    data(p, APOSTLE).putLong("spoke", 0);                       // even past his speech limit
                    playerTick(p, 1615);
                    check(h, heard(p).callings.isEmpty(), "once");
                });
    }

    // ---- helpers ----


    /** Registers and declares the test oracle once (free: no one is ever locked). */
    private static void ensureOracle() {
        if (Deities.find(ORACLE) == null) {
            Patrons.declare(ORACLE, false, null, Map.of());
            var deity = new Deity(ORACLE, 180, 200, 255) {
                @Override
                public void onReputationChange(Player player, elucent.eidolon.capability.IReputation rep, double prev, double now) {
                    // no stages: Eidolon's progression would hold the reputation at its start stage
                }

                @Override
                public void onReputationUnlock(Player player, ResourceLocation lock) {
                }

                @Override
                public void onReputationLock(Player player, ResourceLocation lock) {
                }
            };
            Deities.register(deity);
            oraclePrayer = new PrayerSpell(new ResourceLocation(EidolonUnchained.MOD_ID, "gametest_oracle_prayer"), deity, Signs.WICKED_SIGN);
        }
        if (Dialogue.of(ORACLE) != null) return;
        var d = Dialogue.god(ORACLE).listen("Oracle hears %s").fallback("Oracle: no idea").goodbye(List.of("goodbye", "be well"), "Oracle: go well")
                .talkTimeout(3).speechCooldown(30);
        d.prayer("sign").words("omen").cooldown(0).answer("Oracle at the effigy").run(ctx -> mark(ctx, "sign@" + ctx.getPos().toShortString()));
        d.prayer("gated").minReputation(10).cooldown(60).answer("Oracle: granted %deed:oracle_deed%").run(ctx -> mark(ctx, "gated"))
                .refuse("Oracle: not you").run(ctx -> mark(ctx, "cost"));
        d.prayer("order").cooldown(0).answer("Oracle: first").when(ctx -> ctx.getItem().is(Items.GOLD_INGOT))
                .answer("Oracle: second").run(ctx -> mark(ctx, "second"));
        d.prayer("hush").cooldown(0).refuse();
        d.prayer("chat").cooldown(0).opensTalk().answer("Oracle: speak");
        d.prayer("deeds").cooldown(0).answer("Oracle: %deed:oracle_deed% / %deed_since:oracle_deed%")
                .when(C.player().deedSincePrayer(ORACLE.toString(), "oracle_deed", 2)).answer("Oracle: too few");
        d.prayer("cup").cooldown(0).answer("Oracle: the cup is full").demand("Oracle: fill the cup").until(C.goblet(true), 30).run(ctx -> mark(ctx, "cup"))
                .refuse("Oracle: no cup");
        d.prayer("slay").cooldown(0).answer("Oracle: slain").demand("Oracle: slay a zombie").until("kill", C.entity("minecraft:zombie"), 2)
                .run(ctx -> mark(ctx, "slay")).refuse("Oracle: too slow").run(ctx -> mark(ctx, "slay cost"));
        d.prayer("hunt").cooldown(0).answer("Oracle: a life for a life").demand("Oracle: bring me a death").until("kill", C.entity("minecraft:player"), 30)
                .run(ctx -> mark(ctx, "hunt"));
        d.topic("stars").answer("Oracle: stars hidden").when(Condition.of(ctx -> false)).answer("Oracle: stars bright").run(ctx -> mark(ctx, "stars"));
        d.topic("the sky", "weather").answer("Oracle: rain");
    }

    private static void mark(EventContext ctx, String what) {
        RAN.computeIfAbsent(ctx.getPlayer().getUUID(), k -> new ArrayList<>()).add(what);
    }

    private static List<String> ran(ServerPlayer p) {
        return RAN.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
    }

    private static void expect(GameTestHelper h, Runnable r, String what) {
        try {
            r.run();
        } catch (IllegalArgumentException | IllegalStateException expected) {
            return;
        }
        h.fail(what + " should throw");
    }

    private static Discovery discover(ServerPlayer p, String name) {
        var id = new ResourceLocation(EidolonUnchained.MOD_ID, "gametest/dialogue_" + name + "_" + p.getUUID().toString().substring(0, 8));
        return Discoveries.create(id).when(ctx -> ctx.getPlayer() == p);
    }

    /** What the tracker fires every 5 s: place and time. */
    private static void time(ServerPlayer p) {
        WorldEvents.fire(new EventContext("time").player(p));
    }

    private static void playerTick(ServerPlayer p, int tickCount) {
        p.tickCount = tickCount;
        MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
    }

    private static CompoundTag data(ServerPlayer p) {
        return data(p, ORACLE);
    }

    /** The live tag (it exists once anything was saved for that speaker). */
    private static CompoundTag data(ServerPlayer p, ResourceLocation speaker) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(EidolonUnchained.MOD_ID).getCompound("dialogue").getCompound(speaker.toString());
    }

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

    private static boolean chat(ServerPlayer p, String text) {
        var event = new ServerChatEvent(p, text, Component.literal(text));
        MinecraftForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    private record Heard(List<Component> chat, List<CallingPacket> callings) {
        boolean chatHasKey(String key) {
            return chat.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals(key));
        }

        boolean saidText(String text) {
            return callings.stream().flatMap(c -> c.lines().stream()).anyMatch(l -> l.getString().equals(text));
        }
    }

    private static List<String> texts(Heard said) {
        return said.callings.stream().flatMap(c -> c.lines().stream()).map(Component::getString).toList();
    }

    /** What reached the player since last asked: system chat and action-bar lines, and what speakers said. */
    private static Heard heard(ServerPlayer p) {
        var channel = (EmbeddedChannel) p.connection.connection.channel();
        var chat = new ArrayList<Component>();
        var callings = new ArrayList<CallingPacket>();
        for (Object m; (m = channel.readOutbound()) != null; ) {
            if (m instanceof ClientboundSystemChatPacket c) chat.add(c.content());
            else if (m instanceof ClientboundCustomPayloadPacket c && EU_CHANNEL.equals(c.getIdentifier())) {
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    buf.readUnsignedByte();
                    var packet = CallingPacket.decode(buf);
                    if (buf.readableBytes() == 0) callings.add(packet);
                } catch (RuntimeException notACalling) {
                } finally {
                    buf.release();
                }
            }
        }
        return new Heard(chat, callings);
    }
}
