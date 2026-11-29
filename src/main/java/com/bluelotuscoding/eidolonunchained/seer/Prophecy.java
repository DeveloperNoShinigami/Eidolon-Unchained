package com.bluelotuscoding.eidolonunchained.seer;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.task.TaskBuilder;
import com.bluelotuscoding.eidolonunchained.task.Tasks;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.registries.Researches;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A prophecy (Wave D, step 12): the Seer's way of guiding a player to discover something, then research it. Declared in
 * {@code EidolonUnchainedEvents.seer(e => e.prophecy(id)…)}. He offers it in his voice; yes hands over a sealed letter
 * tied to the player (its clue and progress in the tooltip); when every objective is met the letter unseals, and
 * opening it plays the letter (its {@link #letter}, else the message, written on the page) and turns it into research notes for {@link #research} (the real reward, at the table).
 */
public final class Prophecy extends TaskBuilder<Prophecy> {
    public static final Set<String> NEAR_KINDS = Set.of("structure", "block", "biome");

    public List<String> offer = List.of("eidolonunchained.seer.offer");
    public String clue = "eidolonunchained.seer.clue";
    public List<String> message = List.of();
    /** The prophecy written on the opened letter's page; empty = {@link #message}. */
    public List<String> letter = List.of();
    public @Nullable ResourceLocation research;
    public final List<Condition> offeredIf = new ArrayList<>();
    public int weight = 10;
    public long cooldownTicks = 1200 * 20;
    /** {kind, id or #tag}: offered only when this is within seer.detectRadius of the Seer. */
    public @Nullable String[] near;

    public Prophecy(ResourceLocation id) {
        super(id);
    }

    @Override
    public String kind() {
        return "prophecy";
    }

    @Info("His offer (lines typed out one after another, the question last; lang keys or text, %s = the player). The player answers yes or no in chat")
    public Prophecy offer(String... lines) {
        if (lines.length == 0) throw new IllegalArgumentException("Eidolon Unchained: prophecy '" + id + "': .offer needs a line");
        this.offer = List.of(lines);
        return this;
    }

    @Info("The letter's clue, shown in its tooltip (lang key or text)")
    public Prophecy clue(String keyOrText) {
        this.clue = keyOrText;
        return this;
    }

    @Info("His message: written on the opened letter's page, or, when the prophecy has its own .letter, typed across the screen once it burns (lang keys or text)")
    public Prophecy message(String... lines) {
        this.message = List.of(lines);
        return this;
    }

    @Info("The prophecy an unseen hand writes on the opened letter before it burns (lang keys or text, %s = the player). Default: the message")
    public Prophecy letter(String... lines) {
        this.letter = List.of(lines);
        return this;
    }

    /** What the opened letter's page shows. */
    public List<String> letterText() {
        return letter.isEmpty() ? message : letter;
    }

    @Info("The research the opened letter becomes notes for (Eidolon research notes, finished at a research table). Without it the letter is used up")
    public Prophecy research(String researchId) {
        var rl = Ids.of(researchId, "research");
        if (Researches.find(rl) == null) throw new IllegalArgumentException("Eidolon Unchained: prophecy '" + id + "': unknown research '" + researchId + "'");
        this.research = rl;
        return this;
    }

    @Info("Offered only while this holds for the player (several must all hold): known research, patron, reputation, signs …")
    public Prophecy offeredIf(Condition condition) {
        offeredIf.add(condition);
        return this;
    }

    @Info("The same with a plain function: ctx => boolean")
    public Prophecy offeredIf(Conditions.ContextTest fn) {
        return offeredIf(Condition.of(fn));
    }

    @Info("How likely he picks this one among those he can offer (default 10)")
    public Prophecy weight(int weight) {
        if (weight < 1) throw new IllegalArgumentException("Eidolon Unchained: prophecy '" + id + "': weight must be >= 1");
        this.weight = weight;
        return this;
    }

    @Info("Seconds before he offers it again to a player who said no or gave it up (default 1200)")
    public Prophecy cooldown(double seconds) {
        if (!(seconds >= 0)) throw new IllegalArgumentException("Eidolon Unchained: prophecy '" + id + "': cooldown must be >= 0 seconds");
        this.cooldownTicks = Math.round(seconds * 20);
        return this;
    }

    @Info("Offered only when the target is within seer.detectRadius (default 64) of the Seer: near('structure', 'minecraft:ancient_city' | '#minecraft:village'), near('block', 'minecraft:spawner' | '#tag'), near('biome', id | '#tag')")
    public Prophecy near(String kind, String idOrTag) {
        var k = kind.toLowerCase();
        if (!NEAR_KINDS.contains(k)) throw new IllegalArgumentException("Eidolon Unchained: prophecy '" + id + "': near kind must be one of " + NEAR_KINDS + ", got '" + kind + "'");
        Ids.of(idOrTag.startsWith("#") ? idOrTag.substring(1) : idOrTag, k);
        this.near = new String[]{k, idOrTag};
        return this;
    }

    // ---- runtime ----

    @Override
    protected void progressChanged(ServerPlayer player, int[] progress) {
        SealedLetterItem.update(player, id, progress, Tasks.isDone(player, id));
    }

    @Override
    protected void objectivesMet(ServerPlayer player, EventContext ctx) {
        player.displayClientMessage(Component.translatable("eidolonunchained.letter.unsealed").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        Seers.release(player, id);
    }

    /** Opening the unsealed letter: the message, the notes, the script reward and the event. */
    void fulfil(ServerPlayer player) {
        var seerId = Tasks.seer(player, id);
        var seer = seerId != null && player.serverLevel().getEntity(seerId) instanceof SeerEntity s ? s : null;
        Tasks.finish(player, id);
        if (!message.isEmpty() && !letter.isEmpty()) Seers.speakAsSeer(player, seer, message, false);   // without its own .letter, the letter already said it
        runOnComplete(new EventContext("prophecy").player(player).id(id).with("prophecy", id));
        Seers.onCompleted.run(player, seer, id);
    }
}
