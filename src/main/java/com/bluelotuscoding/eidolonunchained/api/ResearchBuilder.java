package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discoveries;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.research.ScriptTask;
import com.bluelotuscoding.eidolonunchained.research.ScriptedResearch;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code EidolonUnchained.research(id).stars(n).foundOn(...).foundBy(...).task(step, T.x(...)).random(bool).onResearchComplete(fn)}
 * — ends in {@code Researches.register(new ScriptedResearch(...), sources…)}. The tasks scripted on one step form one
 * set (one card at the research table) and every task in it must be done.
 */
public final class ResearchBuilder {
    final ResourceLocation id;
    Integer stars;
    final List<ResourceLocation> sources = new ArrayList<>();
    final Map<Integer, List<ScriptTask>> steps = new HashMap<>();   // 1-based step -> its set
    boolean random = false;
    Discovery.Action onResearchComplete;
    final List<Discovery> finders = new ArrayList<>();
    private int discoveryCount = 0;

    ResearchBuilder(ResourceLocation id) {
        this.id = id;
        EURegistry.declare(EURegistry.Stage.RESEARCH, id, "research", this::register);
    }

    private int maxFound = 1;

    @Info("A discovery that grants this research outright: a trigger (kill, biome, structure, ritual, chant … as in discoveries) and conditions")
    public ResearchBuilder discoveredBy(String kind, Condition... conditions) {
        // built (and the trigger checked) before it is registered: a bad trigger leaves nothing half-declared
        var d = new Discovery(new ResourceLocation(id.getNamespace(), "research/" + id.getPath() + "/" + kind + "_" + discoveryCount))
                .on(kind).grantResearch(id.toString());
        for (var c : conditions) d.when(c);
        discoveryCount++;
        Discoveries.declareStartup(d);
        return this;
    }

    @Info("Found while carrying Notetaking Tools: any discovery trigger (kill, biome, structure, dimension, ritual, chant, craft …) and conditions uses one up and gives this research's notes. Once per player unless .maxFound(n)")
    public ResearchBuilder foundBy(String kind, Condition... conditions) {
        var d = new Discovery(new ResourceLocation(id.getNamespace(), "research/" + id.getPath() + "/found_" + kind + "_" + discoveryCount)).on(kind);
        for (var c : conditions) d.when(c);
        discoveryCount++;
        Discoveries.declareStartup(d);
        d.when(ctx -> ctx.getPlayer() != null && !KnowledgeUtil.knowsResearch(ctx.getPlayer(), id)
                && ctx.getPlayer().getInventory().contains(new ItemStack(Registry.NOTETAKING_TOOLS.get())));
        d.run(ctx -> {
            var inv = ctx.getPlayer().getInventory();
            int slot = inv.findSlotMatchingItem(new ItemStack(Registry.NOTETAKING_TOOLS.get()));
            if (slot >= 0) inv.removeItem(slot, 1);
        }).grantNotes(id.toString());
        if (maxFound > 1) d.repeatable(maxFound);
        finders.add(d);
        return this;
    }

    @Info("How many times per player each .foundBy can give notes (default 1), before or after the .foundBy calls")
    public ResearchBuilder maxFound(int times) {
        maxFound = times;
        for (var d : finders) d.repeatable(times);
        return this;
    }

    @Info("Difficulty: how many task steps the research has")
    public ResearchBuilder stars(int stars) {
        if (stars < 1) throw new IllegalArgumentException("Eidolon Unchained: research '" + id + "' stars must be >= 1");
        this.stars = stars;
        return this;
    }

    @Info("A block or entity id the research is found on with Notetaking Tools (right-click; repeatable)")
    public ResearchBuilder foundOn(String blockOrEntityId) {
        sources.add(Ids.of(blockOrEntityId, "research source"));
        return this;
    }

    @Info("A task at the given step (1-based). Several tasks on one step form one set: every task in it must be done")
    public ResearchBuilder task(int step, ScriptTask task) {
        if (task == null) throw new IllegalArgumentException("Eidolon Unchained: research '" + id + "' task is null");
        if (step < 1) throw new IllegalArgumentException("Eidolon Unchained: research '" + id + "' task step must be >= 1");
        steps.computeIfAbsent(step, k -> new ArrayList<>()).add(task);
        return this;
    }

    @Info("false (default): a step with scripted tasks offers only that set. true: the set is offered beside two of Eidolon's random tasks")
    public ResearchBuilder random(boolean random) {
        this.random = random;
        return this;
    }

    @Info("Runs when the player learns this research (reading the completed scroll, a command or a discovery): ctx => { ctx.player … }")
    public ResearchBuilder onResearchComplete(Discovery.Action fn) {
        this.onResearchComplete = fn;
        return this;
    }

    private void register(ResourceLocation id) {
        if (stars == null) throw new IllegalStateException("research '" + id + "' has no .stars(...)");
        if (Researches.find(id) != null) throw new IllegalStateException("a research with id '" + id + "' already exists");
        for (var step : steps.keySet())
            if (step > stars) throw new IllegalStateException("research '" + id + "' has tasks on step " + step + " but only " + stars + " star(s)");
        var research = new ScriptedResearch(id, stars, steps, random, onResearchComplete);
        var resolved = new ArrayList<>();
        for (var rl : sources) {
            var block = ForgeRegistries.BLOCKS.containsKey(rl) ? ForgeRegistries.BLOCKS.getValue(rl) : null;
            var entity = ForgeRegistries.ENTITY_TYPES.containsKey(rl) ? ForgeRegistries.ENTITY_TYPES.getValue(rl) : null;
            if (block != null) resolved.add(block);
            else if (entity != null) resolved.add(entity);
            else throw new IllegalStateException("research '" + id + "': '" + rl + "' is neither a block nor an entity type");
        }
        Researches.register(research, resolved.toArray());
    }

    /** {@code EidolonUnchained.tasks}: research task builders. */
    public static final class Tasks {
        public static final Tasks INSTANCE = new Tasks();
        private static final Conditions C = Conditions.INSTANCE;

        private Tasks() {
        }

        @Info("Hand in items at the table: item id and count")
        public ScriptTask items(String itemId, int count) {
            var rl = Ids.of(itemId, "item");
            if (!ForgeRegistries.ITEMS.containsKey(rl)) throw new IllegalArgumentException("Eidolon Unchained: unknown item '" + itemId + "'");
            return ScriptTask.items(new ItemStack(ForgeRegistries.ITEMS.getValue(rl), count));
        }

        @Info("Pay experience levels at the table")
        public ScriptTask xp(int levels) {
            return ScriptTask.xp(levels);
        }

        @Info("Slay this many of an entity (id or '#tag')")
        public ScriptTask kill(String entityOrTag, int count) {
            return ScriptTask.on("kill", null, entityOrTag).when(C.entity(entityOrTag)).count(count);
        }

        @Info("Enter a biome (id or '#tag')")
        public ScriptTask biome(String biomeOrTag) {
            return ScriptTask.on("biome", null, biomeOrTag).when(C.biome(biomeOrTag));
        }

        @Info("Enter a structure (id or '#tag')")
        public ScriptTask structure(String structureOrTag) {
            return ScriptTask.on("structure", null, structureOrTag).when(C.structure(structureOrTag));
        }

        @Info("Enter a dimension")
        public ScriptTask dimension(String dimensionId) {
            return ScriptTask.on("dimension", Ids.of(dimensionId, "dimension"), dimensionId);
        }

        @Info("Perform a ritual this many times")
        public ScriptTask ritual(String ritualId, int count) {
            return ScriptTask.on("ritual", Ids.of(ritualId, "ritual"), ritualId).count(count);
        }

        @Info("Cast a chant this many times")
        public ScriptTask chant(String chantId, int count) {
            return ScriptTask.on("chant", Ids.of(chantId, "chant"), chantId).count(count);
        }

        @Info("Craft an item (id or '#tag') this many times")
        public ScriptTask craft(String itemOrTag, int count) {
            return ScriptTask.on("craft", null, itemOrTag).when(C.item(itemOrTag)).count(count);
        }

        @Info("Any discovery trigger (kill, biome, structure, dimension, pickup, craft, equip, ritual, tame, enthrall, chant, research, fact, sign, rune, stage …); narrow with .when(...) and .count(n)")
        public ScriptTask on(String kind) {
            return ScriptTask.on(kind, null, "");
        }
    }
}
