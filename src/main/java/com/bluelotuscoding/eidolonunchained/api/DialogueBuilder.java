package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code EidolonUnchainedEvents.dialogue(e => e.god(id)…)} (Wave C, D64): what a speaker says when prayed to and talked
 * with. Read by {@link com.bluelotuscoding.eidolonunchained.dialogue.Dialogue}. Lines are lang keys or plain text
 * ({@code %s} = the player, {@code %deed:name%} / {@code %deed_since:name%} = deed counts). A speaker is a god today;
 * the id is all the runtime keys on, so other speakers (mobs, the Seer) can use the same builder later.
 */
public final class DialogueBuilder {
    public final ResourceLocation speaker;
    public String listen = "eidolonunchained.dialogue.listen";
    public String fallback = "eidolonunchained.dialogue.fallback";
    public String goodbyeLine = "eidolonunchained.dialogue.goodbye";
    public List<String> goodbyeWords = List.of("goodbye", "farewell", "bye");
    public int talkTimeoutTicks = 60 * 20;
    public static final long DEFAULT_SPEECH_COOLDOWN = 600 * 20;
    public long speechCooldownTicks = DEFAULT_SPEECH_COOLDOWN;
    public final Map<String, Prayer> prayers = new LinkedHashMap<>();
    public final List<Topic> topics = new ArrayList<>();

    public DialogueBuilder(ResourceLocation speaker) {
        this.speaker = speaker;
    }

    @Info("Said after an effigy prayer, before the player names a kind (the kind names follow on their own line)")
    public DialogueBuilder listen(String line) {
        this.listen = line;
        return this;
    }

    @Info("Talk: said when no topic matches the player's words (default: the god does not answer)")
    public DialogueBuilder fallback(String line) {
        this.fallback = line;
        return this;
    }

    @Info("Words that end a talk, and the god's last line")
    public DialogueBuilder goodbye(List<String> words, String line) {
        this.goodbyeWords = phrases(words, "goodbye");
        this.goodbyeLine = line;
        return this;
    }

    @Info("Seconds of quiet before an open prayer or talk closes (default 60)")
    public DialogueBuilder talkTimeout(double seconds) {
        this.talkTimeoutTicks = (int) ticks(seconds, "talkTimeout");
        return this;
    }

    @Info("Seconds between two unprompted speeches (.speaks, EidolonUnchained.speak) to one player (default 600; a hard limit)")
    public DialogueBuilder speechCooldown(double seconds) {
        this.speechCooldownTicks = ticks(seconds, "speechCooldown");
        return this;
    }

    @Info("A prayer kind (blessing, gift, guidance, talk or any name): the name is a word the player types; .words .minReputation .cooldown .answer .when .run .refuse .opensTalk")
    public Prayer prayer(String name) {
        var n = Callings.normalize(name);
        if (n.isEmpty()) throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + speaker + "': a prayer kind needs a name");
        if (prayers.containsKey(n)) throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + speaker + "': prayer kind '" + n + "' declared twice");
        var p = new Prayer(this, n);
        prayers.put(n, p);
        return p;
    }

    @Info("A talk topic: any of these words or phrases anywhere in the player's message; .answer .when .run")
    public Topic topic(String... words) {
        var t = new Topic(this, phrases(List.of(words), "topic"));
        topics.add(t);
        return t;
    }

    private List<String> phrases(List<String> words, String what) {
        var out = new ArrayList<String>();
        for (var w : words) {
            var n = Callings.normalize(String.valueOf(w));
            if (!n.isEmpty()) out.add(n);
        }
        if (out.isEmpty()) throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + speaker + "': " + what + " needs at least one word");
        return List.copyOf(out);
    }

    private long ticks(double seconds, String what) {
        if (!(seconds > 0)) throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + speaker + "': " + what + " must be a number of seconds > 0, got " + seconds);
        return Math.round(seconds * 20);
    }

    /** True when the normalized message holds the phrase as whole words. */
    public static boolean says(String message, List<String> phrases) {
        var padded = " " + message + " ";
        for (var p : phrases) if (padded.contains(" " + p + " ")) return true;
        return false;
    }

    // ---- answers ----

    /** One possible answer: lines, the conditions that must all hold, and the script callback (rewards, costs, anything). */
    public static final class Answer {
        public final List<String> lines;
        public final List<Condition> when = new ArrayList<>();
        public @Nullable Discovery.Action run;
        /** A demand: said first; the lines and .run wait until {@link #until} is met (a trigger kind, or a state when null). */
        public @Nullable List<String> demand;
        public @Nullable String untilKind;
        public @Nullable Condition until;
        public long demandTicks;

        Answer(String[] lines) {
            this.lines = List.of(lines);
        }

        public boolean holds(EventContext ctx) {
            for (var c : when) if (!c.matches(ctx)) return false;
            return true;
        }
    }

    /** Shared by prayer kinds and topics: {@code .answer(lines…)} adds an answer; {@code .when} / {@code .run} apply to the last one. */
    @SuppressWarnings("unchecked")
    public abstract static class Replies<T extends Replies<T>> {
        final DialogueBuilder owner;
        public final List<Answer> answers = new ArrayList<>();
        @Nullable Answer last;

        Replies(DialogueBuilder owner) {
            this.owner = owner;
        }

        abstract String what();

        @Info("An answer (lines typed out one after another; none = a silent answer); the first whose .when all hold is given")
        public T answer(String... lines) {
            last = new Answer(lines);
            answers.add(last);
            return (T) this;
        }

        @Info("A condition the last .answer needs (several must all hold)")
        public T when(Condition condition) {
            if (last == null || !answers.contains(last))
                throw new IllegalStateException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": .when goes after an .answer(...)");
            last.when.add(condition);
            return (T) this;
        }

        @Info("The same with a plain function: ctx => boolean")
        public T when(Conditions.ContextTest fn) {
            return when(Condition.of(fn));
        }

        @Info("Script callback of the last .answer or .refuse: ctx => … (rewards, costs, starting anything; ctx.player, ctx.pos, ctx.item)")
        public T run(Discovery.Action fn) {
            if (last == null) throw new IllegalStateException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": .run goes after an .answer(...) or .refuse(...)");
            last.run = fn;
            return (T) this;
        }

        /** The first answer that holds, or null. */
        public @Nullable Answer first(EventContext ctx) {
            for (var a : answers) if (a.holds(ctx)) return a;
            return null;
        }
    }

    /** A prayer kind. */
    public static final class Prayer extends Replies<Prayer> {
        public final String name;
        public final List<String> words = new ArrayList<>();
        public double minReputation = 0;
        public long cooldownTicks = 1200 * 20;
        public boolean opensTalk;
        public @Nullable Answer refusal;

        Prayer(DialogueBuilder owner, String name) {
            super(owner);
            this.name = name;
            words.add(name);
        }

        @Override
        String what() {
            return "prayer '" + name + "'";
        }

        @Info("More words or phrases that choose this kind (its name always does)")
        public Prayer words(String... more) {
            words.addAll(owner.phrases(List.of(more), what() + " words"));
            return this;
        }

        @Info("Reputation with the god this kind needs (default 0); under it the god refuses")
        public Prayer minReputation(double rep) {
            this.minReputation = rep;
            return this;
        }

        @Info("Seconds before this kind may be prayed again (default 1200), kept in the player's data; too soon, the god refuses")
        public Prayer cooldown(double seconds) {
            this.cooldownTicks = seconds == 0 ? 0 : owner.ticks(seconds, what() + " cooldown");
            return this;
        }

        @Info("The refusal: gate failed, too soon, or no answer held (no lines = silence); a .run after it is the cost")
        public Prayer refuse(String... lines) {
            refusal = new Answer(lines);
            last = refusal;
            return this;
        }

        @Info("The last .answer is a demand first: the god says these lines and waits (.until); met in time, the answer's lines and .run follow, else the refusal")
        public Prayer demand(String... lines) {
            if (last == null || !answers.contains(last))
                throw new IllegalStateException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": .demand goes after an .answer(...)");
            last.demand = List.of(lines);
            return this;
        }

        @Info("The demand is met when this holds at the effigy (checked every second), within the seconds")
        public Prayer until(Condition met, double seconds) {
            return until(null, met, seconds);
        }

        @Info("The demand is met by an event of this trigger kind (as discoveries: 'kill', 'pickup' …) within 8 blocks of the effigy for which the condition holds, within the seconds")
        public Prayer until(@Nullable String kind, Condition met, double seconds) {
            if (last == null || last.demand == null)
                throw new IllegalStateException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": .until goes after a .demand(...)");
            if (kind != null && !Discovery.KINDS.contains(kind))
                throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": unknown trigger kind '" + kind + "'; one of " + Discovery.KINDS);
            if (met == null) throw new IllegalArgumentException("Eidolon Unchained: dialogue '" + owner.speaker + "' " + what() + ": .until needs a condition");
            last.untilKind = kind;
            last.until = met;
            last.demandTicks = owner.ticks(seconds, what() + " demand");
            return this;
        }

        @Info("An answered prayer of this kind opens a talk")
        public Prayer opensTalk() {
            this.opensTalk = true;
            return this;
        }
    }

    /** A talk topic. */
    public static final class Topic extends Replies<Topic> {
        public final List<String> words;

        Topic(DialogueBuilder owner, List<String> words) {
            super(owner);
            this.words = words;
        }

        @Override
        String what() {
            return "topic '" + words.get(0) + "'";
        }
    }
}
