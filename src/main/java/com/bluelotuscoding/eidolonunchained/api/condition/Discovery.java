package com.bluelotuscoding.eidolonunchained.api.condition;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Researches;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A discovery (Phase 4, spec §8): "when this happens, and these conditions hold, give this". Declared in server scripts
 * through {@code EidolonUnchainedEvents.discoveries(e => e.discover(id)…)} (rebuilt on server start and {@code /reload}) or
 * as {@code research(id).discoveredBy(...)} in startup scripts. Once per player by default, remembered in the player's
 * persistent NBT {@code eidolonunchained.discoveries} (rule C6).
 */
public final class Discovery {
    public static final Set<String> KINDS = Set.of("kill", "biome", "biome_left", "structure", "structure_left", "dimension",
            "pickup", "craft", "equip", "ritual", "tame", "enthrall", "chant", "research", "fact", "sign", "rune", "stage", "time");

    public interface Action {
        void run(EventContext ctx);
    }

    final ResourceLocation id;
    String kind;
    @Nullable ResourceLocation kindId;
    final List<Condition> conditions = new ArrayList<>();
    final List<ResourceLocation> research = new ArrayList<>(), notes = new ArrayList<>(), facts = new ArrayList<>(), signs = new ArrayList<>(), runes = new ArrayList<>();
    final List<Object[]> reputation = new ArrayList<>();
    @Nullable String message;
    @Nullable Action action;
    boolean once = true;
    /** With repeatable: how many times per player (0 = no limit). */
    int times = 0;
    /** Fires on every n-th match (1 = every match). */
    int count = 1;
    final List<ResourceLocation> offers = new ArrayList<>();
    /** Dialogue (Wave C): {god, deed name} recorded, and {god, lines} spoken unprompted. */
    final List<Object[]> deeds = new ArrayList<>(), speeches = new ArrayList<>();
    /** Wave D: the Seer's chance appearance, and his line when it is made near him. */
    double seerChance;
    @Nullable String seerLine;

    public Discovery(ResourceLocation id) {
        this.id = id;
    }

    public ResourceLocation id() {
        return id;
    }

    @Info("What triggers it: kill | biome | biome_left | structure | structure_left | dimension | pickup | craft | equip | ritual | tame | enthrall | chant | research | fact | sign | rune | stage | time (every 5 s for each player)")
    public Discovery on(String kind) {
        var k = kind.toLowerCase();
        if (!KINDS.contains(k)) throw new IllegalArgumentException("Eidolon Unchained: discovery '" + id + "': unknown trigger '" + kind + "', expected one of " + KINDS);
        this.kind = k;
        return this;
    }

    @Info("Trigger plus the id it must be about, e.g. .on('biome', 'minecraft:deep_dark') or .on('ritual', 'mypack:storm_rite')")
    public Discovery on(String kind, String id) {
        on(kind);
        this.kindId = Ids.of(id, kind);
        return this;
    }

    @Info("A condition that must also hold (several .when calls must all hold)")
    public Discovery when(Condition condition) {
        conditions.add(condition);
        return this;
    }

    @Info("The same with a plain function: ctx => boolean")
    public Discovery when(Conditions.ContextTest fn) {
        return when(Condition.of(fn));
    }

    public Discovery grantResearch(String id) {
        research.add(Ids.of(id, "research"));
        return this;
    }

    @Info("Research notes for this research (eidolon:research_notes, to finish at a research table); dropped if the inventory is full")
    public Discovery grantNotes(String id) {
        notes.add(Ids.of(id, "research"));
        return this;
    }

    public Discovery grantFact(String id) {
        facts.add(Ids.of(id, "fact"));
        return this;
    }

    public Discovery grantSign(String id) {
        signs.add(Ids.of(id, "sign"));
        return this;
    }

    public Discovery grantRune(String id) {
        runes.add(Ids.of(id, "rune"));
        return this;
    }

    @Info("Change reputation with a deity (negative to lose it)")
    public Discovery reputation(String deityId, double amount) {
        reputation.add(new Object[]{deityId, amount});
        return this;
    }

    @Info("An action-bar line: a lang key or plain text")
    public Discovery message(String keyOrText) {
        this.message = keyOrText;
        return this;
    }

    @Info("Any script: ctx => … (ctx.player, ctx.entity, ctx.item, ctx.id, ctx.kind)")
    public Discovery run(Action fn) {
        this.action = fn;
        return this;
    }

    @Info("Fires on the n-th matching event (counted per player), e.g. .count(10) on 'kill' = the tenth kill")
    public Discovery count(int n) {
        if (n < 1) throw new IllegalArgumentException("Eidolon Unchained: discovery '" + id + "': count(n) needs n >= 1");
        this.count = n;
        return this;
    }

    @Info("The god calls the player: its greeting and question are typed out and the player answers in chat (deity(...).calling sets the words)")
    public Discovery offersPatronage(String deityId) {
        offers.add(Ids.of(deityId, "deity"));
        return this;
    }

    @Info("Deed memory: the god remembers this (a count and the last time per player); read with C.player().deed(...), player.data.eidolon.deeds(...) and %deed:name% in lines")
    public Discovery deed(String deityId, String name) {
        deeds.add(new Object[]{Ids.of(deityId, "deity"), com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.deedName(name)});
        return this;
    }

    @Info("The god speaks unprompted (lines typed out, lang keys or text). Within the god's speechCooldown or mid-conversation it waits: the discovery does not fire and is tried again on the next match")
    public Discovery speaks(String deityId, String... lines) {
        speeches.add(new Object[]{Ids.of(deityId, "deity"), List.of(lines)});
        return this;
    }

    @Info("Wave D: with this chance (0-1) the Seer appears near the player when it fires (not when one is already within seer.detectRadius)")
    public Discovery summonSeer(double chance) {
        if (!(chance > 0 && chance <= 1)) throw new IllegalArgumentException("Eidolon Unchained: discovery '" + id + "': summonSeer(chance) needs 0 < chance <= 1");
        this.seerChance = chance;
        return this;
    }

    @Info("Wave D: what a Seer within seer.detectRadius says when this is discovered near him (lang key or text, %s = the player); the seerSensed event fires either way")
    public Discovery seerLine(String keyOrText) {
        this.seerLine = keyOrText;
        return this;
    }

    public @Nullable String seerLine() {
        return seerLine;
    }

    @Info("Once per player (the default)")
    public Discovery once() {
        this.once = true;
        return this;
    }

    @Info("Every time it triggers")
    public Discovery repeatable() {
        this.once = false;
        this.times = 0;
        return this;
    }

    @Info("Up to this many times per player")
    public Discovery repeatable(int times) {
        if (times < 1) throw new IllegalArgumentException("Eidolon Unchained: discovery '" + id + "': repeatable(n) needs n >= 1");
        this.once = times == 1;
        this.times = times;
        return this;
    }

    // ---- evaluation ----

    boolean accepts(EventContext ctx) {
        if (kind == null || !kind.equals(ctx.getKind()) || ctx.getPlayer() == null) return false;
        if (kindId != null && !kindId.equals(ctx.idOf(kind))) return false;
        for (var c : conditions) if (!c.matches(ctx)) return false;
        return true;
    }

    void apply(EventContext ctx) {
        var player = ctx.getPlayer();
        if (once && hasDiscovered(player, id)) return;
        if (!once && times > 0 && count(player, id) >= times) return;
        // a speech that can't be said now waits for a later match: nothing fires or counts (deeds included)
        for (var s : speeches) if (!com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.canSpeak(player, (ResourceLocation) s[0])) return;
        if (count > 1 && !step(player, id, count)) return;
        reward(ctx);
    }

    /** {@code /eu discoveries grant}: its rewards for this player now, skipping the trigger, conditions and once (testing). */
    public void grant(Player player) {
        reward(new EventContext(kind == null ? "command" : kind).player(player).at(player.level(), player.blockPosition()));
    }

    private void reward(EventContext ctx) {
        var player = ctx.getPlayer();
        var helper = new PlayerHelper(player);
        try {
            for (var r : research) helper.grantResearch(r.toString());
            for (var n : notes) giveNotes(player, n);
            for (var f : facts) helper.grantFact(f.toString());
            for (var s : signs) helper.grantSign(s.toString());
            for (var r : runes) helper.grantRune(r.toString());
            for (var rep : reputation) {
                double amount = ((Number) rep[1]).doubleValue();
                if (amount >= 0) helper.addReputation((String) rep[0], amount); else helper.subtractReputation((String) rep[0], -amount);
            }
            for (var d : deeds) com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.recordDeed(player, (ResourceLocation) d[0], (String) d[1]);
            if (message != null) player.displayClientMessage(Component.translatableWithFallback(message, message), true);
            if (action != null) action.run(ctx);
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                for (var s : speeches) {
                    @SuppressWarnings("unchecked") var lines = (List<String>) s[1];
                    com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.speak(sp, (ResourceLocation) s[0], ctx, lines);
                }
                for (var god : offers) com.bluelotuscoding.eidolonunchained.patron.Callings.offer(sp, god);
                com.bluelotuscoding.eidolonunchained.seer.Seers.onDiscovery(this, sp, ctx);
                if (seerChance > 0 && sp.getRandom().nextDouble() < seerChance) com.bluelotuscoding.eidolonunchained.seer.Seers.summonNear(sp);
            }
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("discovery '{}' failed: {}", id, e.toString());
            return;                                // not counted: once the script is fixed the player can still find it
        }
        if (once) { if (!hasDiscovered(player, id)) markDiscovered(player, id); }
        else if (times > 0) addCount(player, id);
        EidolonUnchained.LOGGER.debug("discovery {} for {} ({})", id, player.getName().getString(), ctx);
    }

    /** As Eidolon's notetaking tools make them: {research, stepsDone: 0}. */
    private static void giveNotes(Player player, ResourceLocation researchId) {
        var stack = notes(researchId);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** Fresh research notes for this research (also what an opened prophecy letter becomes). */
    public static ItemStack notes(ResourceLocation researchId) {
        if (Researches.find(researchId) == null) throw new IllegalArgumentException("Eidolon Unchained: unknown research '" + researchId + "'");
        var stack = new ItemStack(Registry.RESEARCH_NOTES.get());
        stack.getOrCreateTag().putString("research", researchId.toString());
        stack.getOrCreateTag().putInt("stepsDone", 0);
        return stack;
    }

    // ---- per-player memory ----

    private static final String ROOT = EidolonUnchained.MOD_ID;

    public static boolean hasDiscovered(Player player, ResourceLocation id) {
        var list = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT).getList("discoveries", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) if (list.getString(i).equals(id.toString())) return true;
        return false;
    }

    public static void markDiscovered(Player player, ResourceLocation id) {
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        root.putInt("v", 1);
        var list = root.getList("discoveries", Tag.TAG_STRING);
        list.add(StringTag.valueOf(id.toString()));
        root.put("discoveries", list);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
        sync(player);
    }

    /** Sends the player's discovered ids to their client (codex chapters locked with {@code .requiresDiscovery}). */
    public static void sync(Player player) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer sp) || sp instanceof net.minecraftforge.common.util.FakePlayer) return;
        var list = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT).getList("discoveries", Tag.TAG_STRING);
        var ids = new ArrayList<String>();
        for (int i = 0; i < list.size(); i++) ids.add(list.getString(i));
        com.bluelotuscoding.eidolonunchained.network.EUNetwork.sendTo(sp, new com.bluelotuscoding.eidolonunchained.network.DiscoveriesPacket(ids));
    }

    /** Counts one more match toward {@code .count(n)}; true (and the count starts over) on the n-th. */
    private static boolean step(Player player, ResourceLocation id, int n) {
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        root.putInt("v", 1);
        var progress = root.getCompound("discovery_progress");
        int now = progress.getInt(id.toString()) + 1;
        boolean fire = now >= n;
        progress.putInt(id.toString(), fire ? 0 : now);
        root.put("discovery_progress", progress);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
        return fire;
    }

    /** How many times a limited repeatable discovery has fired for the player. */
    public static int count(Player player, ResourceLocation id) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT).getCompound("discovery_counts").getInt(id.toString());
    }

    private static void addCount(Player player, ResourceLocation id) {
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        root.putInt("v", 1);
        var counts = root.getCompound("discovery_counts");
        counts.putInt(id.toString(), counts.getInt(id.toString()) + 1);
        root.put("discovery_counts", counts);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
    }

    public static void forget(Player player, @Nullable ResourceLocation id) {
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        if (id == null) { root.remove("discoveries"); root.remove("discovery_counts"); root.remove("discovery_progress"); }
        else {
            var list = root.getList("discoveries", Tag.TAG_STRING);
            var out = new ListTag();
            for (int i = 0; i < list.size(); i++) if (!list.getString(i).equals(id.toString())) out.add(list.get(i));
            root.put("discoveries", out);
            var counts = root.getCompound("discovery_counts");
            counts.remove(id.toString());
            root.put("discovery_counts", counts);
            var progress = root.getCompound("discovery_progress");
            progress.remove(id.toString());
            root.put("discovery_progress", progress);
        }
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
        sync(player);
    }

    @Override
    public String toString() {
        return "Discovery[" + id + " on " + kind + (kindId == null ? "" : " " + kindId) + ", " + conditions.size() + " condition(s)]";
    }
}
