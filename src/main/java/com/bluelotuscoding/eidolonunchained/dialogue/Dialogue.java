package com.bluelotuscoding.eidolonunchained.dialogue;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DialogueBuilder;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.effigy.Effigies;
import com.bluelotuscoding.eidolonunchained.network.CallingPacket;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.FollowerGate;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.api.spells.SpellCastEvent;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.common.spell.PrayerSpell;
import elucent.eidolon.common.tile.EffigyTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Dialogue (Wave C, D64), on top of the callings' voice ({@link Callings#speak}): prayers with answers, typed talk,
 * unprompted speech under a hard per-player per-speaker limit, and deed memory. Declarations come from
 * {@code EidolonUnchainedEvents.dialogue} ({@link DialogueBuilder}, replaced on every server start and /reload).
 * Everything is keyed by a speaker id (a god today). One conversation per player at a time, a calling included.
 * Per player: {@code eidolonunchained.dialogue {<speaker>: {cooldowns: {kind: game time}, spoke: game time,
 * deeds: {name: {count, since, last}}}}} in the persisted player data, so it survives restarts.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class Dialogue {
    private enum Mode { LISTEN, TALK }

    private record Open(ResourceLocation speaker, Mode mode, long expiresAt, EventContext ctx) {
    }

    /** As the callings: typing the first lines takes a few seconds before the wait proper begins. */
    private static final int TYPING_GRACE_TICKS = 120;
    private static final String ROOT = EidolonUnchained.MOD_ID, NBT = "dialogue";
    private static final Pattern DEED_NAME = Pattern.compile("[a-z0-9_./-]+");

    private static final Map<ResourceLocation, DialogueBuilder> SPEAKERS = new LinkedHashMap<>();
    private static final Map<UUID, Open> OPEN = new HashMap<>();

    /** A demand waiting to be met: one per player, in memory only (cleared on timeout, logout and reload). */
    private record Pending(ResourceLocation speaker, DialogueBuilder.Prayer kind, DialogueBuilder.Answer answer, EventContext ctx, long expiresAt,
                           Map<String, String> vars) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    /** Conversations that began with a prayer at an effigy: the god's speech wakes that effigy only ({@link EventContext#getPos} is its place), not every one nearby. */
    private static final java.util.Set<EventContext> ANCHORED = Collections.newSetFromMap(new WeakHashMap<>());
    /** How near the effigy a demanded event must happen. */
    private static final double DEMAND_RANGE = 8;
    private static @Nullable DialogueProvider provider;

    private Dialogue() {
    }

    // ---- declarations ----

    /** Server scripts: a fresh set (server start, /reload). */
    public static void beginScripted() {
        SPEAKERS.clear();
        PENDING.clear();
    }

    /** {@code event.god(id)}: the god's dialogue, created on first use. */
    public static DialogueBuilder god(ResourceLocation id) {
        if (Deities.find(id) == null) throw new IllegalArgumentException("Eidolon Unchained: dialogue: unknown god '" + id + "'");
        return SPEAKERS.computeIfAbsent(id, DialogueBuilder::new);
    }

    public static @Nullable DialogueBuilder of(ResourceLocation speaker) {
        return SPEAKERS.get(speaker);
    }

    /** The AI hook: null (the default) speaks the scripted lines. */
    public static void setProvider(@Nullable DialogueProvider p) {
        provider = p;
    }

    public static boolean isOpen(Player player) {
        return OPEN.containsKey(player.getUUID());
    }

    private static boolean busy(Player player) {
        return isOpen(player) || Callings.inConversation(player) || com.bluelotuscoding.eidolonunchained.seer.Seers.isAsking(player);
    }

    /** In a prayer, a talk, a calling or the Seer's question: one conversation at a time. */
    public static boolean inConversation(Player player) {
        return busy(player);
    }

    /** The god this player is in a prayer, talk or calling with, or null (none open, or the Seer's question). */
    public static @Nullable ResourceLocation speaker(Player player) {
        var open = OPEN.get(player.getUUID());
        return open != null ? open.speaker() : Callings.god(player);
    }

    /** A god demanded something of the player and waits for it (no other prayer meanwhile). */
    public static boolean hasDemand(Player player) {
        return PENDING.containsKey(player.getUUID());
    }

    // ---- prayer ----

    /** Eidolon's prayer succeeded at an effigy: if its god has prayer kinds, it listens. */
    @SubscribeEvent
    public static void onPrayer(SpellCastEvent.Post event) {
        if (!(event.spell instanceof PrayerSpell) || event.world.isClientSide() || !(event.player instanceof ServerPlayer sp) || sp instanceof FakePlayer) return;
        var god = FollowerGate.deityOf(event.spell);
        if (god != null) Effigies.pray(sp, god, event.pos);            // the effigy prayed at wakes, with dialogue or not
        if (god == null || SPEAKERS.get(god) == null || SPEAKERS.get(god).prayers.isEmpty()) return;
        var effigy = nearestEffigy(event.world, event.pos);
        var ctx = prayerContext(sp, god, event.world, effigy != null ? effigy : event.pos).with("chant", event.spell.getRegistryName());
        if (effigy != null) ANCHORED.add(ctx);
        listen(sp, god, ctx);
    }

    /** The god listens: the player names a prayer kind in chat. False when it has none or the player is mid-conversation. */
    public static boolean listen(ServerPlayer player, ResourceLocation god, EventContext ctx) {
        var d = SPEAKERS.get(god);
        if (d == null || d.prayers.isEmpty()) { skip(player, god, "prayer", "no prayer kinds"); return false; }
        if (busy(player)) { skip(player, god, "prayer", "already in a conversation"); return false; }
        if (hasDemand(player)) { skip(player, god, "prayer", "a demand is pending"); return false; }
        OPEN.put(player.getUUID(), new Open(god, Mode.LISTEN, now(player) + TYPING_GRACE_TICKS + d.talkTimeoutTicks, ctx));
        say(player, god, "listen", ctx, List.of(d.listen, "(" + String.join(", ", d.prayers.keySet()) + ")"), true, null);
        return true;
    }

    /** Script API: listen (kind null) or judge that kind now, as if prayed at the player's place. */
    public static boolean pray(ServerPlayer player, ResourceLocation god, @Nullable String kind) {
        var ctx = prayerContext(player, god, player.level(), player.blockPosition());
        if (kind == null) return listen(player, god, ctx);
        var d = SPEAKERS.get(god);
        var k = d == null ? null : d.prayers.get(Callings.normalize(kind));
        if (k == null) throw new IllegalArgumentException("Eidolon Unchained: '" + god + "' has no prayer kind '" + kind + "'");
        if (busy(player)) { skip(player, god, "prayer", "already in a conversation"); return false; }
        if (hasDemand(player)) { skip(player, god, "prayer", "a demand is pending"); return false; }
        judge(player, d, k, ctx);
        return true;
    }

    /** The god judges: too soon, under the gate or no answer holding gives the refusal; else the first answer that holds. */
    private static void judge(ServerPlayer player, DialogueBuilder d, DialogueBuilder.Prayer k, EventContext ctx) {
        var god = d.speaker;
        long now = now(player);
        OPEN.remove(player.getUUID());
        boolean tooSoon = cooldownUntil(player, god, k.name) > now;
        boolean gate = new PlayerHelper(player).reputation(god.toString()) >= k.minReputation;
        var answer = !tooSoon && gate ? k.first(ctx) : null;
        var given = answer != null ? answer : k.refusal;
        var vars = vars(player, god);                                   // the lines see the deeds as judged
        EidolonUnchained.LOGGER.debug("prayer '{}' to {} by {}: {}", k.name, god, player.getName().getString(),
                answer != null ? (answer.until != null ? "demanded" : "answered") : tooSoon ? "too soon" : !gate ? "under the reputation gate" : "no answer held");
        if (answer != null && answer.until != null) {                  // a demand first: the answer waits until it is met
            startCooldown(player, god, k, now);
            PENDING.put(player.getUUID(), new Pending(god, k, answer, ctx, now + answer.demandTicks, vars));
            say(player, god, "demand:" + k.name, ctx, answer.demand, false, null, vars);
            return;
        }
        run(given, ctx, god);
        if (!tooSoon) startCooldown(player, god, k, now);
        reply(player, god, k, given, answer != null, ctx, vars);
    }

    /** The kind may be prayed again after its cooldown; the deeds since the last prayer start over. */
    private static void startCooldown(ServerPlayer player, ResourceLocation god, DialogueBuilder.Prayer k, long now) {
        var data = data(player, god);
        var cds = data.getCompound("cooldowns");
        cds.putLong(k.name, now + k.cooldownTicks);
        data.put("cooldowns", cds);
        var deeds = data.getCompound("deeds");
        for (var name : deeds.getAllKeys()) deeds.getCompound(name).putInt("since", 0);
        save(player, god, data);
    }

    /** The answer's or refusal's lines (none: silence); an answered opensTalk kind opens a talk. */
    private static void reply(ServerPlayer player, ResourceLocation god, DialogueBuilder.Prayer k, @Nullable DialogueBuilder.Answer given, boolean answered,
                              EventContext ctx, Map<String, String> vars) {
        var d = SPEAKERS.get(god);
        boolean talk = answered && k.opensTalk && d != null && !busy(player);
        if (talk) {
            var talkCtx = talkContext(player, god, ctx.getLevel(), ctx.getPos());
            if (ANCHORED.contains(ctx)) ANCHORED.add(talkCtx);
            OPEN.put(player.getUUID(), new Open(god, Mode.TALK, now(player) + TYPING_GRACE_TICKS + d.talkTimeoutTicks, talkCtx));
        }
        var lines = given == null ? List.<String>of() : given.lines;
        if (lines.isEmpty() && !talk) {
            Callings.speak(player, god, false, Map.of(), List.of());    // clears the hint
            player.displayClientMessage(Component.translatable("eidolonunchained.dialogue.silence", Patrons.deityName(god)), true);
        } else say(player, god, (answered ? "prayer:" : "refuse:") + k.name, ctx, lines, talk, null, vars);
    }

    // ---- demands ----

    /** A demand met (or timed out): the answer's lines and .run, or the kind's refusal and its cost. */
    private static void settle(ServerPlayer player, Pending pd, boolean met) {
        PENDING.remove(player.getUUID());
        var given = met ? pd.answer : pd.kind.refusal;
        EidolonUnchained.LOGGER.debug("demand of '{}' ({}) for {}: {}", pd.speaker, pd.kind.name, player.getName().getString(), met ? "met" : "timed out");
        run(given, pd.ctx, pd.speaker);
        reply(player, pd.speaker, pd.kind, given, met, pd.ctx, pd.vars);
    }

    /** Every EU event (WorldEvents.fire): a demanded trigger kind near the effigy, with its condition, meets the demand. */
    public static void onWorldEvent(EventContext ev) {
        if (PENDING.isEmpty() || !(ev.getPlayer() instanceof ServerPlayer player)) return;
        var pd = PENDING.get(player.getUUID());
        if (pd == null || pd.answer.untilKind == null || !pd.answer.untilKind.equals(ev.getKind())) return;
        var at = ev.getPos() != null ? ev.getPos() : player.blockPosition();
        var level = ev.getLevel() != null ? ev.getLevel() : player.level();
        if (level != pd.ctx.getLevel() || at.distSqr(pd.ctx.getPos()) > DEMAND_RANGE * DEMAND_RANGE) return;
        if (pd.answer.until.matches(ev)) settle(player, pd, true);
    }

    /** When the next prayer of that kind is answered (game time; 0 = now). */
    public static long cooldownUntil(Player player, ResourceLocation god, String kind) {
        return data(player, god).getCompound("cooldowns").getLong(Callings.normalize(kind));
    }

    // ---- talk ----

    /** Script API: a talk opens (the god's listen line, then the player types). */
    public static boolean talk(ServerPlayer player, ResourceLocation god) {
        var d = SPEAKERS.get(god);
        if (d == null) { skip(player, god, "talk", "no dialogue declared"); return false; }
        if (busy(player)) { skip(player, god, "talk", "already in a conversation"); return false; }
        var ctx = talkContext(player, god, player.level(), player.blockPosition());
        OPEN.put(player.getUUID(), new Open(god, Mode.TALK, now(player) + TYPING_GRACE_TICKS + d.talkTimeoutTicks, ctx));
        say(player, god, "listen", ctx, List.of(d.listen), true, null);
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChat(ServerChatEvent event) {
        var player = event.getPlayer();
        var open = OPEN.get(player.getUUID());
        if (open == null) return;
        event.setCanceled(true);                                      // private, as a calling's answer
        var raw = event.getRawText();
        player.sendSystemMessage(Component.translatable("eidolonunchained.calling.you", raw).withStyle(s -> s.withColor(0xAAAAAA)));
        var d = SPEAKERS.get(open.speaker);
        if (d == null) { OPEN.remove(player.getUUID()); return; }      // reloaded away
        var god = open.speaker;
        var msg = Callings.normalize(raw);
        if (DialogueBuilder.says(msg, d.goodbyeWords)) {
            OPEN.remove(player.getUUID());
            say(player, god, "goodbye", open.ctx, List.of(d.goodbyeLine), false, raw);
            return;
        }
        if (open.mode == Mode.LISTEN) {
            for (var k : d.prayers.values()) if (DialogueBuilder.says(msg, k.words)) { judge(player, d, k, open.ctx); return; }
            player.displayClientMessage(Component.translatable("eidolonunchained.dialogue.unclear", String.join(", ", d.prayers.keySet())), false);
            return;
        }
        OPEN.put(player.getUUID(), new Open(god, Mode.TALK, now(player) + d.talkTimeoutTicks, open.ctx));   // speaking resets the quiet
        for (var t : d.topics) {
            if (!DialogueBuilder.says(msg, t.words)) continue;
            var a = t.first(open.ctx);
            if (a == null) continue;
            run(a, open.ctx, god);
            say(player, god, "talk:" + t.words.get(0), open.ctx, a.lines, isOpen(player), raw);
            return;
        }
        say(player, god, "fallback", open.ctx, List.of(d.fallback), true, raw);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || OPEN.isEmpty() && PENDING.isEmpty() || event.getServer().getTickCount() % 20 != 0) return;
        long now = event.getServer().overworld().getGameTime();
        for (var id : List.copyOf(PENDING.keySet())) {                   // copied: a callback may pray again
            var pd = PENDING.get(id);
            var player = event.getServer().getPlayerList().getPlayer(id);
            if (pd == null) continue;
            if (player == null) { PENDING.remove(id); continue; }
            if (pd.answer.untilKind == null && pd.answer.until.matches(prayerContext(player, pd.speaker, pd.ctx.getLevel(), pd.ctx.getPos()))) settle(player, pd, true);
            else if (pd.expiresAt <= now) settle(player, pd, false);
        }
        for (var it = OPEN.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue().expiresAt > now) continue;
            it.remove();
            var player = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (player != null) Callings.speak(player, e.getValue().speaker, false, Map.of(), List.of());   // quiet: it closes
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPEN.remove(event.getEntity().getUUID());
        PENDING.remove(event.getEntity().getUUID());
    }

    // ---- unprompted speech ----

    /** False when the player is mid-conversation or this speaker spoke to them less than its speechCooldown ago. */
    public static boolean canSpeak(Player player, ResourceLocation speaker) {
        if (busy(player)) return false;
        var data = data(player, speaker);
        return !data.contains("spoke") || now(player) - data.getLong("spoke") >= speechCooldown(speaker);
    }

    /** The god speaks unprompted (discovery {@code .speaks}, {@code EidolonUnchained.speak}); false when limited or busy. */
    public static boolean speak(ServerPlayer player, ResourceLocation god, EventContext ctx, List<String> lines) {
        if (Deities.find(god) == null) { skip(player, god, "speech", "unknown god"); return false; }
        if (!canSpeak(player, god)) { skip(player, god, "speech", busy(player) ? "in a conversation" : "spoke too recently"); return false; }
        var data = data(player, god);
        data.putLong("spoke", now(player));
        save(player, god, data);
        say(player, god, "speech", ctx, lines, false, null);
        return true;
    }

    private static long speechCooldown(ResourceLocation speaker) {
        var d = SPEAKERS.get(speaker);
        return d == null ? DialogueBuilder.DEFAULT_SPEECH_COOLDOWN : d.speechCooldownTicks;
    }

    // ---- deed memory ----

    /** A deed name usable in {@code %deed:name%}: lower case letters, digits and {@code _ . / -}. */
    public static String deedName(String name) {
        if (name == null || !DEED_NAME.matcher(name).matches())
            throw new IllegalArgumentException("Eidolon Unchained: deed name '" + name + "' must be lower case letters, digits or _ . / -");
        return name;
    }

    public static void recordDeed(Player player, ResourceLocation speaker, String name) {
        deedName(name);
        var data = data(player, speaker);
        var deeds = data.getCompound("deeds");
        var deed = deeds.getCompound(name);
        deed.putInt("count", deed.getInt("count") + 1);
        deed.putInt("since", deed.getInt("since") + 1);
        deed.putLong("last", now(player));
        deeds.put(name, deed);
        data.put("deeds", deeds);
        save(player, speaker, data);
    }

    public static int deedCount(Player player, ResourceLocation speaker, String name) {
        return data(player, speaker).getCompound("deeds").getCompound(name).getInt("count");
    }

    public static int deedsSincePrayer(Player player, ResourceLocation speaker, String name) {
        return data(player, speaker).getCompound("deeds").getCompound(name).getInt("since");
    }

    /** Game time of the last one, -1 when never. */
    public static long lastDeed(Player player, ResourceLocation speaker, String name) {
        var deed = data(player, speaker).getCompound("deeds").getCompound(name);
        return deed.contains("last") ? deed.getLong("last") : -1;
    }

    /** name -> {count, since, last} (the AI hook's history). */
    public static Map<String, long[]> deeds(Player player, ResourceLocation speaker) {
        var deeds = data(player, speaker).getCompound("deeds");
        var out = new LinkedHashMap<String, long[]>();
        for (var name : deeds.getAllKeys()) {
            var d = deeds.getCompound(name);
            out.put(name, new long[]{d.getInt("count"), d.getInt("since"), d.getLong("last")});
        }
        return out;
    }

    private static Map<String, String> vars(Player player, ResourceLocation speaker) {
        var out = new HashMap<String, String>();
        deeds(player, speaker).forEach((name, v) -> {
            out.put("deed:" + name, String.valueOf(v[0]));
            out.put("deed_since:" + name, String.valueOf(v[1]));
        });
        return out;
    }

    /** {@code /eu discoveries reset}: every speaker's cooldowns, speech times and deeds, and an open conversation. */
    public static void forget(ServerPlayer player) {
        var open = OPEN.remove(player.getUUID());
        PENDING.remove(player.getUUID());
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        root.remove(NBT);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
        if (open != null) Callings.speak(player, open.speaker, false, Map.of(), List.of());
    }

    // ---- internals ----

    private static EventContext prayerContext(ServerPlayer player, ResourceLocation god, Level level, BlockPos pos) {
        return new EventContext("prayer").player(player).item(player.getMainHandItem()).at(level, pos).id(god).with("deity", god);
    }

    private static EventContext talkContext(ServerPlayer player, ResourceLocation god, @Nullable Level level, @Nullable BlockPos pos) {
        var ctx = new EventContext("talk").player(player).item(player.getMainHandItem()).id(god).with("deity", god);
        return level != null && pos != null ? ctx.at(level, pos) : ctx;
    }

    private static @Nullable BlockPos nearestEffigy(Level level, BlockPos pos) {
        // the same box as Eidolon's PrayerSpell.getEffigy
        return Ritual.getTilesWithinAABB(EffigyTileEntity.class, level, new AABB(pos.offset(-4, -4, -4), pos.offset(5, 5, 5))).stream()
                .min(Comparator.comparingDouble(e -> e.getBlockPos().distSqr(pos))).map(EffigyTileEntity::getBlockPos).orElse(null);
    }

    private static void run(@Nullable DialogueBuilder.Answer answer, EventContext ctx, ResourceLocation speaker) {
        if (answer == null || answer.run == null) return;
        try {
            answer.run.run(ctx);
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("dialogue '{}': an answer's .run threw: {}", speaker, e.toString());
        }
    }

    private static void say(ServerPlayer player, ResourceLocation speaker, String trigger, EventContext ctx, List<String> lines, boolean await, @Nullable String message) {
        say(player, speaker, trigger, ctx, lines, await, message, vars(player, speaker));
    }

    private static void say(ServerPlayer player, ResourceLocation speaker, String trigger, EventContext ctx, List<String> lines, boolean await,
                            @Nullable String message, Map<String, String> vars) {
        List<Component> scripted = lines.stream().map(l -> line(l, player, vars)).toList();
        var p = provider;
        CompletableFuture<List<String>> future = null;
        if (p != null) {
            try {
                future = p.respond(new DialogueProvider.Request(trigger, player, speaker, ctx, lines, message, deeds(player, speaker)));
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.warn("dialogue provider failed on {}: {}", trigger, e.toString());
            }
        }
        var anchor = ANCHORED.contains(ctx) && ctx.getLevel() != null && ctx.getPos() != null ? net.minecraft.core.GlobalPos.of(ctx.getLevel().dimension(), ctx.getPos()) : null;
        if (future == null) { Callings.speak(player, speaker, await, vars, scripted, anchor); return; }
        future.whenComplete((words, err) -> player.server.execute(() -> {
            if (player.hasDisconnected()) return;
            if (err != null) EidolonUnchained.LOGGER.warn("dialogue provider failed on {}: {}", trigger, err.toString());
            if (err != null || words == null || words.isEmpty()) Callings.speak(player, speaker, await, vars, scripted, anchor);
            else Callings.speak(player, speaker, await, Map.of(), words.stream().map(w -> (Component) Component.literal(w)).toList(), anchor);
        }));
    }

    /** A lang key or plain text; plain text has its deed placeholders filled here, lang text on the client. */
    private static Component line(String keyOrText, ServerPlayer player, Map<String, String> vars) {
        var text = CallingPacket.fill(keyOrText, vars);
        return Component.translatableWithFallback(text, text, player.getDisplayName());
    }

    private static void skip(ServerPlayer player, ResourceLocation speaker, String what, String why) {
        EidolonUnchained.LOGGER.info("Dialogue ({}) of {} with {} skipped: {}", what, speaker, player.getName().getString(), why);
    }

    private static long now(Player player) {
        return player.level().getGameTime();
    }

    private static CompoundTag data(Player player, ResourceLocation speaker) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT).getCompound(NBT).getCompound(speaker.toString());
    }

    private static void save(Player player, ResourceLocation speaker, CompoundTag data) {
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        var all = root.getCompound(NBT);
        all.putInt("v", 1);
        all.put(speaker.toString(), data);
        root.put(NBT, all);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
    }
}
