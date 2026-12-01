package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.ResearchBuilder;
import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.entity.EUEntities;
import com.bluelotuscoding.eidolonunchained.kubejs.EUBinding;
import com.bluelotuscoding.eidolonunchained.network.CallingPacket;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.seer.Prophecy;
import com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem;
import com.bluelotuscoding.eidolonunchained.seer.SeerEntity;
import com.bluelotuscoding.eidolonunchained.seer.Seers;
import com.bluelotuscoding.eidolonunchained.task.Fate;
import com.bluelotuscoding.eidolonunchained.task.Tasks;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.util.KnowledgeUtil;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.cfg;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.count;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.kill;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * Wave D in game: the shared task core with fates, the Seer's prophecies (offer, yes, no, give up, burn, open, chains,
 * .near), the Seer himself (repel, staying while a prophecy is open, trades, appearing, sensing discoveries), the
 * multiple-patrons option and the example pack's prophecies and fates. Probe prophecies are offered only to a player
 * carrying the probe's tag, so they never meet each other or the examples. Each test is alone in its batch.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class SeerGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation EU_CHANNEL = new ResourceLocation(EidolonUnchained.MOD_ID, "main");
    private static final ResourceLocation RITES = rl("eu_examples:necromantic_rites");
    private static final ResourceLocation FATE_A = rl("eu_probe:fate_a"), FATE_B = rl("eu_probe:fate_b");
    private static final ResourceLocation ACCEPT = rl("eu_probe:accept"), DECLINE = rl("eu_probe:decline"), GIVE_UP = rl("eu_probe:give_up"),
            BURN = rl("eu_probe:burn"), CHAIN_A = rl("eu_probe:chain_a"), CHAIN_B = rl("eu_probe:chain_b"), NEAR_BLOCK = rl("eu_probe:near_block"),
            NEAR_BIOME = rl("eu_probe:near_biome"), STAY = rl("eu_probe:stay"), REISSUE = rl("eu_probe:reissue"), FATE_C = rl("eu_probe:fate_c"),
            OPEN_DROP = rl("eu_probe:open_drop"), OPEN_STRANGER = rl("eu_probe:open_stranger"), OPEN_TWICE = rl("eu_probe:open_twice"),
            OPEN_BURNT = rl("eu_probe:open_burnt"), LETTER_TEXT = rl("eu_probe:letter_text"), OWNER_GONE = rl("eu_probe:owner_gone");
    private static final List<String> RAN = new ArrayList<>();
    private static boolean declared;

    public SeerGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("fate_task_core", SeerGameTests::fateTaskCore));
        t.add(test("prophecy_accept_open", SeerGameTests::prophecyAcceptOpen));
        t.add(test("prophecy_decline", SeerGameTests::prophecyDecline));
        t.add(test("prophecy_give_up", SeerGameTests::prophecyGiveUp));
        t.add(test("prophecy_burn", SeerGameTests::prophecyBurn));
        t.add(test("letter_open_cases", SeerGameTests::letterOpenCases));
        t.add(test("letter_text_and_owner", SeerGameTests::letterTextAndOwner));
        t.add(test("prophecy_chain_near", SeerGameTests::prophecyChainNear));
        t.add(test("repel", SeerGameTests::repel));
        t.add(test("stays_while_pending", SeerGameTests::staysWhilePending));
        t.add(test("pending_prune", SeerGameTests::pendingPrune));
        t.add(test("letter_again", SeerGameTests::letterAgain));
        t.add(test("calling_kept", SeerGameTests::callingKept));
        t.add(test("task_all_met", SeerGameTests::taskAllMet));
        t.add(test("trades_and_appearing", SeerGameTests::tradesAndAppearing));
        t.add(test("senses_discovery", SeerGameTests::sensesDiscovery));
        t.add(test("multiple_patrons", SeerGameTests::multiplePatrons));
        t.add(test("examples", SeerGameTests::examples));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_seer_" + name, EidolonUnchained.MOD_ID + ".seer." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- probes ----

    private static Condition tagged(ResourceLocation id) {
        return new Condition("probe " + id, ctx -> ctx.getPlayer() != null && ctx.getPlayer().getTags().contains(tag(id)));
    }

    private static String tag(ResourceLocation id) {
        return "eu_probe_" + id.getPath();
    }

    private static Prophecy probe(ResourceLocation id, int kills) {
        return Seers.prophecy(id).offeredIf(tagged(id)).offer("probe offer", "Will you?").clue("probe clue")
                .objective(ResearchBuilder.Tasks.INSTANCE.kill("minecraft:zombie", kills));
    }

    private static void declare() {
        if (declared) return;
        declared = true;
        var T = ResearchBuilder.Tasks.INSTANCE;
        Tasks.declare(new Fate(FATE_A)).god("eidolon:light").text("probe fate").objective(T.kill("minecraft:zombie", 2))
                .fulfilled("probe fulfilled").onComplete(ctx -> RAN.add("fate_a")).then(FATE_B.toString());
        Tasks.declare(new Fate(FATE_B)).objective(T.kill("minecraft:skeleton", 1)).repeatable();
        probe(ACCEPT, 2).message("probe message").research(RITES.toString()).onComplete(ctx -> RAN.add("accept"));
        probe(DECLINE, 1).cooldown(60);
        probe(GIVE_UP, 1).cooldown(60);
        probe(BURN, 1);
        probe(CHAIN_A, 1).research(RITES.toString()).then(CHAIN_B.toString());
        probe(CHAIN_B, 1);
        probe(NEAR_BLOCK, 1).near("block", "minecraft:lodestone");
        probe(NEAR_BIOME, 1).near("biome", "#minecraft:is_overworld");
        probe(STAY, 1);
        probe(REISSUE, 2);
        Tasks.declare(new Fate(FATE_C)).objective(T.kill("minecraft:zombie", 3));
        for (var id : List.of(OPEN_DROP, OPEN_STRANGER, OPEN_TWICE, OPEN_BURNT)) probe(id, 1).research(RITES.toString());
        probe(LETTER_TEXT, 1).message("probe said").letter("probe letter for %s");
        probe(OWNER_GONE, 1);
    }

    /** The example pack's prophecies stay out of a probe test (a full run's world can have a mineshaft near the test). */
    private static ServerPlayer isolated(ServerPlayer p) {
        for (var t : Tasks.all()) if (t instanceof Prophecy x && !x.id.getNamespace().equals("eu_probe")) Tasks.markLost(p, x.id);
        return p;
    }

    private static SeerEntity seer(GameTestHelper h) {
        return (SeerEntity) ThrallGameTests.still(h, EUEntities.SEER.get(), 2, 1, 2);
    }

    private static boolean chat(ServerPlayer p, String text) {
        var event = new ServerChatEvent(p, text, Component.literal(text));
        MinecraftForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }

    /** Lines the player was told by speakers (callings, the Seer, gods) since last asked; awaiting ones get a "?" prefix. */
    private static List<String> heard(ServerPlayer p) {
        return heard(p, new ArrayList<>());
    }

    /** The same, and the chat lines into {@code chat}. */
    private static List<String> heard(ServerPlayer p, List<String> chat) {
        var channel = (EmbeddedChannel) p.connection.connection.channel();
        var out = new ArrayList<String>();
        for (Object m; (m = channel.readOutbound()) != null; ) {
            if (m instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket c && !c.overlay()) chat.add(c.content().getString());
            if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
            var buf = new FriendlyByteBuf(c.getData().copy());
            try {
                buf.readUnsignedByte();
                var packet = CallingPacket.decode(buf);
                if (buf.readableBytes() == 0) for (var l : packet.lines()) out.add((packet.awaitAnswer() ? "?" : "") + l.getString());
            } catch (RuntimeException notACalling) {
            } finally {
                buf.release();
            }
        }
        return out;
    }

    private static ItemStack letter(ServerPlayer p, ResourceLocation id) {
        for (var s : p.getInventory().items) if (id.equals(SealedLetterItem.prophecyOf(s))) return s;
        return ItemStack.EMPTY;
    }

    /**
     * Opens the letter held in the main hand: use starts the open sequence, then (its open_len taken as passed, since a
     * test player never ticks) one inventory tick hands over the notes. Returns what is in the hand afterwards.
     */
    private static ItemStack openNow(GameTestHelper h, ServerPlayer p, ItemStack letter) {
        if (!SealedLetterItem.isOpening(letter)) letter.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        if (SealedLetterItem.isOpening(letter)) {
            letter.getTag().putLong("open_at", h.getLevel().getGameTime());
            p.getInventory().tick();
        }
        return p.getMainHandItem();
    }

    private static List<String> tooltip(ItemStack stack) {
        var lines = new ArrayList<Component>();
        stack.getItem().appendHoverText(stack, null, lines, TooltipFlag.Default.NORMAL);
        return lines.stream().map(Component::getString).toList();
    }

    /** Asks the Seer and says yes: the prophecy is accepted, the letter in the inventory. */
    private static ItemStack acceptByTalk(GameTestHelper h, SeerEntity seer, ServerPlayer p, ResourceLocation id) {
        p.addTag(tag(id));
        heard(p);
        check(h, Seers.interact(seer, p), "he speaks instead of trading");
        check(h, Seers.isAsking(p), "he waits for an answer");
        var said = heard(p);
        check(h, said.equals(List.of("?probe offer", "?Will you?")), "his offer is typed out, awaiting an answer, got " + said);
        check(h, chat(p, "yes"), "the answer is private");
        check(h, !Seers.isAsking(p), "answered");
        check(h, Tasks.isActive(p, id), id + " is active");
        var letter = letter(p, id);
        check(h, !letter.isEmpty() && p.getUUID().equals(SealedLetterItem.owner(letter)), "a sealed letter tied to the player");
        return letter;
    }

    // ---- 1. the task core, fates ----

    /** A fate: given once, its objectives counted per player from EU events, then the god's lines, the reward and the next fate. */
    private static void fateTaskCore(GameTestHelper h) {
        declare();
        var p = isolated(player(h));
        try {
            RAN.clear();
            check(h, Fate.give(p, FATE_A), "the fate is given");
            check(h, !Fate.give(p, FATE_A), "not twice while active");
            check(h, Tasks.progress(p, FATE_A).length == 1 && Tasks.progress(p, FATE_A)[0] == 0, "progress starts at zero");
            kill(h, p, EntityType.SKELETON);
            check(h, Tasks.progress(p, FATE_A)[0] == 0, "a skeleton does not count toward zombies");
            kill(h, p, EntityType.ZOMBIE);
            check(h, Tasks.progress(p, FATE_A)[0] == 1, "one zombie counted");
            heard(p);
            kill(h, p, EntityType.ZOMBIE);
            check(h, !Tasks.isActive(p, FATE_A) && Tasks.completed(p, FATE_A) == 1, "fulfilled");
            check(h, RAN.contains("fate_a"), "the script reward ran");
            check(h, heard(p).contains("probe fulfilled"), "the god spoke its lines");
            check(h, Tasks.isActive(p, FATE_B), ".then gives the next fate of the storyline");
            check(h, !Fate.give(p, FATE_A), "a once fate is not given again");
            kill(h, p, EntityType.SKELETON);
            check(h, Tasks.completed(p, FATE_B) == 1 && Fate.give(p, FATE_B), "a repeatable fate can be given again");
            var other = player(h);
            try {
                check(h, !Tasks.isActive(other, FATE_A) && Tasks.completed(other, FATE_A) == 0, "progress is per player");
            } finally {
                leave(other);
            }
            boolean threw = false;
            try {
                Fate.give(p, rl("eu_probe:no_such_fate"));
            } catch (IllegalArgumentException e) {
                threw = true;
            }
            check(h, threw, "an unknown fate is an error");
            threw = false;
            try {
                new Fate(rl("eu_probe:bad")).objective(ResearchBuilder.Tasks.INSTANCE.items("minecraft:bone", 1));
            } catch (IllegalArgumentException e) {
                threw = true;
            }
            check(h, threw, "hand-in tasks are refused as objectives");
            Tasks.forget(p);
            check(h, !Tasks.isActive(p, FATE_B) && Tasks.completed(p, FATE_A) == 0, "reset forgets them");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- 2. prophecies ----

    /** Offer, yes, the letter's tooltip and progress, the seal breaking, opening: message, notes, reward and event. */
    private static void prophecyAcceptOpen(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        var hook = Seers.onAccepted;
        var hookDone = Seers.onCompleted;
        try {
            RAN.clear();
            Seers.onAccepted = (pl, s, id) -> RAN.add("accepted " + id + (s == seer));
            Seers.onCompleted = (pl, s, id) -> RAN.add("completed " + id + (s == seer));
            var letter = acceptByTalk(h, seer, p, ACCEPT);
            check(h, RAN.contains("accepted " + ACCEPT + true), "prophecyAccepted fired with the Seer, got " + RAN);
            check(h, seer.waitsFor(p.getUUID(), ACCEPT), "he waits for it");
            var tip = tooltip(letter);
            check(h, tip.contains("probe clue") && tip.stream().anyMatch(l -> l.endsWith(" 0/2")), "the tooltip shows the clue and progress, got " + tip);
            kill(h, p, EntityType.ZOMBIE);
            check(h, tooltip(letter).stream().anyMatch(l -> l.endsWith(" 1/2")) && !letter.hasFoil(), "progress reaches the letter, still sealed");
            kill(h, p, EntityType.ZOMBIE);
            check(h, Tasks.isDone(p, ACCEPT) && letter.hasFoil(), "every objective met: the seal breaks");
            check(h, !seer.waitsFor(p.getUUID(), ACCEPT), "he no longer waits for it");
            var stranger = player(h);
            try {
                stranger.setItemInHand(InteractionHand.MAIN_HAND, letter.copy());
                var r = stranger.getMainHandItem().use(h.getLevel(), stranger, InteractionHand.MAIN_HAND);
                check(h, !r.getResult().consumesAction() && Tasks.isActive(p, ACCEPT), "another player cannot open it");
            } finally {
                leave(stranger);
            }
            heard(p);
            p.getInventory().removeItem(letter);
            p.setItemInHand(InteractionHand.MAIN_HAND, letter);
            var used = letter.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            check(h, used.getResult().consumesAction() && used.getObject() == letter && SealedLetterItem.isOpening(letter), "use starts the open sequence, the letter stays in hand");
            long openAt = letter.getTag().getLong("open_at");
            int len = SealedLetterItem.UNFOLD + SealedLetterItem.writeTicks("probe message".length()) + SealedLetterItem.HOLD + SealedLetterItem.FLASH + SealedLetterItem.BURN;
            check(h, letter.getTag().getInt("open_len") == len && openAt == h.getLevel().getGameTime() + len, "the notes wait for the sequence (" + len + " ticks), got " + openAt);
            var page = letter.getTag().getList("letter", net.minecraft.nbt.Tag.TAG_STRING);
            check(h, page.size() == 1 && "probe message".equals(Component.Serializer.fromJson(page.getString(0)).getString()), "the message (no .letter) is what the hand writes, got " + page);
            check(h, Tasks.isActive(p, ACCEPT) && heard(p).isEmpty() && letter.hasFoil(), "not fulfilled while it opens, still glinting");
            letter.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
            check(h, letter.getTag().getLong("open_at") == openAt, "using it again does not restart the clip");
            p.getInventory().tick();
            check(h, p.getMainHandItem() == letter && Tasks.isActive(p, ACCEPT), "before the clip ends it is still the letter");
            var result = openNow(h, p, letter);
            check(h, result.is(Registry.RESEARCH_NOTES.get()) && RITES.toString().equals(result.getTag().getString("research")), "the letter becomes research notes, got " + result);
            check(h, !heard(p).contains("probe message"), "without its own .letter the message is not said again (the page said it)");
            check(h, !Tasks.isActive(p, ACCEPT) && Tasks.completed(p, ACCEPT) == 1, "fulfilled");
            check(h, RAN.contains("accept") && RAN.contains("completed " + ACCEPT + true), "the script reward and prophecyCompleted ran, got " + RAN);
            check(h, !Seers.offerable(seer, p).stream().anyMatch(x -> x.id.equals(ACCEPT)), "a once prophecy is not offered again");
            h.succeed();
        } finally {
            Seers.onAccepted = hook;
            Seers.onCompleted = hookDone;
            seer.discard();
            leave(p);
        }
    }

    /** No: nothing given, the prophecy waits out its cooldown before he offers it again. */
    private static void prophecyDecline(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        try {
            p.addTag(tag(DECLINE));
            check(h, Seers.interact(seer, p) && Seers.isAsking(p), "offered");
            heard(p);
            check(h, chat(p, "never"), "the answer is private");
            check(h, !Tasks.isActive(p, DECLINE) && letter(p, DECLINE).isEmpty(), "no letter");
            check(h, Tasks.cooldownUntil(p, DECLINE) > h.getLevel().getGameTime(), "on cooldown");
            check(h, Seers.offerable(seer, p).isEmpty(), "not offered during the cooldown");
            check(h, chat(p, "yes") == false, "chat is free again after the answer");
            Seers.interact(seer, p);
            check(h, !Seers.isAsking(p), "nothing to ask: he trades or says he sees nothing");
            Tasks.cooldown(p, DECLINE, 0);
            check(h, Seers.offerable(seer, p).size() == 1, "offered again once the cooldown is over");
            h.succeed();
        } finally {
            seer.discard();
            leave(p);
        }
    }

    /** Holding his own sealed letter, the player can hand it back: yes drops it, puts it on cooldown and frees the Seer. */
    private static void prophecyGiveUp(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        try {
            var letter = acceptByTalk(h, seer, p, GIVE_UP);
            p.getInventory().removeItem(letter);
            p.setItemInHand(InteractionHand.MAIN_HAND, letter);
            check(h, Seers.interact(seer, p) && Seers.isAsking(p), "he asks whether to give it up");
            check(h, chat(p, "no") && Tasks.isActive(p, GIVE_UP), "no keeps it");
            check(h, Seers.interact(seer, p) && chat(p, "yes"), "asked again, yes");
            check(h, !Tasks.isActive(p, GIVE_UP) && p.getMainHandItem().isEmpty(), "given up: inactive, the letter gone");
            check(h, Tasks.cooldownUntil(p, GIVE_UP) > h.getLevel().getGameTime() && !Tasks.isLost(p, GIVE_UP), "on cooldown, not lost");
            check(h, !seer.waitsFor(p.getUUID(), GIVE_UP), "he no longer waits for it");
            h.succeed();
        } finally {
            seer.discard();
            leave(p);
        }
    }

    /** A burnt letter loses the prophecy for good. */
    private static void prophecyBurn(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        try {
            var letter = acceptByTalk(h, seer, p, BURN);
            p.getInventory().removeItem(letter);
            var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(5, 1, 5));
            var dropped = new ItemEntity(h.getLevel(), at.x, at.y, at.z, letter);
            h.getLevel().addFreshEntity(dropped);
            dropped.hurt(h.getLevel().damageSources().inFire(), 10);
            check(h, dropped.isRemoved(), "the letter burnt");
            check(h, !Tasks.isActive(p, BURN) && Tasks.isLost(p, BURN), "the prophecy is lost");
            check(h, !seer.waitsFor(p.getUUID(), BURN), "he no longer waits for it");
            Tasks.cooldown(p, BURN, 0);
            check(h, Seers.offerable(seer, p).isEmpty(), "never offered again");
            h.succeed();
        } finally {
            seer.discard();
            leave(p);
        }
    }

    /** A letter being read: what happens when it leaves its owner's hands (dropped, a stranger, a copy, the fire) before it is done. */
    private static void letterOpenCases(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        var level = h.getLevel();
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(5, 1, 5));
        java.util.function.Function<ResourceLocation, ItemStack> opening = id -> {
            var letter = acceptByTalk(h, seer, p, id);
            kill(h, p, EntityType.ZOMBIE);
            p.getInventory().removeItem(letter);
            p.setItemInHand(InteractionHand.MAIN_HAND, letter);
            letter.use(level, p, InteractionHand.MAIN_HAND);
            check(h, SealedLetterItem.isOpening(letter), id + " is being read");
            return letter;
        };
        java.util.function.Function<ServerPlayer, Integer> notes = pl -> (int) pl.getInventory().items.stream().filter(s -> s.is(Registry.RESEARCH_NOTES.get())).count();
        var stranger = player(h);
        try {
            // dropped mid-way, its time runs out on the ground; picked up again, it finishes
            var a = opening.apply(OPEN_DROP);
            p.getInventory().removeItem(a);
            var dropped = new ItemEntity(level, at.x, at.y, at.z, a);
            level.addFreshEntity(dropped);
            a.getTag().putLong("open_at", level.getGameTime());
            p.getInventory().tick();
            check(h, Tasks.isActive(p, OPEN_DROP), "on the ground it is not read");
            p.getInventory().add(dropped.getItem());
            dropped.discard();
            p.getInventory().tick();
            check(h, !Tasks.isActive(p, OPEN_DROP) && Tasks.completed(p, OPEN_DROP) == 1 && notes.apply(p) == 1, "picked up again, it finishes into notes");
            // two copies read together: one reward, the other an empty envelope
            var c = opening.apply(OPEN_TWICE);
            c.getTag().putLong("open_at", level.getGameTime());
            p.getInventory().add(c.copy());                              // (the inventory keeps its own copy)
            int before = notes.apply(p);
            p.getInventory().tick();
            check(h, Tasks.completed(p, OPEN_TWICE) == 1 && notes.apply(p) == before + 1 && letter(p, OPEN_TWICE).isEmpty(), "one reward, the other copy is gone");
            // thrown in the fire while being read: it was read, the notes go to the owner, nothing is lost
            var d = opening.apply(OPEN_BURNT);
            p.getInventory().removeItem(d);
            var burning = new ItemEntity(level, at.x, at.y, at.z, d);
            level.addFreshEntity(burning);
            before = notes.apply(p);
            burning.hurt(level.damageSources().inFire(), 10);
            check(h, burning.isRemoved() && Tasks.completed(p, OPEN_BURNT) == 1 && !Tasks.isLost(p, OPEN_BURNT) && notes.apply(p) == before + 1,
                    "burnt while being read: fulfilled, the notes given");
            // last (its letter stays open): a stranger holding it (a copy) never reads it
            var b = opening.apply(OPEN_STRANGER);
            stranger.setItemInHand(InteractionHand.MAIN_HAND, b.copy());
            stranger.getMainHandItem().getTag().putLong("open_at", level.getGameTime());
            stranger.getInventory().tick();
            check(h, Tasks.isActive(p, OPEN_STRANGER) && stranger.getMainHandItem().getItem() instanceof SealedLetterItem && notes.apply(stranger) == 0,
                    "in a stranger's hands it is never fulfilled");
            h.succeed();
        } finally {
            seer.discard();
            leave(stranger);
            leave(p);
        }
    }

    /** .then waits for the one before (fulfilled and its research known); .near needs the target within seer.detectRadius. */
    private static void prophecyChainNear(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        int radius = EUConfig.SEER_DETECT_RADIUS.get();
        try {
            p.addTag(tag(CHAIN_A));
            p.addTag(tag(CHAIN_B));
            check(h, ids(seer, p).equals(List.of(CHAIN_A)), "only the first of the chain, got " + ids(seer, p));
            Seers.accept(p, seer, Seers.find(CHAIN_A));
            kill(h, p, EntityType.ZOMBIE);
            var letter = letter(p, CHAIN_A);
            p.getInventory().removeItem(letter);
            p.setItemInHand(InteractionHand.MAIN_HAND, letter);
            openNow(h, p, letter);
            check(h, Tasks.completed(p, CHAIN_A) == 1 && ids(seer, p).isEmpty(), "fulfilled, but the next waits for its research");
            KnowledgeUtil.grantResearch(p, Researches.find(RITES));
            check(h, ids(seer, p).equals(List.of(CHAIN_B)), "research known: the next is offered");
            p.removeTag(tag(CHAIN_B));

            p.addTag(tag(NEAR_BLOCK));
            check(h, ids(seer, p).isEmpty(), "no lodestone near him");
            h.setBlock(new BlockPos(1, 1, 5), Blocks.LODESTONE);
            check(h, ids(seer, p).equals(List.of(NEAR_BLOCK)), "a lodestone within the radius");
            cfg(EUConfig.SEER_DETECT_RADIUS, 1);
            check(h, ids(seer, p).isEmpty(), "outside a radius of 1");
            cfg(EUConfig.SEER_DETECT_RADIUS, radius);
            p.removeTag(tag(NEAR_BLOCK));
            p.addTag(tag(NEAR_BIOME));
            check(h, ids(seer, p).equals(List.of(NEAR_BIOME)), "an overworld biome around him");
            h.succeed();
        } finally {
            cfg(EUConfig.SEER_DETECT_RADIUS, radius);
            seer.discard();
            leave(p);
        }
    }

    private static List<ResourceLocation> ids(SeerEntity seer, ServerPlayer p) {
        return Seers.offerable(seer, p).stream().map(x -> x.id).toList();
    }

    // ---- 3. the Seer ----

    /** Within seer.repelRadius no monster takes a target, lands a blow or spawns naturally, and those inside are driven out; thralls, bosses and radius 0 are exempt. */
    private static void repel(GameTestHelper h) {
        var seer = seer(h);
        var p = isolated(player(h));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);       // a creative player takes no blow anyway
        int radius = EUConfig.SEER_REPEL_RADIUS.get();
        var zombie = (net.minecraft.world.entity.monster.Zombie) ThrallGameTests.still(h, EntityType.ZOMBIE, 6, 1, 6);
        var thrall = (net.minecraft.world.entity.monster.Zombie) ThrallGameTests.still(h, EntityType.ZOMBIE, 6, 1, 2);
        var wither = ThrallGameTests.still(h, EntityType.WITHER, 2, 1, 6);
        try {
            zombie.setTarget(p);
            check(h, zombie.getTarget() == null, "a monster near him takes no target");
            float hp = p.getHealth();
            zombie.doHurtTarget(p);
            check(h, p.getHealth() == hp, "nor lands a blow");
            elucent.eidolon.util.EntityUtil.enthrall(p, thrall);
            var victim = ThrallGameTests.still(h, EntityType.PIG, 7, 1, 2);
            float pigHp = victim.getHealth();
            thrall.doHurtTarget(victim);
            check(h, victim.getHealth() < pigHp, "a thrall still lands its blows");
            wither.setTarget(p);
            check(h, wither.getTarget() == p, "a boss (forge:bosses) is not kept off");
            wither.setTarget(null);
            var pos = zombie.blockPosition();
            var unborn = EntityType.ZOMBIE.create(h.getLevel());          // spawn cancelling is only allowed before it joins the world
            unborn.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            var natural = new MobSpawnEvent.FinalizeSpawn(unborn, h.getLevel(), pos.getX(), pos.getY(), pos.getZ(), h.getLevel().getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null, null, null);
            MinecraftForge.EVENT_BUS.post(natural);
            check(h, natural.isSpawnCancelled(), "no natural spawn near him");
            var hatched = EntityType.ZOMBIE.create(h.getLevel());         // the cancel flag lives on the mob: a fresh one
            hatched.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            var egg = new MobSpawnEvent.FinalizeSpawn(hatched, h.getLevel(), pos.getX(), pos.getY(), pos.getZ(), h.getLevel().getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null, null, null);
            MinecraftForge.EVENT_BUS.post(egg);
            check(h, !egg.isSpawnCancelled(), "a spawn egg still works");
            cfg(EUConfig.SEER_REPEL_RADIUS, 0);
            zombie.setTarget(p);
            check(h, zombie.getTarget() == p, "radius 0: no circle");
            zombie.doHurtTarget(p);
            check(h, p.getHealth() < hp, "radius 0: the blow lands (the survival player can be hurt)");
            cfg(EUConfig.SEER_REPEL_RADIUS, radius);
            for (var m : List.of(zombie, thrall, wither)) m.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            Seers.driveOut(seer);
            var push = zombie.getDeltaMovement();
            var away = zombie.position().subtract(seer.position());
            check(h, zombie.getTarget() == null && push.x * away.x + push.z * away.z > 0, "driven out: target dropped, pushed away from him, got " + push);
            check(h, thrall.getDeltaMovement().horizontalDistanceSqr() < 1.0E-6, "the thrall is not pushed");
            victim.discard();
            check(h, wither.getDeltaMovement().horizontalDistanceSqr() < 1.0E-6, "the boss is not pushed");
            h.succeed();
        } finally {
            cfg(EUConfig.SEER_REPEL_RADIUS, radius);
            seer.discard();
            zombie.discard();
            thrall.discard();
            wither.discard();
            leave(p);
        }
    }

    /** He does not leave while any player's prophecy from him is open (two players), keeps the list through a save, then goes. */
    private static void staysWhilePending(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        var q = player(h);
        var stay = Seers.find(STAY);
        Seers.accept(p, seer, stay);
        Seers.accept(q, seer, stay);
        seer.setDespawnDelay(5);
        h.runAfterDelay(10, () -> {
            try {
                check(h, seer.isAlive() && seer.getDespawnDelay() > 1000, "held while prophecies are open, delay " + seer.getDespawnDelay());
                var tag = new CompoundTag();
                seer.addAdditionalSaveData(tag);
                var copy = EUEntities.SEER.get().create(h.getLevel());
                copy.readAdditionalSaveData(tag);
                check(h, copy.waitsFor(p.getUUID(), STAY) && copy.waitsFor(q.getUUID(), STAY), "the list survives a save");
                Seers.release(p, STAY);
                check(h, seer.hasPending(), "still held by the other player");
                Seers.release(q, STAY);
                check(h, !seer.hasPending(), "free");
                seer.setDespawnDelay(3);
            } catch (RuntimeException e) {
                seer.discard();
                leave(p);
                leave(q);
                throw e;
            }
            h.runAfterDelay(8, () -> {
                try {
                    check(h, seer.isRemoved(), "then he leaves");
                    h.succeed();
                } finally {
                    seer.discard();
                    leave(p);
                    leave(q);
                }
            });
        });
    }

    /** Scripted trades become his offers; he appears near a player (script, discovery .summonSeer), once per area. */
    private static void tradesAndAppearing(GameTestHelper h) {
        var seer = seer(h);
        var p = isolated(player(h));
        var level = h.getLevel();
        try {
            var offers = seer.getOffers();
            check(h, offers.size() == 2 && offers.get(0).getResult().is(Registry.PARCHMENT.get()), "the example pack's two trades, got " + offers.size());
            check(h, EUBinding.INSTANCE.summonSeer(p) == null, "not while one is within seer.detectRadius");
            seer.discard();
            var summoned = EUBinding.INSTANCE.summonSeer(p);
            check(h, summoned != null && summoned.distanceTo(p) < 16, "he appears near the player at " + p.blockPosition().toShortString());
            check(h, summoned.getDespawnDelay() > 0 && summoned.getDespawnDelay() <= Seers.APPEARANCE_TICKS, "for a while");
            summoned.discard();
            new Discovery(rl("eu_probe:omen")).summonSeer(1).grant(p);
            var around = level.getEntitiesOfClass(SeerEntity.class, p.getBoundingBox().inflate(16));
            check(h, around.size() == 1, "a discovery's .summonSeer(1) brings him, got " + around.size());
            around.forEach(SeerEntity::discard);
            h.succeed();
        } finally {
            seer.discard();
            for (var s : level.getEntitiesOfClass(SeerEntity.class, p.getBoundingBox().inflate(32))) s.discard();
            leave(p);
        }
    }

    /** A discovery made within seer.detectRadius of him reaches him: seerSensed and the discovery's .seerLine. */
    private static void sensesDiscovery(GameTestHelper h) {
        var seer = seer(h);
        var p = isolated(player(h));
        var hook = Seers.onSensed;
        int radius = EUConfig.SEER_DETECT_RADIUS.get();
        try {
            var sensed = new ArrayList<String>();
            Seers.onSensed = (pl, s, id) -> sensed.add(id + "@" + (s == seer));
            var d = new Discovery(rl("eu_probe:sensed")).seerLine("probe sensed").repeatable();
            heard(p);
            d.grant(p);
            check(h, sensed.equals(List.of("eu_probe:sensed@true")), "seerSensed with him, got " + sensed);
            check(h, heard(p).contains("probe sensed"), "he says the discovery's line");
            cfg(EUConfig.SEER_DETECT_RADIUS, 1);
            d.grant(p);
            check(h, sensed.size() == 1 && heard(p).isEmpty(), "farther than the radius: nothing");
            h.succeed();
        } finally {
            Seers.onSensed = hook;
            cfg(EUConfig.SEER_DETECT_RADIUS, radius);
            seer.discard();
            leave(p);
        }
    }

    /** patrons.multiplePatrons: off, a second patron-required god refuses; on, both are served and the next moves up on a revoke. */
    private static void multiplePatrons(GameTestHelper h) {
        var light = Deities.LIGHT_DEITY_ID;
        var dark = Deities.DARK_DEITY_ID;
        var free = ThrallGameTests.probeGod();
        var p = isolated(player(h));
        boolean was = EUConfig.MULTIPLE_PATRONS.get();
        try {
            cfg(EUConfig.MULTIPLE_PATRONS, false);
            check(h, Patrons.pledge(p, light) == null, "pledged to the Light");
            check(h, Patrons.pledge(p, dark) != null, "off: the Dark refuses while the Light is the major patron");
            check(h, Patrons.pledge(p, free) == null, "a free god is a minor pledge either way");
            cfg(EUConfig.MULTIPLE_PATRONS, true);
            check(h, Patrons.pledge(p, dark) == null, "on: the Dark accepts too");
            check(h, light.equals(Patrons.majorPatron(p)) && Patrons.pledged(p, dark), "the first stays major, the Dark is served");
            Patrons.revoke(p, light, 0);
            check(h, dark.equals(Patrons.majorPatron(p)), "revoking the major moves the next required god up");
            check(h, Patrons.pledge(p, light) == null && dark.equals(Patrons.majorPatron(p)), "on: the Light again, as a minor pledge");
            cfg(EUConfig.MULTIPLE_PATRONS, false);
            Patrons.revoke(p, dark, 0);
            check(h, Patrons.majorPatron(p) == null && Patrons.pledged(p, light), "off: revoking the major moves nobody up, got " + Patrons.majorPatron(p));
            h.succeed();
        } finally {
            cfg(EUConfig.MULTIPLE_PATRONS, was);
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** A held prophecy is checked against the player's record: another Seer's stops holding him; an offline player with no saved record keeps him waiting. */
    private static void pendingPrune(GameTestHelper h) {
        declare();
        var giver = seer(h);
        var other = (SeerEntity) ThrallGameTests.still(h, EUEntities.SEER.get(), 6, 1, 2);
        var p = isolated(player(h));
        var offline = java.util.UUID.randomUUID();
        Seers.accept(p, giver, Seers.find(STAY));
        other.addPending(p.getUUID(), STAY);                           // not his: the player's record names the giver
        other.addPending(offline, STAY);
        giver.tickCount = 99;                                         // the check runs every 100 ticks
        other.tickCount = 99;
        h.runAfterDelay(3, () -> {
            try {
                check(h, giver.waitsFor(p.getUUID(), STAY), "the giver still waits for it");
                check(h, !other.waitsFor(p.getUUID(), STAY), "another Seer is not held by it");
                check(h, other.waitsFor(offline, STAY), "an offline player with no saved record keeps him waiting");
                h.succeed();
            } finally {
                giver.discard();
                other.discard();
                leave(p);
            }
        });
    }

    /** A letter lost any way but fire: he writes it again with the progress so far; a copy back in the inventory catches up. */
    private static void letterAgain(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        try {
            var letter = acceptByTalk(h, seer, p, REISSUE);
            kill(h, p, EntityType.ZOMBIE);
            p.getInventory().removeItem(letter);
            var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(5, 1, 5));
            var dropped = new ItemEntity(h.getLevel(), at.x, at.y, at.z, letter);
            h.getLevel().addFreshEntity(dropped);
            dropped.hurt(h.getLevel().damageSources().cactus(), 10);
            check(h, dropped.isRemoved() && Tasks.isActive(p, REISSUE) && !Tasks.isLost(p, REISSUE), "a cactus destroys the paper, not the prophecy");
            heard(p);
            check(h, Seers.interact(seer, p) && !Seers.isAsking(p), "he speaks and asks nothing");
            var said = heard(p);
            check(h, said.stream().anyMatch(l -> l.contains("written it again") || l.contains("letter_again")), "he says he wrote it again, got " + said);
            var again = letter(p, REISSUE);
            check(h, !again.isEmpty() && p.getUUID().equals(SealedLetterItem.owner(again)) && tooltip(again).stream().anyMatch(l -> l.endsWith(" 1/2")),
                    "a fresh letter with the progress so far, got " + tooltip(again));
            Seers.interact(seer, p);
            check(h, p.getInventory().items.stream().filter(s -> REISSUE.equals(SealedLetterItem.prophecyOf(s))).count() == 1, "carrying it, he does not write another");
            if (Seers.isAsking(p)) chat(p, "no");
            p.getInventory().removeItem(again);
            kill(h, p, EntityType.ZOMBIE);
            check(h, Tasks.isDone(p, REISSUE) && !again.hasFoil(), "a copy outside the inventory misses the progress");
            p.getInventory().add(again);                                  // moves it into a slot (a new stack)
            var back = letter(p, REISSUE);
            check(h, !back.hasFoil(), "still stale when it comes back");
            p.tickCount = 20;
            back.inventoryTick(h.getLevel(), p, 0, false);
            check(h, back.hasFoil() && tooltip(back).stream().anyMatch(l -> l.endsWith(" 2/2")), "back in the inventory it catches up, got " + tooltip(back));
            h.succeed();
        } finally {
            seer.discard();
            leave(p);
        }
    }

    /** A god's calling is open: his remark goes to chat only, so the god's question stays on the action bar. */
    private static void callingKept(GameTestHelper h) {
        var seer = seer(h);
        var p = isolated(player(h));
        var god = ThrallGameTests.probeGod();
        try {
            com.bluelotuscoding.eidolonunchained.patron.Callings.offer(p, god);
            check(h, com.bluelotuscoding.eidolonunchained.patron.Callings.inConversation(p), "the god calls");
            var asked = heard(p);
            check(h, !asked.isEmpty() && asked.stream().allMatch(l -> l.startsWith("?")), "its question awaits an answer, got " + asked);
            var chat = new ArrayList<String>();
            new Discovery(rl("eu_probe:sensed_in_calling")).seerLine("probe remark").grant(p);
            var after = heard(p, chat);
            check(h, after.isEmpty(), "no Seer line replaces the god's question, got " + after);
            check(h, chat.stream().anyMatch(l -> l.endsWith("probe remark")), "his remark is in chat, got " + chat);
            check(h, com.bluelotuscoding.eidolonunchained.patron.Callings.inConversation(p), "the calling stays open");
            h.succeed();
        } finally {
            com.bluelotuscoding.eidolonunchained.patron.Callings.forget(p);
            seer.discard();
            leave(p);
        }
    }

    /** A record whose objectives are all met without a step (a /reload lowered the count) completes on the next event. */
    private static void taskAllMet(GameTestHelper h) {
        declare();
        var p = isolated(player(h));
        var T = ResearchBuilder.Tasks.INSTANCE;
        try {
            check(h, Fate.give(p, FATE_C), "given");
            kill(h, p, EntityType.ZOMBIE);
            kill(h, p, EntityType.ZOMBIE);
            Tasks.declare(new Fate(FATE_C)).objective(T.kill("minecraft:zombie", 2));
            kill(h, p, EntityType.SKELETON);
            check(h, !Tasks.isActive(p, FATE_C) && Tasks.completed(p, FATE_C) == 1, "fulfilled on the next event");
            h.succeed();
        } finally {
            Tasks.declare(new Fate(FATE_C)).objective(T.kill("minecraft:zombie", 3));
            leave(p);
        }
    }

    /**
     * .letter is what the page shows (%s = the player) and the .message is then said; a letter from before GeckoLib gets its
     * id on the next tick; a dead or offline owner's letter burnt on the ground is not lost.
     */
    private static void letterTextAndOwner(GameTestHelper h) {
        declare();
        var seer = seer(h);
        var p = isolated(player(h));
        var level = h.getLevel();
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(5, 1, 5));
        try {
            var letter = acceptByTalk(h, seer, p, LETTER_TEXT);
            letter.getTag().remove(software.bernie.geckolib.animatable.GeoItem.ID_NBT_KEY);
            p.getInventory().tick();
            check(h, software.bernie.geckolib.animatable.GeoItem.getId(letter) != Long.MAX_VALUE, "an old letter without an animation id gets one");
            kill(h, p, EntityType.ZOMBIE);
            p.getInventory().removeItem(letter);
            p.setItemInHand(InteractionHand.MAIN_HAND, letter);
            letter.use(level, p, InteractionHand.MAIN_HAND);
            var page = letter.getTag().getList("letter", net.minecraft.nbt.Tag.TAG_STRING);
            var written = page.size() == 1 ? Component.Serializer.fromJson(page.getString(0)).getString() : "";
            check(h, written.equals("probe letter for " + p.getGameProfile().getName()), ".letter, not the message, with %s = the player, got " + page);
            heard(p);
            openNow(h, p, letter);
            check(h, Tasks.completed(p, LETTER_TEXT) == 1 && heard(p).contains("probe said"), "with its own .letter, the message is said once it burns");
            // the owner dead, then offline: a letter burnt on the ground waits for them
            var gone = acceptByTalk(h, seer, p, OWNER_GONE);
            p.getInventory().removeItem(gone);
            p.setHealth(0);
            var a = new ItemEntity(level, at.x, at.y, at.z, gone.copy());
            level.addFreshEntity(a);
            a.hurt(level.damageSources().inFire(), 10);
            p.setHealth(20);
            check(h, a.isRemoved() && Tasks.isActive(p, OWNER_GONE) && !Tasks.isLost(p, OWNER_GONE), "a dead owner's letter burns without losing the prophecy");
            var offline = gone.copy();
            offline.getTag().putUUID("owner", java.util.UUID.randomUUID());
            var b = new ItemEntity(level, at.x, at.y, at.z, offline);
            level.addFreshEntity(b);
            b.hurt(level.damageSources().inFire(), 10);
            check(h, b.isRemoved() && Tasks.isActive(p, OWNER_GONE), "an offline owner's letter burns without a lookup failing");
            h.succeed();
        } finally {
            seer.discard();
            leave(p);
        }
    }

    // ---- 4. the example pack ----
    /** The example book prophecies (Sacred / Wicked), bones_beneath's .near, and the Light's fate chain. */
    private static void examples(GameTestHelper h) {
        var seer = seer(h);
        var p = player(h);
        EUGameTests.atNight(h, x -> {
            try {
                var bones = Seers.find(rl("eu_examples:bones_beneath"));
                check(h, bones != null && "structure".equals(bones.near[0]) && RITES.equals(bones.research) && bones.letter.size() == 4, "bones_beneath waits for a mineshaft near him, with its own letter");
                var light = rl("eu_examples:scripture_of_light");
                var dark = rl("eu_examples:scripture_of_dark");
                check(h, !ids(seer, p).contains(light) && !ids(seer, p).contains(dark), "no sign known: no book prophecy");
                KnowledgeUtil.grantSign(p, Signs.find(rl("eidolon:sacred")));
                check(h, ids(seer, p).contains(light) && !ids(seer, p).contains(dark), "the Sacred sign: the Light's, got " + ids(seer, p));
                Seers.accept(p, seer, Seers.find(light));
                check(h, EUBinding.INSTANCE.giveFate(p, "eu_examples:light_rest_the_dead"), "the Light's fate");
                check(h, !EUBinding.INSTANCE.giveFate(p, "eu_examples:light_rest_the_dead"), "not twice");
                for (int i = 0; i < 5; i++) kill(h, p, EntityType.ZOMBIE);
                check(h, Tasks.isDone(p, light), "five undead at night unseal the letter");
                check(h, EUBinding.INSTANCE.fulfilled(p, "eu_examples:light_rest_the_dead") == 1 && count(p, new ItemStack(Items.GOLDEN_APPLE)) == 1, "the fate's reward");
                check(h, EUBinding.INSTANCE.pursues(p, "eu_examples:light_carry_the_light"), "the storyline goes on");
                var letter = letter(p, light);
                p.getInventory().removeItem(letter);
                p.setItemInHand(InteractionHand.MAIN_HAND, letter);
                openNow(h, p, letter);
                var scripture = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(rl("eu_examples:scripture_of_the_deep"));
                check(h, count(p, new ItemStack(scripture)) == 1, "opening it gives the scripture");
                h.succeed();
            } finally {
                seer.discard();
                leave(p);
            }
        });
    }
}
