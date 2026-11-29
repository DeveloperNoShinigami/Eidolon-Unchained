package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.AvatarParticles;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.damage.DivineDamages;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.research.ScriptedResearch;
import com.bluelotuscoding.eidolonunchained.world.WorldEvents;
import com.mojang.authlib.GameProfile;
import elucent.eidolon.capability.IReputation;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.registries.Spells;
import elucent.eidolon.util.KnowledgeUtil;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * In-game proofs of the example pack ({@code gradlew runGameTestServer}): research found by triggers and its task sets,
 * the Eldritch Deity's calling, stages and followers, and the Apostle of Myrkul's ids. Each test uses its own fresh
 * player (a real ServerPlayer in the player list, so kills fire EU's real events) and removes it when done. The example
 * scripts must be loaded (the dev run folders link {@code examples/kubejs}).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class EUGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation RITES = rl("eu_examples:necromantic_rites");
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_myrkul");
    private static final Map<UUID, EmbeddedChannel> CHANNELS = new ConcurrentHashMap<>();

    @GameTestGenerator
    public Collection<TestFunction> tests() {   // vanilla calls generators on a new instance
        var t = new ArrayList<TestFunction>();
        // the test world is a normal one with villages: a visiting Seer would repel mobs and talk into unrelated tests
        cfg(com.bluelotuscoding.eidolonunchained.EUConfig.SEER_VISIT_CHANCE, 0.0);
        // night batch: sets the world to midnight (the .foundBy and step 2 tasks need night)
        t.add(test("night", "research.found_by_kill_at_night", h -> atNight(h, EUGameTests::foundByKillAtNight)));
        t.add(test("night", "research.found_by_skips_known", h -> atNight(h, EUGameTests::foundBySkipsKnown)));
        t.add(test("night", "research.step2_undead_at_night", h -> atNight(h, EUGameTests::step2UndeadAtNight)));
        t.add(test("research", "research.step1_kills", EUGameTests::step1Kills));
        t.add(test("research", "research.learned_hook", EUGameTests::learnedHook));
        t.add(test("eldritch", "eldritch.calling_needs_advancement", EUGameTests::eldritchCalling));
        t.add(test("eldritch", "eldritch.stages_need_proofs", EUGameTests::eldritchStages));
        t.add(test("eldritch", "eldritch.followers_and_avatar", EUGameTests::eldritchFollowersAndAvatar));
        t.add(test("apostle", "apostle.renamed_ids", EUGameTests::apostleIds));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- research ----

    private static void foundByKillAtNight(GameTestHelper h) {
        var p = player(h);
        try {
            p.getInventory().add(new ItemStack(Registry.NOTETAKING_TOOLS.get(), 3));
            kill(h, p, EntityType.SKELETON);
            check(h, count(p, Registry.NOTETAKING_TOOLS.get().getDefaultInstance()) == 2, "first skeleton kill at night uses one tool");
            check(h, notes(p).size() == 1, "first kill gives the Necromantic Rites notes");
            check(h, notes(p).get(0).getTag().getInt("stepsDone") == 0, "notes start at step 0");
            kill(h, p, EntityType.SKELETON);
            check(h, notes(p).size() == 2, "second kill gives notes again (.maxFound(2))");
            kill(h, p, EntityType.SKELETON);
            check(h, notes(p).size() == 2 && count(p, Registry.NOTETAKING_TOOLS.get().getDefaultInstance()) == 1, "third kill gives nothing (limit 2)");
            kill(h, p, EntityType.ZOMBIE);
            check(h, notes(p).size() == 2, "a zombie is not a skeleton");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void foundBySkipsKnown(GameTestHelper h) {
        var p = player(h);
        try {
            KnowledgeUtil.grantResearch(p, Researches.find(RITES));
            p.getInventory().add(new ItemStack(Registry.NOTETAKING_TOOLS.get(), 1));
            kill(h, p, EntityType.SKELETON);
            check(h, notes(p).isEmpty() && count(p, Registry.NOTETAKING_TOOLS.get().getDefaultInstance()) == 1, "known research: no notes, tool kept");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void step1Kills(GameTestHelper h) {
        var p = player(h);
        try {
            var notes = giveNotes(p, 0);
            kill(h, p, EntityType.SKELETON);
            check(h, progress(notes, 0).length == 0, "a skeleton does not count for 'slay 3 zombies'");
            for (int i = 0; i < 3; i++) kill(h, p, EntityType.ZOMBIE);
            check(h, progress(notes, 0).length == 1 && progress(notes, 0)[0] == 3, "three zombies count 3/3, got " + java.util.Arrays.toString(progress(notes, 0)));
            kill(h, p, EntityType.ZOMBIE);
            check(h, progress(notes, 0)[0] == 3, "a fourth zombie does not go past 3/3");
            var tasks = Researches.find(RITES).getTasks(0, 0);
            check(h, tasks.size() == 1, ".random(false): step 1 offers only the scripted set, got " + tasks.size());
            check(h, tasks.get(0).getSlotCount() == 1, "the set has one item slot (8 bones)");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void step2UndeadAtNight(GameTestHelper h) {
        var p = player(h);
        try {
            var notes = giveNotes(p, 1);
            told(p);
            for (int i = 0; i < 4; i++) kill(h, p, i % 2 == 0 ? EntityType.ZOMBIE : EntityType.SKELETON);
            check(h, progress(notes, 1)[0] == 4, "four undead at night count 4/5");
            kill(h, p, EntityType.PIG);
            check(h, progress(notes, 1)[0] == 4, "a pig is not undead");
            kill(h, p, EntityType.HUSK);
            check(h, progress(notes, 1)[0] == 5, "the fifth undead completes the task");
            check(h, told(p).stream().anyMatch(l -> l.contains("The night remembers your work.")), "the task's onComplete spoke to the player");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void learnedHook(GameTestHelper h) {
        var p = player(h);
        try {
            check(h, Researches.find(RITES) instanceof ScriptedResearch, "Necromantic Rites is a scripted research");
            KnowledgeUtil.grantResearch(p, Researches.find(RITES));
            check(h, KnowledgeUtil.knowsResearch(p, RITES), "research learned");
            var shard = ForgeRegistries.ITEMS.getValue(rl("eidolon:soul_shard"));
            check(h, count(p, new ItemStack(shard)) == 1, ".onResearchComplete gave one soul shard");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- the Eldritch Deity ----

    private static void eldritchCalling(GameTestHelper h) {
        var p = player(h);
        var calls = rl("eu_examples:eldritch_deity_calls");
        try {
            check(h, Patrons.requiresCalling(ELDRITCH), "he requires a calling");
            enterAncientCity(p);
            check(h, !Discovery.hasDiscovered(p, calls) && !Callings.wasCalled(p, ELDRITCH), "no calling without walking the deep dark unheard");
            award(h, p, "minecraft:adventure/avoid_vibration");
            enterAncientCity(p);
            check(h, Discovery.hasDiscovered(p, calls), "the calling discovery fired");
            check(h, Callings.wasCalled(p, ELDRITCH), "he called the player");
            check(h, Patrons.pledge(p, ELDRITCH) == null && Patrons.pledged(p, ELDRITCH), "the called player can pledge");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void eldritchStages(GameTestHelper h) {
        var p = player(h);
        try {
            award(h, p, "minecraft:adventure/avoid_vibration");
            check(h, Patrons.pledge(p, ELDRITCH) == null, "pledged");
            Patrons.setReputation(p, ELDRITCH, 80);
            double capped = reputation(p, ELDRITCH);
            check(h, capped <= 50, "without feeding the sculk, reputation stays at the Outer Herald stage (<= 50), got " + capped);
            award(h, p, "minecraft:adventure/kill_mob_near_sculk_catalyst");
            Patrons.setReputation(p, ELDRITCH, 80);
            check(h, reputation(p, ELDRITCH) == 80, "with both proofs reputation goes past 50, got " + reputation(p, ELDRITCH));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void eldritchFollowersAndAvatar(GameTestHelper h) {
        var level = h.getLevel();
        check(h, Deities.find(ELDRITCH) != null, "the Eldritch Deity is registered");
        check(h, Patrons.isFollower(EntityType.WARDEN.create(level), ELDRITCH), "the Warden follows him");
        check(h, !Patrons.isFollower(EntityType.ZOMBIE.create(level), ELDRITCH), "a zombie does not");
        var avatar = rl("eu_examples:eldritch_avatar");
        check(h, ForgeRegistries.ENTITY_TYPES.containsKey(avatar), "his avatar entity is registered");
        var emitters = AvatarParticles.BY_ENTITY.get(avatar);
        check(h, emitters != null && emitters.size() == 12, "12 avatar particle emitters, got " + (emitters == null ? 0 : emitters.size()));
        h.succeed();
    }

    // ---- the Apostle of Myrkul ----

    private static void apostleIds(GameTestHelper h) {
        var level = h.getLevel();
        check(h, Deities.find(APOSTLE) != null, "the Apostle of Myrkul is registered");
        check(h, Deities.find(rl("eu_examples:myrkul")) == null, "the old id eu_examples:myrkul is gone");
        check(h, ForgeRegistries.ENTITY_TYPES.containsKey(rl("eu_examples:apostle_of_myrkul_avatar")), "his avatar entity is registered");
        check(h, !ForgeRegistries.ENTITY_TYPES.containsKey(rl("eu_examples:myrkul_avatar")), "the old avatar id is gone");
        check(h, ForgeRegistries.ITEMS.containsKey(rl("eu_examples:bone_blade")), "the Bone Blade is registered");
        for (var chant : List.of("bone_shield", "grave_curse", "bone_volley"))
            check(h, Spells.find(rl("eu_examples:" + chant)) != null, "chant " + chant + " is registered");
        var necrotic = DivineDamages.get(rl("eu_examples:necrotic"));
        check(h, necrotic != null && APOSTLE.equals(necrotic.owner), "necrotic damage belongs to the Apostle, got " + (necrotic == null ? null : necrotic.owner));
        check(h, Patrons.isFollower(EntityType.SKELETON.create(level), APOSTLE), "skeletons follow the Apostle");
        h.succeed();
    }

    // ---- helpers (package-private: the other *GameTests classes in this package use them) ----

    /** A fresh player in the player list; its connection has a channel that keeps what is sent (Forge's placeNewPlayer reads it). */
    /** {@code gradlew runGameTestServer -PeuTests=name1,name2}: only the tests whose names contain one of these (to re-run failures). */
    static Collection<TestFunction> only(Collection<TestFunction> tests) {
        var filter = System.getProperty("eu.gametests", "");
        if (filter.isBlank()) return tests;
        var parts = java.util.Arrays.stream(filter.split(",")).map(String::trim).filter(x -> !x.isEmpty()).toList();
        return tests.stream().filter(t -> parts.stream().anyMatch(t.getTestName()::contains)).toList();
    }

    static ServerPlayer player(GameTestHelper h) {
        var level = h.getLevel();
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "eu-test"));
        level.getServer().getPlayerList().placeNewPlayer(connection, player);
        CHANNELS.put(player.getUUID(), channel);
        var at = h.absolutePos(new BlockPos(4, 1, 4));
        player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        // a test player never ticks, so vanilla's spawn protection (60 ticks) would never run out and block every hit on it
        try {
            var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");   // dev (Mojang) name: tests run in dev only
            f.setAccessible(true);
            f.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot clear the test player's spawn protection", e);
        }
        return player;
    }

    static void leave(ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
        var ch = CHANNELS.remove(p.getUUID());
        if (ch != null) ch.close();
    }

    /** Every packet the server sent the test player since last asked (drains the connection). */
    static List<Object> outbound(ServerPlayer p) {
        var packets = new ArrayList<Object>();
        var ch = CHANNELS.get(p.getUUID());
        for (Object m; (m = ch.readOutbound()) != null; ) packets.add(m);
        return packets;
    }

    /** System chat lines the player got since last asked, as plain text. */
    static List<String> told(ServerPlayer p) {
        var lines = new ArrayList<String>();
        var ch = CHANNELS.get(p.getUUID());
        for (Object m; (m = ch.readOutbound()) != null; )
            if (m instanceof ClientboundSystemChatPacket chat) lines.add(chat.content().getString());
        return lines;
    }

    /** Midnight, then the test once the world has ticked (isDay() reads the sky darkness updated in the tick). */
    static void atNight(GameTestHelper h, Consumer<GameTestHelper> body) {
        h.getLevel().setDayTime(18000);
        h.runAfterDelay(2, () -> body.accept(h));
    }

    /** Spawns the mob in the test area and has the player kill it (LivingDeathEvent with the player as killer). */
    static void kill(GameTestHelper h, ServerPlayer p, EntityType<? extends Mob> type) {
        var mob = h.spawn(type, new BlockPos(4, 1, 6));
        mob.hurt(p.damageSources().playerAttack(p), Float.MAX_VALUE);
        if (mob.isAlive()) mob.kill();
        check(h, mob.isDeadOrDying(), type + " died");
    }

    /** What the world tracker fires when a player walks into an ancient city. */
    static void enterAncientCity(ServerPlayer p) {
        var city = rl("minecraft:ancient_city");
        WorldEvents.fire(new EventContext("structure").player(p).at(p.level(), p.blockPosition()).id(city).with("structure", city));
        dismissSeers(p);
    }

    /** The example eu_examples:seer_omen may bring a Seer to an ancient city; he would repel and talk into other tests. */
    static void dismissSeers(ServerPlayer p) {
        p.level().getEntitiesOfClass(com.bluelotuscoding.eidolonunchained.seer.SeerEntity.class, p.getBoundingBox().inflate(32)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    static void award(GameTestHelper h, ServerPlayer p, String id) {
        var adv = p.getServer().getAdvancements().getAdvancement(rl(id));
        check(h, adv != null, "advancement " + id + " exists");
        for (var criterion : adv.getCriteria().keySet()) p.getAdvancements().award(adv, criterion);
        check(h, p.getAdvancements().getOrStartProgress(adv).isDone(), "advancement " + id + " awarded");
    }

    static ItemStack giveNotes(ServerPlayer p, int stepsDone) {
        var stack = new ItemStack(Registry.RESEARCH_NOTES.get());
        stack.getOrCreateTag().putString("research", RITES.toString());
        stack.getOrCreateTag().putInt("stepsDone", stepsDone);
        p.getInventory().add(stack);
        return notes(p).get(0);
    }

    static List<ItemStack> notes(ServerPlayer p) {
        var list = new ArrayList<ItemStack>();
        for (var s : p.getInventory().items)
            if (s.is(Registry.RESEARCH_NOTES.get()) && s.getTag() != null && RITES.toString().equals(s.getTag().getString("research"))) list.add(s);
        return list;
    }

    /** The scripted task progress saved on the notes for that step (empty until something counted). */
    static int[] progress(ItemStack notes, int step) {
        var tag = notes.getTag();
        if (tag == null || !tag.contains("eu_progress") || tag.getInt("eu_step") != step) return new int[0];
        return tag.getIntArray("eu_progress");
    }

    static int count(ServerPlayer p, ItemStack like) {
        int n = 0;
        for (var s : p.getInventory().items) if (s.is(like.getItem())) n += s.getCount();
        return n;
    }

    static double reputation(ServerPlayer p, ResourceLocation deity) {
        return p.level().getCapability(IReputation.INSTANCE).map(r -> r.getReputation(p, deity)).orElse(-1.0);
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    static ResourceLocation rl(String id) {
        return new ResourceLocation(id);
    }

    /** Sets a config value in memory only: ConfigValue.set writes the toml and a watcher reloads it later, under other batches. */
    static <T> void cfg(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<T> value, T v) {
        try {
            var f = net.minecraftforge.common.ForgeConfigSpec.ConfigValue.class.getDeclaredField("cachedValue");
            f.setAccessible(true);
            f.set(value, v);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
