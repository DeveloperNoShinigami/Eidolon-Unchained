package com.bluelotuscoding.eidolonunchained.research;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import elucent.eidolon.api.research.Research;
import elucent.eidolon.api.research.ResearchTask;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A scripted research: one task set per scripted step, optionally beside Eidolon's random tasks, and a learned hook. */
public final class ScriptedResearch extends Research {
    private final Map<Integer, TaskSet> sets = new HashMap<>();   // 0-based step (Eidolon's stepsDone) -> set
    private final boolean random;
    private final @Nullable Discovery.Action onResearchComplete;

    public ScriptedResearch(ResourceLocation id, int stars, Map<Integer, List<ScriptTask>> steps, boolean random, @Nullable Discovery.Action onResearchComplete) {
        super(id, stars);
        steps.forEach((step, tasks) -> sets.put(step - 1, new TaskSet(id, step - 1, tasks)));
        this.random = random;
        this.onResearchComplete = onResearchComplete;
    }

    @Nullable TaskSet set(int stepsDone) {
        return sets.get(stepsDone);
    }

    @Override
    public List<ResearchTask> getTasks(int seed, int stepsDone) {
        var set = sets.get(stepsDone);
        if (set == null) return super.getTasks(seed, stepsDone);
        if (!random) return List.of(set.copy());
        var list = new ArrayList<>(super.getTasks(seed, stepsDone).subList(0, 2));
        list.add(set.copy());
        return list;
    }

    @Override
    public void onLearned(ServerPlayer player) {
        super.onLearned(player);
        if (onResearchComplete == null) return;
        try {
            onResearchComplete.run(new EventContext("research").player(player).id(getRegistryName()).with("research", getRegistryName()));
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("research '{}' onResearchComplete threw: {}", getRegistryName(), e.toString());
        }
    }
}
