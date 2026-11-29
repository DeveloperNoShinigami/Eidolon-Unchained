package com.bluelotuscoding.eidolonunchained.task;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.research.ScriptTask;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The shared task core (Wave D) of prophecies (the Seer's) and fates (the gods'): objectives are research tasks that
 * track an event ({@code EidolonUnchained.tasks.kill / biome / structure / dimension / ritual / chant / craft / on}, any
 * discovery trigger plus conditions plus a count), progress is per player ({@link Tasks}), rewards come from scripts.
 */
@SuppressWarnings("unchecked")
public abstract class TaskBuilder<T extends TaskBuilder<T>> {
    public final ResourceLocation id;
    public final List<ScriptTask> objectives = new ArrayList<>();
    public @Nullable Discovery.Action onComplete;
    public @Nullable ResourceLocation then;
    public boolean once = true;

    protected TaskBuilder(ResourceLocation id) {
        this.id = id;
    }

    /** "prophecy" or "fate", saved with the player's progress. */
    public abstract String kind();

    @Info("An objective (all must be met): EidolonUnchained.tasks.kill(...), .biome, .structure, .dimension, .ritual, .chant, .craft or .on(trigger).when(...).count(n). Hand-in tasks (items, xp) belong to the research table")
    public T objective(ScriptTask task) {
        if (task == null || !task.tracked())
            throw new IllegalArgumentException("Eidolon Unchained: " + kind() + " '" + id + "': an objective must track an event (items and xp are paid at a research table)");
        objectives.add(task);
        return (T) this;
    }

    @Info("Script reward when it is fulfilled: ctx => … (ctx.player)")
    public T onComplete(Discovery.Action fn) {
        this.onComplete = fn;
        return (T) this;
    }

    @Info("The next one in the storyline")
    public T then(String nextId) {
        this.then = Ids.of(nextId, kind());
        return (T) this;
    }

    @Info("Once per player (the default)")
    public T once() {
        this.once = true;
        return (T) this;
    }

    @Info("May be taken again after it is fulfilled")
    public T repeatable() {
        this.once = false;
        return (T) this;
    }

    /** Every objective met: the prophecy's letter unseals, the fate is fulfilled. */
    protected abstract void objectivesMet(ServerPlayer player, EventContext ctx);

    /** Progress changed (the prophecy copies it onto its letters). */
    protected void progressChanged(ServerPlayer player, int[] progress) {
    }

    protected void runOnComplete(EventContext ctx) {
        if (onComplete == null) return;
        try {
            onComplete.run(ctx);
        } catch (RuntimeException e) {
            com.bluelotuscoding.eidolonunchained.EidolonUnchained.LOGGER.error("{} '{}': onComplete threw: {}", kind(), id, e.toString());
        }
    }

    protected void check() {
        if (objectives.isEmpty()) throw new IllegalArgumentException("Eidolon Unchained: " + kind() + " '" + id + "' has no .objective(...)");
    }
}
