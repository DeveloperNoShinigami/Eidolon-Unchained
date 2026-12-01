package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.EUApi;
import com.bluelotuscoding.eidolonunchained.api.ResearchBuilder;
import com.bluelotuscoding.eidolonunchained.api.codex.CodexApi;
import com.bluelotuscoding.eidolonunchained.api.codex.CodexDecls;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discoveries;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.thrall.Thralls;
import com.bluelotuscoding.eidolonunchained.mixin.AltarEntriesAccessor;
import com.bluelotuscoding.eidolonunchained.research.ResearchEvents;
import elucent.eidolon.api.altar.AltarKeys;
import elucent.eidolon.api.research.ResearchTask;
import elucent.eidolon.api.ritual.HealthRequirement;
import elucent.eidolon.api.ritual.IncenseRitual;
import elucent.eidolon.api.ritual.Ritual;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import com.bluelotuscoding.eidolonunchained.api.AvatarParticles;
import com.bluelotuscoding.eidolonunchained.api.EURegistry;
import com.bluelotuscoding.eidolonunchained.api.EidolonApiValidation;
import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.IncenseBuilder;
import com.bluelotuscoding.eidolonunchained.api.RitualBuilder;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.research.ScriptTask;
import com.bluelotuscoding.eidolonunchained.research.ScriptedResearch;
import com.google.gson.JsonObject;
import elucent.eidolon.api.altar.AltarInfo;
import elucent.eidolon.common.tile.BrazierTileEntity;
import elucent.eidolon.common.tile.CenserTileEntity;
import elucent.eidolon.common.tile.HandTileEntity;
import elucent.eidolon.common.tile.ResearchTableTileEntity;
import elucent.eidolon.gui.ResearchTableContainer;
import elucent.eidolon.recipe.CommandRitualRecipe;
import elucent.eidolon.recipe.DyeRecipe;
import elucent.eidolon.recipe.GenericRitualRecipe;
import elucent.eidolon.recipe.LocationRitualRecipe;
import elucent.eidolon.recipe.RitualRecipe;
import elucent.eidolon.recipe.SummonRitualRecipe;
import elucent.eidolon.registries.AltarEntries;
import elucent.eidolon.registries.EidolonRecipes;
import elucent.eidolon.registries.IncenseRegistry;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.RitualRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.told;

/**
 * In-game proofs of the content builders over the example pack: scripted recipe types in the recipe manager, scripted
 * rituals run through a real brazier (requirements, refusals, refunds, patron rites, the completion mixin), altar
 * entries, incense, the research table hand-ins of a scripted task set, avatar particle declarations and the API
 * validation report. Brazier and censer tests reach 8 blocks around them, so each runs in its own batch (batches run
 * one after another) with the brazier in the middle of its area. Block entities are ticked by hand, so a whole ritual
 * runs inside one test tick.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class ContentGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation RITES = rl("eu_examples:necromantic_rites");
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation STORM = rl("eu_examples:storm_rite");
    private static final ResourceLocation PACT = rl("eu_examples:pact_of_the_grave");
    private static final ResourceLocation RENUNCIATION = rl("eu_examples:renunciation");
    private static final ResourceLocation FIRST_RITUAL = rl("eu_examples:guide_first_ritual");
    private static final BlockPos BRAZIER = new BlockPos(4, 1, 4);
    private static final List<BlockPos> HANDS = List.of(new BlockPos(2, 1, 4), new BlockPos(6, 1, 4), new BlockPos(4, 1, 2), new BlockPos(2, 1, 2));
    private static final BlockPos ASIDE = new BlockPos(6, 1, 7);   // out of reach of the storm rite's lightning (3 blocks)
    private static final int RITUAL_TICKS = 80 + 40 * 7 + 20;       // finding, up to 6 steps + start, margin

    public ContentGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("", "registry.declarations_registered", ContentGameTests::declarationsRegistered));
        t.add(test("", "registry.api_validation_ok", ContentGameTests::apiValidation));
        t.add(test("", "recipes.eidolon_types", ContentGameTests::recipes));
        t.add(test("", "recipes.ritual_brazier", ContentGameTests::ritualRecipes));
        t.add(test("", "altar.entries", ContentGameTests::altarEntries));
        t.add(test("", "avatar.particle_emitters", ContentGameTests::avatarParticles));
        t.add(test("", "research.random_mix", ContentGameTests::researchRandomMix));
        t.add(test("_table", "research.table_hand_ins", ContentGameTests::researchTable));
        t.add(test("_incense", "incense.censer_burns", ContentGameTests::incense));
        t.add(test("_storm", "ritual.storm_rite_runs", ContentGameTests::stormRite));
        t.add(test("_patron", "ritual.patron_grant_and_revoke", ContentGameTests::patronGrantAndRevoke));
        t.add(test("_refusal", "ritual.refusal_refunds_reagent", ContentGameTests::refusalRefunds));
        t.add(test("_start_refusal", "ritual.start_refusal_not_completed", ContentGameTests::startRefusal));
        // every option of the builders, over probe declarations made in the tests (ids 'eu_probe:...', see "probe plumbing")
        t.add(test("", "registry.eu_registry_rules", ContentGameTests::registryRules));
        t.add(test("", "registry.validation_surfaces", ContentGameTests::validationSurfaces));
        t.add(test("", "ritual.builder_validation", ContentGameTests::ritualBuilderValidation));
        t.add(test("", "ritual.builder_options", ContentGameTests::ritualBuilderOptions));
        t.add(test("_r_requires", "ritual.requires_condition", ContentGameTests::ritualRequires));
        t.add(test("_r_noperf", "ritual.no_performer_refusal", ContentGameTests::ritualNoPerformer));
        t.add(test("_r_matrix", "ritual.patron_matrix", ContentGameTests::ritualPatronMatrix));
        t.add(test("_r_health", "ritual.require_health", ContentGameTests::ritualRequireHealth));
        t.add(test("_r_goblet", "ritual.require_goblet_and_condition", ContentGameTests::ritualGoblet));
        t.add(test("", "ritual.summons_builder_options", ContentGameTests::ritualSummonsOptions));
        t.add(test("_r_summon_a", "ritual.summons_example_rite_runs", ContentGameTests::summonRiteRuns));
        t.add(test("_r_summon_b", "ritual.summons_refused_below_threshold", ContentGameTests::summonRiteRefused));
        t.add(test("_thrall", "thrall.enthrall_core", ContentGameTests::enthrallCore));
        t.add(test("", "altar.entry_kinds_and_errors", ContentGameTests::altarEntryKinds));
        t.add(test("", "avatar.emit_options_and_defaults", ContentGameTests::avatarEmitOptions));
        t.add(test("", "avatar.reset_clears", ContentGameTests::avatarReset));
        t.add(test("", "research.builder_validation", ContentGameTests::researchBuilderValidation));
        t.add(test("", "research.builder_registration", ContentGameTests::researchBuilderRegistration));
        t.add(test("", "research.task_labels_icons", ContentGameTests::researchTaskLabelsIcons));
        t.add(test("_found", "research.found_by_options", ContentGameTests::researchFoundByOptions));
        t.add(test("_tracked", "research.tracked_tasks", ContentGameTests::researchTrackedTasks));
        t.add(test("_table2", "research.table_tracked_set", ContentGameTests::researchTableTrackedSet));
        t.add(test("_learned", "research.learned_hook_options", ContentGameTests::researchLearnedHook));
        t.add(test("_inc_a", "incense.options_effects_range_burnout", ContentGameTests::incenseOptions));
        t.add(test("_inc_b", "incense.ontick_error_isolated", ContentGameTests::incenseTickError));
        t.add(test("", "incense.builder_defaults_and_validation", ContentGameTests::incenseBuilderChecks));
        t.add(test("", "codex.chapter_declarations", ContentGameTests::codexChapters));
        t.add(test("", "codex.entity_page_options", ContentGameTests::codexEntityOptions));
        t.add(test("", "codex.category_declarations", ContentGameTests::codexCategories));
        t.add(test("", "codex.example_declarations", ContentGameTests::codexExamples));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_content" + batch, EidolonUnchained.MOD_ID + ".content." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- registration ----

    private static void declarationsRegistered(GameTestHelper h) {
        for (var stage : List.of(EURegistry.Stage.RITUALS, EURegistry.Stage.ALTAR_ENTRIES, EURegistry.Stage.INCENSE)) {
            int declared = EURegistry.declared(stage).size();
            check(h, declared > 0, stage + ": the example pack declares some");
            check(h, EURegistry.registeredCount(stage) == declared, stage + ": every declaration registered (" + EURegistry.registeredCount(stage) + "/" + declared + ")");
        }
        for (var id : EURegistry.declared(EURegistry.Stage.RITUALS))
            check(h, RitualRegistry.find(id) instanceof RitualBuilder.ScriptedRitual, "ritual " + id + " is a scripted ritual in Eidolon's registry");
        var storm = RitualRegistry.find(STORM);
        check(h, storm.getColor() == Ids.rgb(111, 199, 255), "storm rite colour, got " + Integer.toHexString(storm.getColor()));
        check(h, rl("eu_examples:particle/storm_rite").equals(storm.getSymbol()), "storm rite symbol, got " + storm.getSymbol());
        check(h, rl("eidolon:particle/purify_ritual").equals(RitualRegistry.find(RENUNCIATION).getSymbol()), "renunciation symbol");
        h.succeed();
    }

    private static void apiValidation(GameTestHelper h) {
        EidolonApiValidation.run();
        var report = EidolonApiValidation.report();
        check(h, report.contains("surfaces ok"), "validation ran: " + report);
        check(h, !report.contains("MISSING") && !report.contains("CHANGED"), "every wrapped Eidolon surface exists: " + report);
        h.succeed();
    }

    // ---- recipes ----

    private static void recipes(GameTestHelper h) {
        var level = h.getLevel();
        var rm = level.getRecipeManager();
        var access = level.registryAccess();

        var crucible = rm.getAllRecipesFor(EidolonRecipes.CRUCIBLE_TYPE.get()).stream()
                .filter(r -> scripted(r.getId()) && r.getResult().is(Registry.DEATH_ESSENCE.get())).findFirst().orElse(null);
        check(h, crucible != null, "the scripted crucible recipe for death essence is loaded");
        check(h, crucible.getResult().getCount() == 2, "crucible makes 2 death essence");
        var steps = crucible.getSteps();
        check(h, steps.size() == 2, "crucible has 2 steps, got " + steps.size());
        check(h, steps.get(0).stirs == 0 && steps.get(0).matches.size() == 2
                && steps.get(0).matches.get(0).test(new ItemStack(Items.ROTTEN_FLESH)) && steps.get(0).matches.get(1).test(new ItemStack(Items.BONE_MEAL)), "crucible step 1: flesh + bone meal, no stirs");
        check(h, steps.get(1).stirs == 2 && steps.get(1).matches.size() == 1 && steps.get(1).matches.get(0).test(new ItemStack(Registry.SOUL_SHARD.get())), "crucible step 2: a soul shard, 2 stirs");

        var worktable = rm.getAllRecipesFor(EidolonRecipes.WORKTABLE_TYPE.get()).stream()
                .filter(r -> scripted(r.getId()) && r.getResult().is(Registry.UNHOLY_SYMBOL.get())).findFirst().orElse(null);
        check(h, worktable != null, "the scripted worktable recipe for the unholy symbol is loaded");
        var core = worktable.getCore();
        var outer = worktable.getOuter();
        check(h, core[0].isEmpty() && core[1].test(new ItemStack(Items.STICK)) && core[4].test(new ItemStack(Items.BONE)) && core[8].isEmpty(), "worktable 3x3 pattern ' s ', 'sbs', ' s '");
        check(h, outer[0].test(new ItemStack(Registry.DEATH_ESSENCE.get())) && outer[1].isEmpty() && outer[2].isEmpty() && outer[3].test(new ItemStack(Registry.DEATH_ESSENCE.get())), "worktable reagents 'd  d'");

        var foraging = rm.getAllRecipesFor(EidolonRecipes.FORAGING_TYPE.get()).stream()
                .filter(r -> scripted(r.getId()) && r.result.is(item("eidolon:avennian_sprig"))).findFirst().orElse(null);
        check(h, foraging != null && foraging.block.test(new ItemStack(Items.FERN)), "athame foraging: fern -> avennian sprig");

        var boots = item("eidolon:warlock_boots");
        var dye = rm.getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(r -> r instanceof DyeRecipe && scripted(r.getId()) && r.getResultItem(access).is(boots)).findFirst().orElse(null);
        check(h, dye != null, "the scripted dye recipe for warlock boots is a crafting recipe");
        var ing = dye.getIngredients();
        check(h, ing.size() == 2 && ing.get(0).test(new ItemStack(Items.RED_DYE)) && ing.get(1).test(new ItemStack(boots)), "dye ingredients: any dye + the boots");

        var crafting = rm.getAllRecipesFor(EidolonRecipes.CRAFTING_RITUAL_TYPE.get()).stream()
                .filter(r -> scripted(r.getId()) && r.result.is(Items.COPPER_INGOT)).findFirst().orElse(null);
        check(h, crafting != null && crafting.result.getCount() == 4 && crafting.reagent.test(new ItemStack(Items.RAW_COPPER_BLOCK))
                && crafting.pedestalItems.size() == 2 && crafting.focusItems.isEmpty(), "crafting ritual: raw copper block + 2 coal -> 4 copper");

        var summon = recipe(h, "minecraft:summon_skeleton");
        check(h, summon instanceof SummonRitualRecipe, "summoning ritual recipe id minecraft:summon_skeleton, got " + summon);
        var sj = json((RitualRecipe) summon);
        check(h, sj.getAsJsonObject("output").get("entity").getAsString().equals("minecraft:skeleton")
                && sj.getAsJsonObject("output").get("count").getAsInt() == 2, "summons 2 skeletons: " + sj);
        check(h, sj.get("healthRequirement").getAsFloat() == 4f, ".healthRequirement(4) reached the recipe: " + sj);
        check(h, ((RitualRecipe) summon).pedestalItems.size() == 4 && ((RitualRecipe) summon).reagent.test(new ItemStack(Items.CHARCOAL)), "summoning: charcoal + 4 pedestal items");

        var command = recipe(h, "eu_examples:clear_skies_rite");
        check(h, command instanceof CommandRitualRecipe, "command ritual recipe with its .id(), got " + command);
        var cj = json((RitualRecipe) command);
        var cmds = cj.getAsJsonArray("commands");
        check(h, cmds.size() == 2 && cmds.get(0).getAsString().equals("weather clear") && cmds.get(1).getAsString().equals("time set day"), "commands: " + cmds);
        check(h, cj.get("color").getAsInt() == 0xFFD040 && cj.get("symbol").getAsString().equals("eidolon:particle/harmony_sign"), "command ritual colour and .symbol(): " + cj);

        var location = recipe(h, "minecraft:locate_village");
        check(h, location instanceof LocationRitualRecipe, "location ritual recipe id minecraft:locate_village, got " + location);
        check(h, json((RitualRecipe) location).getAsJsonObject("output").get("structure").getAsString().equals("minecraft:village")
                && ((RitualRecipe) location).pedestalItems.size() == 3, "locates #minecraft:village with 3 pedestal items");
        h.succeed();
    }

    private static void ritualRecipes(GameTestHelper h) {
        record Expect(String id, Item reagent, int pedestals, float health) {
        }
        for (var e : List.of(new Expect("eu_examples:storm_rite", Items.LIGHTNING_ROD, 4, 2), new Expect("eu_examples:renunciation", Items.FEATHER, 2, 0),
                new Expect("eu_examples:vow_of_light", Items.SUNFLOWER, 4, 0), new Expect("eu_examples:vow_of_night", Items.CRYING_OBSIDIAN, 4, 0),
                new Expect("eu_examples:pact_of_the_grave", Items.BONE_BLOCK, 4, 2))) {
            var r = recipe(h, e.id());
            check(h, r instanceof GenericRitualRecipe, "ritual_brazier recipe " + e.id() + " carries the ritual's id, got " + r);
            var rr = (GenericRitualRecipe) r;
            var j = json(rr);
            check(h, j.get("ritual").getAsString().equals(e.id()), e.id() + " names its ritual: " + j);
            check(h, rr.reagent.test(new ItemStack(e.reagent())) && rr.pedestalItems.size() == e.pedestals() && rr.focusItems.isEmpty(), e.id() + " reagent and pedestals: " + j);
            check(h, (j.has("healthRequirement") ? j.get("healthRequirement").getAsFloat() : 0f) == e.health(), e.id() + " health requirement: " + j);
            check(h, rr.getRitual() instanceof RitualBuilder.ScriptedRitual, e.id() + " reaches the scripted ritual");
        }
        h.succeed();
    }

    // ---- altar, avatar, research ----

    private static void altarEntries(GameTestHelper h) {
        var lantern = AltarEntries.find(Blocks.SOUL_LANTERN);
        check(h, lantern != null && lantern.getPower() == 2 && lantern.getCapacity() == 1, "soul lantern: power 2, capacity 1");
        var bone = AltarEntries.find(Blocks.BONE_BLOCK);
        check(h, bone != null && bone.getPower() == 0 && bone.getCapacity() == 1, "bone block: capacity 1");
        // a real altar: 4 stone altar blocks, an empty icon spot, then a soul lantern, a torch and a bone block on top
        for (int x = 2; x <= 5; x++) h.setBlock(new BlockPos(x, 1, 2), Registry.STONE_ALTAR.get());
        h.setBlock(new BlockPos(3, 2, 2), Blocks.SOUL_LANTERN);
        h.setBlock(new BlockPos(4, 2, 2), Blocks.TORCH);
        h.setBlock(new BlockPos(5, 2, 2), Blocks.BONE_BLOCK);
        var info = AltarInfo.getAltarInfo(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)));
        // per key the max counts: light = max(lantern 2, torch 1) power and capacity 1; skull = capacity 1. Summing would give power 3.
        check(h, info.getPower() == 2, "altar power 2 (soul lantern counts as light), got " + info.getPower());
        check(h, info.getCapacity() == 2, "altar capacity 2 (lantern light 1 + bone block skull 1), got " + info.getCapacity());
        h.succeed();
    }

    private static void avatarParticles(GameTestHelper h) {
        var light = AvatarParticles.BY_ENTITY.get(rl("eu_examples:light_avatar"));
        check(h, light != null && light.size() == 3, "the Light's avatar has 3 emitters, got " + (light == null ? 0 : light.size()));
        var ring = light.get(0);
        check(h, ring.where().equals("halo_ring") && ring.particle().equals("wisp"), "first emitter: halo_ring wisp, got " + ring.where() + " " + ring.particle());
        check(h, ring.rate() == 4 && ring.ring() == 22 && ring.drift() == 0.002, "rate, ring and drift read from the script: " + ring);
        check(h, ring.color()[0] == 1f && Math.abs(ring.color()[2] - 220 / 255f) < 1e-6 && Math.abs(ring.color2()[2] - 117 / 255f) < 1e-6, "colours read from JS arrays");
        check(h, ring.velocity()[0] == 0 && ring.velocity()[1] == 0 && ring.velocity()[2] == 0, "velocity [0, 0, 0] (default would be [0, 0.01, 0])");
        var sigil = light.get(2);
        check(h, sigil.ring() == 0 && sigil.life() == 16 && sigil.velocity()[1] == 0.004, "halo_sigil: no ring, life 16, rising");
        var dark = AvatarParticles.BY_ENTITY.get(rl("eu_examples:dark_avatar"));
        check(h, dark != null && dark.size() == 3, "the Dark's avatar has 3 emitters");
        check(h, !AvatarParticles.BY_ENTITY.containsKey(rl("eu_examples:apostle_of_the_soul_deity_avatar")), "no emitters for an avatar no script names");
        h.succeed();
    }

    /** {@code .random(true)}: two of Eidolon's random tasks, then the scripted set, the same on every call (slot offsets depend on it). */
    private static void researchRandomMix(GameTestHelper h) {
        var research = new ScriptedResearch(rl("eidolonunchained:gametest_mix"), 2,
                Map.of(1, List.of(ScriptTask.items(new ItemStack(Items.BONE, 2)))), true, null);
        var a = research.getTasks(12345, 0);
        var b = research.getTasks(12345, 0);
        check(h, a.size() == 3, "random(true): 3 tasks, got " + a.size());
        check(h, a.get(2).getSlotCount() == 1, "the scripted set comes last with its one item slot");
        check(h, a.get(0).getClass() == b.get(0).getClass() && a.get(1).getClass() == b.get(1).getClass()
                && a.get(0).getSlotCount() == b.get(0).getSlotCount() && a.get(1).getSlotCount() == b.get(1).getSlotCount(), "the random part is the same on every call");
        check(h, research.getTasks(12345, 1).size() == 3, "a step with no scripted set keeps Eidolon's 3 random tasks");
        h.succeed();
    }

    /** Eidolon's research table with the Necromantic Rites notes: TaskSet.isComplete / onComplete through trySubmitGoal. */
    private static void researchTable(GameTestHelper h) {
        var p = player(h);
        ResearchTableContainer menu = null;
        try {
            var at = new BlockPos(4, 1, 2);
            h.setBlock(at, Registry.RESEARCH_TABLE.get());
            var table = (ResearchTableTileEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
            var notes = new ItemStack(Registry.RESEARCH_NOTES.get());
            notes.getOrCreateTag().putString("research", RITES.toString());
            notes.getOrCreateTag().putInt("stepsDone", 0);
            setProgress(notes, 0, 2);
            table.setItem(0, notes);
            menu = new ResearchTableContainer(0, p.getInventory(), table, table.dataAccess);
            check(h, menu.slots.size() == 39, "step 1 adds one hand-in slot (8 bones), got " + (menu.slots.size() - 38));

            menu.getSlot(38).set(new ItemStack(Items.BONE, 8));
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 0 && menu.getSlot(38).getItem().getCount() == 8, "2/3 zombies: the card can't be submitted, bones kept");

            setProgress(table.getItem(0), 0, 3);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 200, "3/3 zombies + 8 bones: submitted, the table starts its countdown");
            check(h, menu.slots.size() == 38, "the hand-in slot is gone");
            check(h, h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(at)).inflate(3), e -> e.getItem().is(Items.BONE)).isEmpty(), "the bones were used up, not dropped");
            for (int i = 0; i < 200; i++) table.tick();
            check(h, table.getItem(0).getTag().getInt("stepsDone") == 1, "step 1 done");

            setProgress(table.getItem(0), 1, 5);
            p.giveExperienceLevels(2);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 0 && p.experienceLevel == 2, "5/5 undead but 2 of 3 levels: not submitted, levels kept");
            p.giveExperienceLevels(1);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 200 && p.experienceLevel == 0, "with 3 levels: submitted and the 3 levels paid, left " + p.experienceLevel);
            for (int i = 0; i < 200; i++) table.tick();
            check(h, table.getItem(0).getTag().getInt("stepsDone") == 2, "step 2 done");

            table.setItem(1, new ItemStack(Registry.ARCANE_SEAL.get()));
            menu.tryStamp(p);
            check(h, table.getItem(0).is(Registry.COMPLETED_RESEARCH.get()), "both stars done: the seal makes the completed research");
            h.succeed();
        } finally {
            if (menu != null) menu.removed(p);
            leave(p);
        }
    }

    // ---- incense ----

    private static void incense(GameTestHelper h) {
        var p = player(h);
        try {
            var grave = item("eu_examples:grave_incense");
            check(h, IncenseRegistry.getIncenseRitual(grave) instanceof IncenseBuilder.ScriptedIncense, "grave incense is a scripted incense");
            var at = h.absolutePos(new BlockPos(4, 1, 2));
            h.getLevel().setBlockAndUpdate(at, Registry.CENSER.get().defaultBlockState());
            var censer = (CenserTileEntity) h.getLevel().getBlockEntity(at);
            use(censer, p, at, new ItemStack(grave));
            check(h, p.getMainHandItem().isEmpty(), "the censer took the incense");
            use(censer, p, at, new ItemStack(Items.FLINT_AND_STEEL));
            check(h, censer.incense() instanceof IncenseBuilder.ScriptedIncense, "lit with the scripted incense");
            var red = censer.incense().getRed();
            check(h, Math.abs(red - 90 / 255f) < 1e-6, ".color(90, 200, 220) is the flame colour, red " + red);
            for (int i = 0; i < 20; i++) censer.tick();
            var slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            var sight = p.getEffect(MobEffects.NIGHT_VISION);
            check(h, slow != null && slow.getAmplifier() == 1, "a player 2 blocks away got Slowness II");
            check(h, sight != null && sight.getAmplifier() == 0 && sight.getDuration() <= 20 * 15, "and Night Vision for 15 s, got " + sight);
            var tag = censer.saveWithoutMetadata();
            check(h, tag.contains("incenseContext"), "a burning censer saves its incense");
            tag.getCompound("incenseContext").putString("incenseRegistryName", "eu_examples:removed_incense");
            censer.load(tag);   // Eidolon alone throws here (no null check); the mixin drops the unknown incense
            check(h, !tag.contains("incenseContext"), "a censer saved with a removed incense loads without it");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- rituals (one brazier per batch) ----

    private static void stormRite(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        try {
            aside(h, p);
            var apostle = rl("eu_examples:apostle_of_the_soul_deity");
            Patrons.pledge(p, apostle);   // storm_rite_favor's reward: +5 with the Apostle (locked unless pledged)
            double repBefore = EUGameTests.reputation(p, apostle);
            var b = brazier(h, new ItemStack(Items.LIGHTNING_ROD));
            var copper = new ItemStack(Items.COPPER_INGOT);
            hands(h, p, copper, copper, copper, copper);
            tick(b, 80);
            check(h, b.getStack().isEmpty() && STORM.toString().equals(saved(b).getString("ritual")), "the recipe matched: reagent burned, storm rite chosen, got '" + saved(b).getString("ritual") + "'");
            tick(b, RITUAL_TICKS);
            check(h, !saved(b).getBoolean("burning"), "the ritual finished");
            for (var pos : HANDS) check(h, hand(h, pos).provide().isEmpty(), "pedestal " + pos + " gave its copper");
            check(h, level.getLevelData().isThundering(), ".onComplete ran: weather thunder");
            check(h, !level.getEntitiesOfClass(LightningBolt.class, new AABB(h.absolutePos(BRAZIER)).inflate(3)).isEmpty(), ".onComplete ran: lightning over the brazier");
            check(h, Discovery.hasDiscovered(p, FIRST_RITUAL), "the brazier mixin reported the completion (on('ritual') discovery fired)");
            // storm_rite_favor is repeatable, so it is not recorded as found: its reward shows it fired
            double repAfter = EUGameTests.reputation(p, apostle);
            check(h, repAfter >= repBefore + 5 - 1e-6, "the id-filtered on('ritual', storm_rite) discovery fired: Apostle reputation " + repBefore + " -> " + repAfter);
            h.succeed();
        } finally {
            level.setWeatherParameters(6000, 0, false, false);
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    private static void patronGrantAndRevoke(GameTestHelper h) {
        var p = player(h);
        try {
            aside(h, p);
            check(h, Patrons.pledges(p).isEmpty(), "a fresh player follows no god");
            var b = brazier(h, new ItemStack(Items.BONE_BLOCK));
            var bone = new ItemStack(Items.BONE);
            var shard = new ItemStack(Registry.SOUL_SHARD.get());
            hands(h, p, bone, bone, shard, shard);
            tick(b, 80 + RITUAL_TICKS);
            check(h, !saved(b).getBoolean("burning"), "the Pact of the Grave finished");
            check(h, APOSTLE.equals(Patrons.majorPatron(p)), "the pact made the Apostle the performer's patron, got " + Patrons.pledges(p));

            var paper = new ItemStack(Items.PAPER);
            hands(h, p, paper, paper);
            b.setItem(0, new ItemStack(Items.FEATHER));
            b.startBurning();
            tick(b, 80 + RITUAL_TICKS);
            check(h, !saved(b).getBoolean("burning"), "the Renunciation finished");
            check(h, Patrons.pledges(p).isEmpty(), "the Renunciation ended every pledge, left " + Patrons.pledges(p));
            check(h, hand(h, HANDS.get(0)).provide().isEmpty() && hand(h, HANDS.get(1)).provide().isEmpty(), "its paper was used");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Renouncing with no god: refused at the first setup step, pedestals untouched, reagent given back, nothing completed. */
    private static void refusalRefunds(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(BRAZIER);
        try {
            aside(h, p);
            var b = brazier(h, new ItemStack(Items.FEATHER));
            var paper = new ItemStack(Items.PAPER);
            hands(h, p, paper, paper);
            told(p);
            tick(b, 80);
            check(h, b.getStack().isEmpty() && RENUNCIATION.toString().equals(saved(b).getString("ritual")), "the Renunciation recipe matched and burned the feather");
            tick(b, 60);
            check(h, !saved(b).getBoolean("burning"), "refused: the brazier went out");
            check(h, hand(h, HANDS.get(0)).provide().is(Items.PAPER) && hand(h, HANDS.get(1)).provide().is(Items.PAPER), "the pedestals kept their paper");
            var refund = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2), e -> e.getItem().is(Items.FEATHER));
            check(h, refund.size() == 1, "the feather came back over the brazier, found " + refund.size());
            check(h, told(p).stream().anyMatch(l -> l.contains("You follow no god") || l.contains("eidolonunchained.ritual.no_patron")), "the performer was told why");
            check(h, !RitualBuilder.ScriptedRitual.consumeRefusal(level, at), "a setup refusal leaves no start-refusal mark");
            check(h, !Discovery.hasDiscovered(p, FIRST_RITUAL), "a refused ritual is not a completed one");
            h.succeed();
        } finally {
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4))) e.discard();
            for (var pos : HANDS) {
                var be = level.getBlockEntity(h.absolutePos(pos));
                if (be instanceof HandTileEntity hand) hand.take();
            }
            leave(p);
        }
    }

    /** The performer pledges while the pact sets up: start() refuses, complete() runs, and the mixin does not report it. */
    private static void startRefusal(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        try {
            aside(h, p);
            var b = brazier(h, new ItemStack(Items.BONE_BLOCK));
            var bone = new ItemStack(Items.BONE);
            var shard = new ItemStack(Registry.SOUL_SHARD.get());
            hands(h, p, bone, bone, shard, shard);
            tick(b, 80 + 50);
            check(h, saved(b).getBoolean("burning") && saved(b).getInt("step") == 1, "the pact passed its first step, step " + saved(b).getInt("step"));
            check(h, Patrons.pledge(p, APOSTLE) == null, "pledged to the Apostle mid-ritual");
            told(p);
            tick(b, RITUAL_TICKS);
            check(h, !saved(b).getBoolean("burning"), "the ritual ended");
            check(h, Patrons.pledges(p).equals(List.of(APOSTLE)), "still one pledge, got " + Patrons.pledges(p));
            check(h, told(p).stream().anyMatch(l -> l.contains("You already follow") || l.contains("eidolonunchained.ritual.already_follower")), "the performer was told why");
            check(h, !RitualBuilder.ScriptedRitual.consumeRefusal(level, h.absolutePos(BRAZIER)), "the brazier mixin consumed the refusal mark at complete()");
            check(h, !Discovery.hasDiscovered(p, FIRST_RITUAL), "a refused start is not reported as a completed ritual");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ================= every option of the content builders =================
    //
    // Startup declarations are closed once the game has set up, so these tests declare "probe" content the way the startup
    // replay does: the builder is made with EURegistry's closed flag lifted for that one synchronous call, its private
    // register step runs (the same code the replay runs), and the probe's declaration is dropped again so the example
    // pack's declared/registered counts stay true. Probe ids are 'eu_probe:...'; Eidolon has no unregister, so probe
    // rituals, researches, incenses and altar entries stay in its maps for the run (altar entries are removed again).

    private static final ResearchBuilder.Tasks T = ResearchBuilder.Tasks.INSTANCE;
    private static final Conditions C = Conditions.INSTANCE;
    private static final RitualBuilder.RitualHook NOOP = (l, p) -> {
    };
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation LIGHT = rl("eidolon:light");

    // ---- probe plumbing ----

    /** Runs a declaring call while EURegistry accepts declarations (never across a tick: nothing else may see the flag). */
    private static <X> X open(Supplier<X> declare) {
        try {
            var f = EURegistry.class.getDeclaredField("registered");
            f.setAccessible(true);
            boolean was = f.getBoolean(null);
            f.setBoolean(null, false);
            try {
                return declare.get();
            } finally {
                f.setBoolean(null, was);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void undeclare(EURegistry.Stage stage, String id) {
        try {
            var f = EURegistry.class.getDeclaredField("DECLARATIONS");
            f.setAccessible(true);
            ((Map<?, ?>) ((Map<?, ?>) f.get(null)).get(stage)).remove(rl(id));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The builder's register step as the startup replay runs it: null when it registered, else the error message. The declaration is always dropped. */
    private static String register(Object builder, EURegistry.Stage stage, String id) {
        try {
            Method m = builder.getClass().getDeclaredMethod("register", ResourceLocation.class);
            m.setAccessible(true);
            m.invoke(builder, rl(id));
            return null;
        } catch (InvocationTargetException e) {
            return String.valueOf(e.getCause() == null ? e : e.getCause().getMessage());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            undeclare(stage, id);
        }
    }

    private static Throwable thrown(Runnable r) {
        try {
            r.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }

    private static boolean has(String text, String part) {
        return text != null && text.contains(part);
    }

    private static Map<String, Object> opts(Object... keyValues) {
        var m = new HashMap<String, Object>();
        for (int i = 0; i < keyValues.length; i += 2) m.put((String) keyValues[i], keyValues[i + 1]);
        return m;
    }

    /** Drops every startup discovery of a namespace (research foundBy/discoveredBy declare permanent ones). */
    private static void purgeDiscoveries(String namespace) {
        try {
            var f = Discoveries.class.getDeclaredField("STARTUP");
            f.setAccessible(true);
            ((Map<?, ?>) f.get(null)).keySet().removeIf(k -> k instanceof ResourceLocation r && r.getNamespace().equals(namespace));
            var rebuild = Discoveries.class.getDeclaredMethod("rebuild");
            rebuild.setAccessible(true);
            rebuild.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RitualBuilder ritual(String id) {
        return open(() -> EUApi.ritual(id));
    }

    /** A builder only to call setters on: its declaration is dropped at once. */
    private static RitualBuilder scratchRitual(String id) {
        var b = ritual(id);
        undeclare(EURegistry.Stage.RITUALS, id);
        return b;
    }

    private static RitualBuilder.ScriptedRitual regRitual(GameTestHelper h, RitualBuilder b, String id) {
        var err = register(b, EURegistry.Stage.RITUALS, id);
        check(h, err == null, "ritual " + id + " registers: " + err);
        var r = RitualRegistry.find(rl(id));
        check(h, r instanceof RitualBuilder.ScriptedRitual, "ritual " + id + " is in Eidolon's registry as a scripted ritual, got " + r);
        return (RitualBuilder.ScriptedRitual) r;
    }

    private static ResearchBuilder research(String id) {
        return open(() -> EUApi.research(id));
    }

    private static ScriptedResearch regResearch(GameTestHelper h, ResearchBuilder b, String id) {
        var err = register(b, EURegistry.Stage.RESEARCH, id);
        check(h, err == null, "research " + id + " registers: " + err);
        var r = Researches.find(rl(id));
        check(h, r instanceof ScriptedResearch, "research " + id + " is a scripted research, got " + r);
        return (ScriptedResearch) r;
    }

    private static ItemStack probeNotes(ServerPlayer p, String research, int stepsDone) {
        var stack = new ItemStack(Registry.RESEARCH_NOTES.get());
        stack.getOrCreateTag().putString("research", research);
        stack.getOrCreateTag().putInt("stepsDone", stepsDone);
        p.getInventory().add(stack);   // add() stores a copy: hand back the stack the inventory really holds
        for (var s : p.getInventory().items)
            if (s.is(Registry.RESEARCH_NOTES.get()) && s.getTag() != null && research.equals(s.getTag().getString("research")) && s.getTag().getInt("stepsDone") == stepsDone) return s;
        throw new IllegalStateException("notes not in the inventory");
    }

    private static int notesOf(ServerPlayer p, String research) {
        int n = 0;
        for (var s : p.getInventory().items)
            if (s.is(Registry.RESEARCH_NOTES.get()) && s.getTag() != null && research.equals(s.getTag().getString("research"))) n += s.getCount();
        return n;
    }

    private static void killEvent(ServerPlayer p, EntityType<? extends LivingEntity> type) {
        LivingEntity victim = type.create(p.level());
        var id = ForgeRegistries.ENTITY_TYPES.getKey(type);
        var ctx = new EventContext("kill").player(p).entity(victim).at(p.level(), p.blockPosition()).id(id).with("kill", id);
        Discoveries.handle(ctx);
        ResearchEvents.track(ctx);
    }

    // ---- registry, validation ----

    private static void registryRules(GameTestHelper h) {
        check(h, EURegistry.isRegistered(), "the replay has run");
        // declaring is closed after registration, for every builder, with the restart hint, and nothing is recorded
        record Late(String what, Supplier<Object> make, EURegistry.Stage stage, String id) {
        }
        for (var late : List.of(
                new Late("ritual", () -> EUApi.ritual("eu_probe:late_ritual"), EURegistry.Stage.RITUALS, "eu_probe:late_ritual"),
                new Late("research", () -> EUApi.research("eu_probe:late_research"), EURegistry.Stage.RESEARCH, "eu_probe:late_research"),
                new Late("altar entry", () -> EUApi.altarEntry("minecraft:stone"), EURegistry.Stage.ALTAR_ENTRIES, "minecraft:stone"),
                new Late("incense", () -> EUApi.incense("eu_probe:late_incense"), EURegistry.Stage.INCENSE, "eu_probe:late_incense"))) {
            var t = thrown(() -> late.make().get());
            check(h, t instanceof IllegalStateException && has(t.getMessage(), "declared after registration") && has(t.getMessage(), "restart"),
                    "a late " + late.what() + " declaration is refused with the restart hint, got " + t);
            check(h, !EURegistry.isDeclared(late.stage(), rl(late.id())), "the refused " + late.what() + " left no declaration");
        }
        // a duplicate id within a stage: the later declaration wins, once
        var hits = new AtomicInteger();
        var id = "eu_probe:dup_decl";
        open(() -> {
            EURegistry.declare(EURegistry.Stage.INCENSE, rl(id), "probe", x -> hits.set(1));
            EURegistry.declare(EURegistry.Stage.INCENSE, rl(id), "probe", x -> hits.set(2));
            return null;
        });
        try {
            check(h, EURegistry.isDeclared(EURegistry.Stage.INCENSE, rl(id)), "isDeclared sees it");
            check(h, EURegistry.declared(EURegistry.Stage.INCENSE).stream().filter(rl(id)::equals).count() == 1, "declared() lists the duplicate once");
            var f = EURegistry.class.getDeclaredField("DECLARATIONS");
            f.setAccessible(true);
            var decl = (EURegistry.Declaration) ((Map<?, ?>) ((Map<?, ?>) f.get(null)).get(EURegistry.Stage.INCENSE)).get(rl(id));
            decl.register().accept(rl(id));
            check(h, hits.get() == 2, "the later declaration replaced the earlier one, ran " + hits.get());
            check(h, decl.label().equals("probe") && decl.id().equals(rl(id)), "the declaration records its label and id");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            undeclare(EURegistry.Stage.INCENSE, id);
        }
        // replay order: research before deities before rituals (they may name each), altar entries and incense last
        var s = EURegistry.Stage.values();
        check(h, EURegistry.Stage.SIGNS.ordinal() < EURegistry.Stage.RESEARCH.ordinal() && EURegistry.Stage.RESEARCH.ordinal() < EURegistry.Stage.DEITIES.ordinal()
                && EURegistry.Stage.DEITIES.ordinal() < EURegistry.Stage.RITUALS.ordinal() && EURegistry.Stage.RITUALS.ordinal() < EURegistry.Stage.SPELLS.ordinal(), "stage replay order");
        check(h, s[s.length - 2] == EURegistry.Stage.ALTAR_ENTRIES && s[s.length - 1] == EURegistry.Stage.INCENSE, "altar entries and incense replay last");
        // every stage replayed without a failed declaration
        for (var stage : s)
            check(h, EURegistry.registeredCount(stage) == EURegistry.declared(stage).size(), stage + ": every declaration registered (" + EURegistry.registeredCount(stage) + "/" + EURegistry.declared(stage).size() + ")");
        // the lookups scripts use
        check(h, EUApi.researches().contains(RITES.toString()), "EUApi.researches() lists the scripted research");
        check(h, EUApi.rituals().containsAll(List.of(STORM.toString(), RENUNCIATION.toString(), PACT.toString())), "EUApi.rituals() lists the declared rituals");
        // ids: a created thing must carry the pack's namespace; a bare path gets the mod's
        for (var bad : List.of("minecraft:x", "eidolon:x", "", "Bad Id!"))
            check(h, thrown(() -> Ids.newId(bad, "thing")) instanceof IllegalArgumentException, "Ids.newId('" + bad + "') is refused");
        check(h, Ids.of("bare", "thing").equals(rl("eidolonunchained:bare")), "a bare path gets the mod's namespace");
        check(h, Ids.rgb(0x112233) == 0xFF112233 && Ids.rgb(1, 2, 3) == 0xFF010203, "colours pack as opaque ARGB");
        check(h, thrown(() -> Ids.rgb(256, 0, 0)) instanceof IllegalArgumentException && thrown(() -> Ids.rgb(0, -1, 0)) instanceof IllegalArgumentException, "colour channels outside 0..255 are refused");
        h.succeed();
    }

    private static void validationSurfaces(GameTestHelper h) {
        EidolonApiValidation.run();
        var report = EidolonApiValidation.report();
        var surfaces = EidolonApiValidation.surfaces();
        check(h, surfaces.size() >= 30, "the validation list covers the wrapped surfaces, got " + surfaces.size());
        for (var s : List.of("elucent.eidolon.api.research.Research", "elucent.eidolon.api.research.ResearchTask", "elucent.eidolon.registries.RitualRegistry",
                "elucent.eidolon.api.ritual.Ritual", "elucent.eidolon.registries.IncenseRegistry", "elucent.eidolon.registries.AltarEntries", "elucent.eidolon.gui.ResearchTableContainer"))
            check(h, surfaces.contains(s), "the content surface " + s + " is validated");
        for (var s : surfaces) check(h, report.contains("ok       " + s), "surface " + s + " reported ok: " + report);
        int n = surfaces.size();
        check(h, report.contains("(" + n + "/" + n + " surfaces ok"), "all " + n + " surfaces counted ok: " + report.lines().findFirst().orElse(""));
        check(h, report.lines().count() == n + 1, "one report line per surface plus the header");
        check(h, report.contains("Eidolon "), "the report names the Eidolon version");
        check(h, EUConfig.VALIDATE_EIDOLON_API.getDefault() && EUConfig.VALIDATE_EIDOLON_API.get(), "validateEidolonApi is on by default, so the startup report exists");
        h.succeed();
    }

    // ---- rituals: builder ----

    private static void ritualBuilderValidation(GameTestHelper h) {
        for (var bad : List.of("minecraft:x", "eidolon:x"))
            check(h, thrown(() -> EUApi.ritual(bad)) instanceof IllegalArgumentException, "ritual('" + bad + "') must use the pack's namespace");
        var err = register(ritual("eu_probe:v_nocolor").onComplete(NOOP), EURegistry.Stage.RITUALS, "eu_probe:v_nocolor");
        check(h, has(err, "has no .color"), "no colour: " + err);
        err = register(ritual("eu_probe:v_nohook").color(1, 2, 3), EURegistry.Stage.RITUALS, "eu_probe:v_nohook");
        check(h, has(err, "has no .onComplete"), "no hook and no patron rite: " + err);
        check(h, thrown(() -> scratchRitual("eu_probe:v_a").grantsPatron()) instanceof IllegalArgumentException, "grantsPatron() with no deity is refused");
        check(h, thrown(() -> scratchRitual("eu_probe:v_b").color(256, 0, 0)) instanceof IllegalArgumentException
                && thrown(() -> scratchRitual("eu_probe:v_c").color(0, -1, 0)) instanceof IllegalArgumentException, "colour channels outside 0..255 are refused");
        check(h, thrown(() -> scratchRitual("eu_probe:v_d").symbol("Bad Id!")) instanceof IllegalArgumentException
                && thrown(() -> scratchRitual("eu_probe:v_e").symbol("")) instanceof IllegalArgumentException, "an invalid symbol id is refused");
        err = register(ritual("eu_probe:v_nobody").color(1, 2, 3).grantsPatron("eu_probe:nobody"), EURegistry.Stage.RITUALS, "eu_probe:v_nobody");
        check(h, has(err, "unknown deity"), "grantsPatron: an unknown deity: " + err);
        err = register(ritual("eu_probe:v_two").color(1, 2, 3).grantsPatron(APOSTLE.toString(), ELDRITCH.toString()), EURegistry.Stage.RITUALS, "eu_probe:v_two");
        check(h, has(err, "2 major gods"), "grantsPatron: two major gods: " + err);
        err = register(ritual("eu_probe:v_revnobody").color(1, 2, 3).revokePatron("eu_probe:nobody"), EURegistry.Stage.RITUALS, "eu_probe:v_revnobody");
        check(h, has(err, "unknown deity"), "revokePatron: an unknown deity: " + err);
        // a patron rite alone is enough (no hook); the same id twice is refused
        regRitual(h, ritual("eu_probe:v_dup").color(1, 2, 3).revokePatron(), "eu_probe:v_dup");
        err = register(ritual("eu_probe:v_dup").color(1, 2, 3).onComplete(NOOP), EURegistry.Stage.RITUALS, "eu_probe:v_dup");
        check(h, has(err, "already exists"), "a second ritual with the same id: " + err);
        for (var id : List.of("v_nocolor", "v_nohook", "v_nobody", "v_two", "v_revnobody", "v_dup"))
            check(h, !EURegistry.isDeclared(EURegistry.Stage.RITUALS, rl("eu_probe:" + id)), id + " left no declaration behind");
        h.succeed();
    }

    private static void ritualBuilderOptions(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        // .symbol(...) forms and the default
        record Sym(String id, String arg, String expected) {
        }
        for (var s : List.of(new Sym("sym_tex", "eu_probe:textures/vfx/orb.png", "eu_probe:particle/orb"),
                new Sym("sym_tex2", "eu_probe:textures/x/y.png", "eu_probe:x/y"),
                new Sym("sym_vfx", "eu_probe:vfx/z", "eu_probe:particle/z"),
                new Sym("sym_plain", "eu_probe:particle/plain", "eu_probe:particle/plain"),
                new Sym("sym_trim", "  eu_probe:particle/trim ", "eu_probe:particle/trim"),
                new Sym("sym_bare", "bare", "eidolonunchained:bare"),
                new Sym("sym_eidolon", "eidolon:particle/purify_ritual", "eidolon:particle/purify_ritual"),
                new Sym("sym_default", null, "eu_probe:particle/sym_default"))) {
            var b = ritual("eu_probe:" + s.id()).color(1, 2, 3).onComplete(NOOP);
            if (s.arg() != null) b.symbol(s.arg());
            var r = regRitual(h, b, "eu_probe:" + s.id());
            check(h, r.getSymbol().equals(rl(s.expected())), ".symbol(" + s.arg() + ") -> " + s.expected() + ", got " + r.getSymbol());
            check(h, rl("eu_probe:" + s.id()).equals(r.getRegistryName()), "the ritual carries its id");
        }
        // colour: both forms
        var packed = regRitual(h, ritual("eu_probe:col_packed").color(0x336699).onComplete(NOOP), "eu_probe:col_packed");
        var rgb = regRitual(h, ritual("eu_probe:col_rgb").color(0x33, 0x66, 0x99).onComplete(NOOP), "eu_probe:col_rgb");
        check(h, packed.getColor() == Ids.rgb(0x336699) && rgb.getColor() == Ids.rgb(0x33, 0x66, 0x99), "color(packed) and color(r, g, b) agree: " + Integer.toHexString(packed.getColor()));
        check(h, Math.abs(packed.getRed() - 0x33 / 255f) < 1e-3 && Math.abs(packed.getGreen() - 0x66 / 255f) < 1e-3 && Math.abs(packed.getBlue() - 0x99 / 255f) < 1e-3, "the flame colour channels");

        // hooks: onComplete wins over onStart and ends the ritual
        var started = new AtomicInteger();
        var completed = new AtomicInteger();
        var both = regRitual(h, ritual("eu_probe:life_both").color(1, 2, 3).onStart((l, p) -> started.incrementAndGet()).onComplete((l, p) -> completed.incrementAndGet()), "eu_probe:life_both");
        check(h, both.start(level, pos) == Ritual.RitualResult.TERMINATE && completed.get() == 1 && started.get() == 0, ".onComplete runs and ends the ritual; .onStart beside it does not run");
        check(h, both.tick(level, pos) == Ritual.RitualResult.TERMINATE, "a ritual with no .onTick ends on its first tick");
        var copy = (RitualBuilder.ScriptedRitual) both.cloneRitual();
        check(h, copy != both && copy.getSymbol().equals(both.getSymbol()) && copy.getColor() == both.getColor(), "a clone keeps symbol and colour");
        check(h, copy.start(level, pos) == Ritual.RitualResult.TERMINATE && completed.get() == 2, "a clone shares the script hooks");
        // onStart alone
        var onlyStart = regRitual(h, ritual("eu_probe:life_start").color(1, 2, 3).onStart((l, p) -> started.incrementAndGet()), "eu_probe:life_start");
        check(h, onlyStart.start(level, pos) == Ritual.RitualResult.TERMINATE && started.get() == 1, ".onStart alone runs once and ends (no .onTick)");
        // onStart + onTick: PASS, then the tick's answer
        var next = new AtomicReference<Object>("pass");
        var ticking = regRitual(h, ritual("eu_probe:life_tick").color(1, 2, 3).onStart((l, p) -> started.incrementAndGet()).onTick((l, p) -> next.get()), "eu_probe:life_tick");
        check(h, ticking.start(level, pos) == Ritual.RitualResult.PASS && started.get() == 2, ".onStart + .onTick: start keeps the ritual going");
        record Answer(Object value, Ritual.RitualResult result) {
        }
        for (var a : List.of(new Answer("pass", Ritual.RitualResult.PASS), new Answer("terminate", Ritual.RitualResult.TERMINATE), new Answer("TERMINATE", Ritual.RitualResult.TERMINATE),
                new Answer(true, Ritual.RitualResult.PASS), new Answer(false, Ritual.RitualResult.TERMINATE), new Answer("anything", Ritual.RitualResult.PASS))) {
            next.set(a.value());
            check(h, ticking.tick(level, pos) == a.result(), ".onTick returning " + a.value() + " -> " + a.result());
        }
        next.set(null);
        check(h, ticking.tick(level, pos) == Ritual.RitualResult.PASS, ".onTick returning nothing keeps going");
        // onTick alone: start passes
        var onlyTick = regRitual(h, ritual("eu_probe:life_ticks").color(1, 2, 3).onTick((l, p) -> "pass"), "eu_probe:life_ticks");
        check(h, onlyTick.start(level, pos) == Ritual.RitualResult.PASS, ".onTick alone: start passes to the tick");
        // a throwing script ends the ritual and never reaches Eidolon
        var boom = regRitual(h, ritual("eu_probe:life_boom_complete").color(1, 2, 3).onComplete((l, p) -> {
            throw new IllegalStateException("probe");
        }), "eu_probe:life_boom_complete");
        check(h, boom.start(level, pos) == Ritual.RitualResult.TERMINATE, "a throwing .onComplete ends the ritual without throwing");
        var boomStart = regRitual(h, ritual("eu_probe:life_boom_start").color(1, 2, 3).onStart((l, p) -> {
            throw new IllegalStateException("probe");
        }).onTick((l, p) -> "pass"), "eu_probe:life_boom_start");
        check(h, boomStart.start(level, pos) == Ritual.RitualResult.TERMINATE, "a throwing .onStart ends the ritual without throwing");
        var boomTick = regRitual(h, ritual("eu_probe:life_boom_tick").color(1, 2, 3).onTick((l, p) -> {
            throw new IllegalStateException("probe");
        }), "eu_probe:life_boom_tick");
        check(h, boomTick.tick(level, pos) == Ritual.RitualResult.TERMINATE, "a throwing .onTick ends the ritual without throwing");
        // requireHealth adds one requirement per call, in the ritual and its clones
        var health = regRitual(h, ritual("eu_probe:life_health").color(1, 2, 3).requireHealth(2).requireHealth(5).onComplete(NOOP), "eu_probe:life_health");
        var amounts = health.getRequirements().stream().map(r -> r instanceof HealthRequirement hr ? hr.getHealth() : -1f).sorted().toList();
        check(h, amounts.equals(List.of(2f, 5f)), "requireHealth(2) and (5) are two health requirements, got " + amounts);
        check(h, health.cloneRitual().getRequirements().size() == 2, "a clone keeps the requirements");
        check(h, !RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "no refusal mark was left");
        h.succeed();
    }

    /** .requires(condition | fn): refuses at the first setup step with a message and the reagent back; the condition sees the brazier and the nearest player. */
    private static void ritualRequires(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        try {
            var allow = new AtomicBoolean(false);
            var seen = new AtomicReference<EventContext>();
            var fn = regRitual(h, ritual("eu_probe:req_fn").color(1, 2, 3).onComplete(NOOP).requires(ctx -> {
                seen.set(ctx);
                return allow.get();
            }), "eu_probe:req_fn");
            fn.reagent = new ItemStack(Items.FEATHER);
            told(p);
            check(h, fn.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "a failing .requires(fn) refuses at setup step 0");
            check(h, told(p).stream().anyMatch(l -> l.contains("conditions are not met") || l.contains("eidolonunchained.ritual.refused")), "the performer was told");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER));
            check(h, drops.size() == 1 && fn.reagent.isEmpty(), "the reagent came back over the brazier, found " + drops.size());
            check(h, !RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "a setup refusal leaves no start-refusal mark");
            var ctx = seen.get();
            check(h, ctx != null && ctx.getKind().equals("ritual") && "eu_probe:req_fn".equals(ctx.getId()) && rl("eu_probe:req_fn").equals(ctx.idOf("ritual")), "ctx kind and ritual id: " + ctx);
            check(h, ctx.getPlayer() == p && ctx.getLevel() == level && pos.equals(ctx.getPos()), "ctx.player is the nearest player, ctx.level and ctx.pos the brazier");
            for (var d : drops) d.discard();
            allow.set(true);
            fn.reagent = new ItemStack(Items.FEATHER);
            check(h, fn.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "a holding .requires(fn) lets the ritual set up");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER)).isEmpty() && !fn.reagent.isEmpty(), "nothing refunded");
            // checked again at start: the condition stopped holding while the ritual set up
            allow.set(false);
            told(p);
            check(h, fn.start(level, pos) == Ritual.RitualResult.TERMINATE && RitualBuilder.ScriptedRitual.consumeRefusal(level, pos),
                    "a .requires that no longer holds at start refuses and marks the refusal (not reported as completed)");
            check(h, told(p).stream().anyMatch(l -> l.contains("conditions are not met") || l.contains("eidolonunchained.ritual.refused")), "the performer was told at start too");
            allow.set(true);
            check(h, fn.start(level, pos) == Ritual.RitualResult.TERMINATE && !RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "holding at start: it runs, no refusal mark");

            // the Condition form: C.dimension(...).not()
            var inOverworld = regRitual(h, ritual("eu_probe:req_cond_ok").color(1, 2, 3).onComplete(NOOP).requires(C.dimension("minecraft:the_nether").not()), "eu_probe:req_cond_ok");
            var inNether = regRitual(h, ritual("eu_probe:req_cond_no").color(1, 2, 3).onComplete(NOOP).requires(C.dimension("minecraft:overworld").not()), "eu_probe:req_cond_no");
            check(h, inOverworld.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "C.dimension('the_nether').not() holds in the overworld");
            inNether.reagent = new ItemStack(Items.FEATHER);
            check(h, inNether.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "C.dimension('overworld').not() refuses in the overworld");
            for (var d : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2))) d.discard();
            h.succeed();
        } finally {
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            leave(p);
        }
    }

    /** .requireGoblet(): refused at setup without a filled goblet within 4 blocks, emptied at start; and C.goblet(filled). */
    private static void ritualGoblet(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        var cup = h.absolutePos(new BlockPos(4, 1, 6));
        try {
            var ran = new AtomicBoolean(false);
            var r = regRitual(h, ritual("eu_probe:goblet_rite").color(1, 2, 3).requireGoblet().onComplete((l, at) -> ran.set(true)), "eu_probe:goblet_rite");
            r.reagent = new ItemStack(Items.FEATHER);
            told(p);
            check(h, r.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "no goblet: refused at setup step 0");
            check(h, told(p).stream().anyMatch(l -> l.contains("goblet of blood") || l.contains("eidolonunchained.ritual.no_goblet")), "the performer was told it needs a goblet");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER)).size() == 1, "the reagent came back");
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            level.setBlockAndUpdate(cup, Registry.GOBLET.get().defaultBlockState());
            var goblet = (elucent.eidolon.common.tile.GobletTileEntity) level.getBlockEntity(cup);
            var ctx = new EventContext("test").at(level, pos);
            check(h, C.goblet(false).matches(ctx) && !C.goblet(true).matches(ctx), "C.goblet: an empty goblet nearby");
            r.reagent = new ItemStack(Items.FEATHER);
            check(h, r.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "an empty goblet is not enough");
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            goblet.setEntityType(EntityType.PIG);
            check(h, C.goblet(true).matches(ctx) && !C.goblet(false).matches(ctx), "C.goblet: a filled goblet nearby");
            check(h, !C.goblet(true).matches(new EventContext("test").at(level, pos.offset(0, 0, 9))) && !C.goblet(false).matches(new EventContext("test").at(level, pos.offset(0, 0, 9))),
                    "C.goblet: 7 blocks from it, no goblet either way");
            check(h, r.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "a filled goblet 2 blocks away lets it set up");
            check(h, r.start(level, pos) == Ritual.RitualResult.TERMINATE && ran.get() && goblet.getEntityType() == null, "start empties the goblet and runs onComplete");
            ran.set(false);
            check(h, r.start(level, pos) == Ritual.RitualResult.TERMINATE && !ran.get(), "emptied while setting up: start refuses");
            check(h, RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "and leaves the start-refusal mark (not reported as completed)");
            h.succeed();
        } finally {
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            level.setBlockAndUpdate(cup, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            leave(p);
        }
    }

    private static final ResourceLocation BONE_GUARD = rl("eu_examples:bone_guard");

    private static List<net.minecraft.world.entity.Mob> mobsAround(GameTestHelper h, BlockPos at, Class<? extends net.minecraft.world.entity.Mob> type) {
        return new ArrayList<>(h.getLevel().getEntitiesOfClass(type, new AABB(at).inflate(5)));
    }

    /** .summons(entity, count): its own action, conjured at the brazier and enthralled to the performer; refusals before anything is taken; clones keep it. */
    private static void ritualSummonsOptions(GameTestHelper h) {
        var god = ThrallGameTests.probeGod();
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        var made = new ArrayList<net.minecraft.world.entity.Mob>();
        try {
            check(h, thrown(() -> scratchRitual("eu_probe:sum_zero").summons("minecraft:zombie", 0)) instanceof IllegalArgumentException, ".summons with a count below 1 is refused");
            check(h, thrown(() -> scratchRitual("eu_probe:sum_blank").summons("", 1)) instanceof IllegalArgumentException, ".summons needs an entity id");
            var err = register(ritual("eu_probe:sum_unknown").color(1, 2, 3).summons("minecraft:no_such_mob", 1), EURegistry.Stage.RITUALS, "eu_probe:sum_unknown");
            check(h, has(err, "unknown entity type"), "an unknown entity type fails at registration, got " + err);

            // .summons alone is a complete ritual (no .onComplete needed)
            var only = regRitual(h, ritual("eu_probe:sum_only").color(1, 2, 3).summons("minecraft:zombie", 3), "eu_probe:sum_only");
            check(h, only.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "a player stands at the brazier: it sets up");
            check(h, only.start(level, pos) == Ritual.RitualResult.TERMINATE, "start summons and ends the ritual");
            made.addAll(mobsAround(h, pos, net.minecraft.world.entity.monster.Zombie.class));
            check(h, made.size() == 3 && made.stream().allMatch(z -> elucent.eidolon.util.EntityUtil.isEnthralledBy(z, p)), "three zombies, all enthralled to the performer, got " + made.size());
            check(h, made.stream().map(z -> z.blockPosition()).distinct().count() == 3, "spread around the brazier, not stacked");
            for (var m : made) m.discard();
            made.clear();

            // a clone keeps it, and it runs beside .onComplete
            var ran = new AtomicBoolean(false);
            var both = regRitual(h, ritual("eu_probe:sum_both").color(1, 2, 3).summons("minecraft:husk", 1).onComplete((l, at) -> ran.set(true)), "eu_probe:sum_both");
            check(h, both.cloneRitual().start(level, pos) == Ritual.RitualResult.TERMINATE && ran.get(), "a clone summons and runs .onComplete");
            made.addAll(mobsAround(h, pos, net.minecraft.world.entity.monster.Husk.class));
            check(h, made.size() == 1 && elucent.eidolon.util.EntityUtil.isEnthralledBy(made.get(0), p), "one husk, enthralled");
            for (var m : made) m.discard();
            made.clear();

            // the god's follower: refused below its threshold, with the reagent back and nothing summoned
            var bees = regRitual(h, ritual("eu_probe:sum_bee").color(1, 2, 3).summons("minecraft:rabbit", 1), "eu_probe:sum_bee");
            Patrons.setReputation(p, god, 3);
            bees.reagent = new ItemStack(Items.FEATHER);
            check(h, bees.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "below the god's .enthrallAt: refused at setup");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER)).size() == 1, "the reagent came back");
            check(h, mobsAround(h, pos, net.minecraft.world.entity.animal.Rabbit.class).isEmpty(), "nothing summoned");
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            Patrons.setReputation(p, god, 10);
            check(h, bees.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED && bees.start(level, pos) == Ritual.RitualResult.TERMINATE, "at the threshold: it runs");
            made.addAll(mobsAround(h, pos, net.minecraft.world.entity.animal.Rabbit.class));
            check(h, made.size() == 1 && elucent.eidolon.util.EntityUtil.isEnthralledBy(made.get(0), p), "the rabbit is enthralled");
            for (var m : made) m.discard();
            made.clear();

            // the performer leaves while it sets up: start refuses and leaves the mark the brazier mixin reads
            p.teleportTo(pos.getX() + 40, pos.getY(), pos.getZ());
            check(h, only.start(level, pos) == Ritual.RitualResult.TERMINATE && RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "nobody at the brazier at start: refused, not reported as completed");
            check(h, mobsAround(h, pos, net.minecraft.world.entity.monster.Zombie.class).isEmpty(), "nothing summoned");
            only.reagent = new ItemStack(Items.FEATHER);
            check(h, only.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "nobody at the brazier at setup: refused");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER)).size() == 1, "reagent refunded");
            h.succeed();
        } finally {
            Patrons.setReputation(p, god, 0);
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
            for (var m : made) m.discard();
            for (var m : mobsAround(h, pos, net.minecraft.world.entity.Mob.class)) m.discard();
            leave(p);
        }
    }

    /** The example Bone Guard rite through a real brazier: two skeletons, enthralled to the performer who has the Apostle's favour. */
    private static void summonRiteRuns(GameTestHelper h) {
        var p = player(h);
        var skeletons = new ArrayList<net.minecraft.world.entity.Mob>();
        try {
            aside(h, p);
            ThrallGameTests.pledgeApostle(h, p);
            Patrons.setReputation(p, APOSTLE, 40);
            var b = brazier(h, new ItemStack(Items.SKELETON_SKULL));
            var bone = new ItemStack(Items.BONE);
            hands(h, p, bone, bone, bone, bone);
            tick(b, 80);
            check(h, b.getStack().isEmpty() && BONE_GUARD.toString().equals(saved(b).getString("ritual")), "the recipe matched, got '" + saved(b).getString("ritual") + "'");
            tick(b, RITUAL_TICKS);
            check(h, !saved(b).getBoolean("burning"), "the ritual finished");
            skeletons.addAll(mobsAround(h, h.absolutePos(BRAZIER), net.minecraft.world.entity.monster.Skeleton.class));
            check(h, skeletons.size() == 2, "two skeletons, got " + skeletons.size());
            check(h, skeletons.stream().allMatch(s -> elucent.eidolon.util.EntityUtil.isEnthralledBy(s, p)), "both enthralled to the performer");
            for (var pos : HANDS) check(h, hand(h, pos).provide().isEmpty(), "pedestal " + pos + " gave its bone");
            h.succeed();
        } finally {
            for (var s : skeletons) s.discard();
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** The same rite below the Apostle's .enthrallAt(30): refused at the first setup step, pedestals untouched, skull back, nothing summoned. */
    private static void summonRiteRefused(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(BRAZIER);
        try {
            aside(h, p);
            ThrallGameTests.pledgeApostle(h, p);
            Patrons.setReputation(p, APOSTLE, 5);
            var b = brazier(h, new ItemStack(Items.SKELETON_SKULL));
            var bone = new ItemStack(Items.BONE);
            hands(h, p, bone, bone, bone, bone);
            tick(b, 80);
            check(h, BONE_GUARD.toString().equals(saved(b).getString("ritual")), "the recipe matched, got '" + saved(b).getString("ritual") + "'");
            tick(b, 60);
            check(h, !saved(b).getBoolean("burning"), "refused: the brazier went out");
            check(h, mobsAround(h, at, net.minecraft.world.entity.monster.Skeleton.class).isEmpty(), "no skeleton was summoned");
            check(h, hand(h, HANDS.get(0)).provide().is(Items.BONE) && hand(h, HANDS.get(3)).provide().is(Items.BONE), "the pedestals kept their bones");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2), e -> e.getItem().is(Items.SKELETON_SKULL)).size() == 1, "the skull came back over the brazier");
            check(h, !Discovery.hasDiscovered(p, FIRST_RITUAL), "a refused ritual is not a completed one");
            h.succeed();
        } finally {
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4))) e.discard();
            for (var pos : HANDS) {
                var be = level.getBlockEntity(h.absolutePos(pos));
                if (be instanceof HandTileEntity hand) hand.take();
            }
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** EidolonUnchained.enthrall: any pathfinding mob follows and defends its owner, survives a reload, fires the enthrall discovery. */
    private static void enthrallCore(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var cow = (net.minecraft.world.entity.animal.Cow) h.spawn(EntityType.COW, new BlockPos(2, 1, 2));
        var zombie = (net.minecraft.world.entity.monster.Zombie) h.spawn(EntityType.ZOMBIE, new BlockPos(6, 1, 6));
        try {
            regResearch(h, research("eu_probe:thrall_found").stars(1).discoveredBy("enthrall", C.entity("minecraft:cow")), "eu_probe:thrall_found");
            java.util.function.Function<net.minecraft.world.entity.Mob, Long> thrallGoals = m -> m.targetSelector.getAvailableGoals().stream()
                    .filter(g -> g.getGoal() instanceof elucent.eidolon.common.entity.ai.ThrallTargetGoal).count();
            long zombieGoals = thrallGoals.apply(zombie);
            check(h, thrallGoals.apply(cow) == 0 && zombieGoals == 1, "before: Eidolon gave the thrall goals to the zombie (undead) only");
            check(h, !Thralls.enthrall(p, p) && !Thralls.enthrall(cow, p), "a player cannot be enthralled");
            check(h, Thralls.enthrall(p, cow), "the cow is enthralled");
            check(h, elucent.eidolon.util.EntityUtil.isEnthralledBy(cow, p) && cow.isPersistenceRequired(), "Eidolon's thrall bond, kept from despawning");
            check(h, thrallGoals.apply(cow) == 1 && cow.getPersistentData().getBoolean("eidolonunchained:thrall_goals"), "EU gave the cow Eidolon's follow and defend goals, and marked it");
            check(h, KnowledgeUtil.knowsResearch(p, rl("eu_probe:thrall_found")), "a player owner fires the enthrall discovery");
            check(h, Thralls.enthrall(p, zombie) && thrallGoals.apply(zombie) == zombieGoals && !zombie.getPersistentData().getBoolean("eidolonunchained:thrall_goals"),
                    "an undead mob keeps Eidolon's goals, none added twice");
            check(h, !Thralls.enthrall(p, cow) || thrallGoals.apply(cow) == 1, "enthralling again adds no second goals");
            // a reload: the saved cow comes back as a new entity with the bond and EU's goals
            var tag = cow.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var copy = EntityType.COW.create(level);
            copy.load(tag);
            copy.setUUID(java.util.UUID.randomUUID());
            level.addFreshEntity(copy);
            try {
                check(h, elucent.eidolon.util.EntityUtil.isEnthralledBy(copy, p) && thrallGoals.apply(copy) == 1, "after a reload the cow is still a thrall with its goals");
            } finally {
                copy.discard();
            }
            h.succeed();
        } finally {
            purgeDiscoveries("eu_probe");
            cow.discard();
            zombie.discard();
            leave(p);
        }
    }

    /** A patron rite with no player at the brazier: refused at setup (no_performer), reagent back, nothing thrown. */
    private static void ritualNoPerformer(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        try {
            var r = regRitual(h, ritual("eu_probe:noperf").color(1, 2, 3).grantsPatron(APOSTLE.toString()), "eu_probe:noperf");
            r.reagent = new ItemStack(Items.FEATHER);
            check(h, r.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "no performer: the patron rite refuses at setup");
            check(h, level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), e -> e.getItem().is(Items.FEATHER)).size() == 1 && r.reagent.isEmpty(), "the reagent came back");
            check(h, r.start(level, pos) == Ritual.RitualResult.TERMINATE && RitualBuilder.ScriptedRitual.consumeRefusal(level, pos), "start() with no performer refuses too and marks the refusal");
            h.succeed();
        } finally {
            for (var e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) e.discard();
        }
    }

    /** grantsPatron (several), revokePatron(), (deity), (deity, reputation), converting rites, and every refusal. */
    private static void ritualPatronMatrix(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        var cfg = EUConfig.PATRON_REQUIRED_FOR_EIDOLON_DEITIES;
        boolean before = cfg.get();
        try {
            EUGameTests.cfg(cfg, true);   // the Light and the Dark are major gods
            Patrons.revoke(p, null, 0);
            var pact = regRitual(h, ritual("eu_probe:m_pact").color(1, 2, 3).grantsPatron(APOSTLE.toString()), "eu_probe:m_pact");
            told(p);
            check(h, pact.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "the pact sets up for a free player");
            check(h, pact.start(level, pos) == Ritual.RitualResult.TERMINATE && APOSTLE.equals(Patrons.majorPatron(p)), "grantsPatron pledged the performer, got " + Patrons.pledges(p));
            check(h, told(p).stream().anyMatch(l -> l.contains("pledged") || l.contains("eidolonunchained.ritual.pledged")), "the performer was told");
            // already following
            check(h, pact.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "pledging to the same god again is refused");
            check(h, told(p).stream().anyMatch(l -> l.contains("You already follow") || l.contains("eidolonunchained.ritual.already_follower")), "already_follower message");
            // jealous: a second major god while following one
            var toLight = regRitual(h, ritual("eu_probe:m_light").color(1, 2, 3).grantsPatron(LIGHT.toString()), "eu_probe:m_light");
            check(h, toLight.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "a second major god is refused while one is followed");
            check(h, told(p).stream().anyMatch(l -> l.contains("will not share you") || l.contains("eidolonunchained.ritual.jealous")), "jealous message");
            // not called
            var toEldritch = regRitual(h, ritual("eu_probe:m_eldritch").color(1, 2, 3).grantsPatron(ELDRITCH.toString()), "eu_probe:m_eldritch");
            check(h, toEldritch.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "a god that requires a calling refuses an uncalled player");
            check(h, told(p).stream().anyMatch(l -> l.contains("has not called you") || l.contains("eidolonunchained.ritual.not_called")), "not_called message");
            // revoke one god + grant another in one rite: revoke first, then pledge (a conversion); reputation left at 0
            Patrons.setReputation(p, APOSTLE, 20);
            var convert = regRitual(h, ritual("eu_probe:m_convert").color(1, 2, 3).revokePatron(APOSTLE.toString()).grantsPatron(LIGHT.toString()), "eu_probe:m_convert");
            check(h, convert.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "a rite that revokes the major god may grant another");
            check(h, convert.start(level, pos) == Ritual.RitualResult.TERMINATE && LIGHT.equals(Patrons.majorPatron(p)) && !Patrons.pledged(p, APOSTLE),
                    "converted: now follows the Light only, got " + Patrons.pledges(p));
            check(h, Math.abs(EUGameTests.reputation(p, APOSTLE)) < 1e-6, "reputation with the revoked god was left at 0, got " + EUGameTests.reputation(p, APOSTLE));
            // the Light as a minor god (config): several grants in one rite, revoke by deity, revoke with a grudge
            Patrons.revoke(p, null, 0);
            EUGameTests.cfg(cfg, false);
            var both = regRitual(h, ritual("eu_probe:m_both").color(1, 2, 3).grantsPatron(LIGHT.toString(), APOSTLE.toString()), "eu_probe:m_both");
            check(h, both.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "with the Light minor, one rite may grant it and a major god");
            check(h, both.start(level, pos) == Ritual.RitualResult.TERMINATE && APOSTLE.equals(Patrons.majorPatron(p)) && Patrons.minorPledges(p).equals(List.of(LIGHT)),
                    "both pledged (Apostle major, Light minor), got " + Patrons.pledges(p));
            var revokeLight = regRitual(h, ritual("eu_probe:m_revoke_one").color(1, 2, 3).revokePatron(LIGHT.toString()), "eu_probe:m_revoke_one");
            Patrons.setReputation(p, LIGHT, 15);
            check(h, revokeLight.setup(level, pos, 0) == Ritual.SetupResult.SUCCEED, "revokePatron(deity) sets up for a follower");
            check(h, revokeLight.start(level, pos) == Ritual.RitualResult.TERMINATE && Patrons.pledges(p).equals(List.of(APOSTLE)), "revokePatron(deity) ended only that pledge, left " + Patrons.pledges(p));
            check(h, Math.abs(EUGameTests.reputation(p, LIGHT)) < 1e-6, "its reputation was left at 0, got " + EUGameTests.reputation(p, LIGHT));
            told(p);
            check(h, revokeLight.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "revoking a god the performer does not follow is refused");
            check(h, told(p).stream().anyMatch(l -> l.contains("You do not follow") || l.contains("eidolonunchained.ritual.not_follower")), "not_follower message");
            var grudge = regRitual(h, ritual("eu_probe:m_grudge").color(1, 2, 3).revokePatron(LIGHT.toString(), -10), "eu_probe:m_grudge");
            check(h, Patrons.pledge(p, LIGHT) == null, "re-pledged the Light");
            Patrons.setReputation(p, LIGHT, 15);
            check(h, grudge.start(level, pos) == Ritual.RitualResult.TERMINATE && !Patrons.pledged(p, LIGHT), "revokePatron(deity, -10) ended the pledge");
            check(h, Math.abs(EUGameTests.reputation(p, LIGHT) + 10) < 1e-6, "and left a grudge of -10, got " + EUGameTests.reputation(p, LIGHT));
            h.succeed();
        } finally {
            EUGameTests.cfg(cfg, before);
            Patrons.revoke(p, null, 0);
            leave(p);
        }
    }

    /** requireHealth(n) is an Eidolon HealthRequirement: met by enough health near the brazier, a step of its own. */
    private static void ritualRequireHealth(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var pos = h.absolutePos(BRAZIER);
        try {
            var small = regRitual(h, ritual("eu_probe:hp_small").color(1, 2, 3).requireHealth(1).onComplete(NOOP), "eu_probe:hp_small");
            check(h, small.setup(level, pos, 0) == Ritual.SetupResult.PASS, "requireHealth(1): met with a player beside the brazier (step 0)");
            check(h, small.setup(level, pos, 1) == Ritual.SetupResult.SUCCEED, "no steps left after its one requirement");
            var huge = regRitual(h, ritual("eu_probe:hp_huge").color(1, 2, 3).requireHealth(1_000_000f).onComplete(NOOP), "eu_probe:hp_huge");
            check(h, huge.setup(level, pos, 0) == Ritual.SetupResult.FAIL, "requireHealth(1000000): not met by anyone's health");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- altar entries ----

    private static void altarEntryKinds(GameTestHelper h) {
        record Piece(String block, String kind, ResourceLocation key, double power, double capacity) {
        }
        var custom = rl("eu_probe:custom_key");
        var pieces = List.of(new Piece("minecraft:gold_block", "light", AltarKeys.LIGHT_KEY, 1.5, 2),
                new Piece("minecraft:iron_block", "skull", AltarKeys.SKULL_KEY, 3, 1),
                new Piece("minecraft:diamond_block", "plant", AltarKeys.PLANT_KEY, 0.5, 4),
                new Piece("minecraft:emerald_block", "goblet", AltarKeys.OFFERS_KEY, 2, 2),
                new Piece("minecraft:lapis_block", "custom", custom, 1, 3));
        var blocks = new ArrayList<Block>();
        try {
            for (var piece : pieces) {
                var b = open(() -> EUApi.altarEntry(piece.block()));
                switch (piece.kind()) {
                    case "light" -> b.light();
                    case "skull" -> b.skull();
                    case "plant" -> b.plant();
                    case "goblet" -> b.goblet();
                    default -> b.key("eu_probe:custom_key");
                }
                b.power(piece.power()).capacity(piece.capacity());
                var err = register(b, EURegistry.Stage.ALTAR_ENTRIES, piece.block());
                check(h, err == null, "altar entry " + piece.block() + " registers: " + err);
                blocks.add(ForgeRegistries.BLOCKS.getValue(rl(piece.block())));
            }
            // each piece on a real altar adds its power and capacity to its own kind only
            for (int x = 2; x <= 5; x++) h.setBlock(new BlockPos(x, 1, 2), Registry.STONE_ALTAR.get());
            var spot = new BlockPos(3, 2, 2);
            for (int i = 0; i < pieces.size(); i++) {
                var piece = pieces.get(i);
                h.setBlock(spot, blocks.get(i));
                var entry = AltarEntries.find(blocks.get(i));
                check(h, entry != null && entry.getPower() == piece.power() && entry.getCapacity() == piece.capacity(), piece.kind() + " entry power and capacity");
                var info = AltarInfo.getAltarInfo(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)));
                check(h, info.hasKey(piece.key()), piece.kind() + " piece gives the altar its kind " + piece.key());
                for (var other : pieces)
                    if (!other.key().equals(piece.key())) check(h, !info.hasKey(other.key()), piece.kind() + " piece does not give kind " + other.key());
                check(h, info.getPower() == piece.power() && info.getCapacity() == piece.capacity(),
                        piece.kind() + ": altar power " + piece.power() + " / capacity " + piece.capacity() + ", got " + info.getPower() + " / " + info.getCapacity());
                h.setBlock(spot, Blocks.AIR);
            }
            // no .power / .capacity: both 0
            var zero = open(() -> EUApi.altarEntry("minecraft:coal_block")).light();
            check(h, register(zero, EURegistry.Stage.ALTAR_ENTRIES, "minecraft:coal_block") == null, "an entry with no values registers");
            var zeroEntry = AltarEntries.find(Blocks.COAL_BLOCK);
            blocks.add(Blocks.COAL_BLOCK);
            check(h, zeroEntry != null && zeroEntry.getPower() == 0 && zeroEntry.getCapacity() == 0, "defaults are power 0, capacity 0");
            // errors
            var err = register(open(() -> EUApi.altarEntry("minecraft:coal_ore")), EURegistry.Stage.ALTAR_ENTRIES, "minecraft:coal_ore");
            check(h, has(err, "has no kind"), "no kind: " + err);
            err = register(open(() -> EUApi.altarEntry("eu_probe:nothing")).light(), EURegistry.Stage.ALTAR_ENTRIES, "eu_probe:nothing");
            check(h, has(err, "unknown block"), "unknown block: " + err);
            var tag = thrown(() -> EUApi.altarEntry("#minecraft:logs"));
            check(h, tag instanceof IllegalArgumentException && has(tag.getMessage(), "not tag"), "a tag is refused (Eidolon looks pieces up by block), got " + tag);
            var scratch = open(() -> EUApi.altarEntry("minecraft:bedrock"));
            undeclare(EURegistry.Stage.ALTAR_ENTRIES, "minecraft:bedrock");
            check(h, thrown(() -> scratch.key("Bad Id!")) instanceof IllegalArgumentException && thrown(() -> scratch.key("")) instanceof IllegalArgumentException, ".key(bad id) is refused");
            h.succeed();
        } finally {
            for (var b : blocks) AltarEntriesAccessor.getEntries().remove(b);
        }
    }

    // ---- avatar particle declarations ----

    private static void avatarEmitOptions(GameTestHelper h) {
        var ids = List.of(rl("eu_probe:avatar_a"), rl("eu_probe:avatar_b"), rl("eidolonunchained:avatar_bare"));
        try {
            var ap = EUApi.avatarParticles("eu_probe:avatar_a");
            check(h, ap.emit("loc", opts()) == ap, "emit returns the builder (chainable)");
            var d = AvatarParticles.BY_ENTITY.get(ids.get(0)).get(0);
            check(h, d.where().equals("loc") && d.particle().equals("wisp") && d.rate() == 0.3 && d.scale() == 0.25f && d.life() == 20 && d.alpha() == 0.6f
                    && d.spread() == 0.05 && d.drift() == 0.005 && d.ring() == 0, "defaults: wisp, rate 0.3, scale 0.25, life 20, alpha 0.6, spread 0.05, drift 0.005, ring 0, got " + d);
            check(h, Arrays.equals(d.velocity(), new double[]{0, 0.01, 0}) && Arrays.equals(d.color(), new float[]{1, 1, 1}) && Arrays.equals(d.color2(), d.color()),
                    "defaults: velocity [0, 0.01, 0], colour white, colour2 = colour");
            // every key given
            ap.emit("bone", opts("particle", "flame", "color", List.of(10, 20, 30), "color2", List.of(255, 0, 128), "rate", 2, "scale", 1, "life", 7.9, "alpha", 0.5,
                    "spread", 0, "velocity", List.of(1, 2.5, 3), "drift", 0, "ring", 5));
            var e = AvatarParticles.BY_ENTITY.get(ids.get(0)).get(1);
            check(h, e.where().equals("bone") && e.particle().equals("flame") && e.rate() == 2 && e.scale() == 1f && e.life() == 7 && e.alpha() == 0.5f
                    && e.spread() == 0 && e.drift() == 0 && e.ring() == 5, "every scalar key read, life truncated to 7, got " + e);
            check(h, Math.abs(e.color()[0] - 10 / 255f) < 1e-6 && Math.abs(e.color()[2] - 30 / 255f) < 1e-6 && Math.abs(e.color2()[0] - 1f) < 1e-6 && Math.abs(e.color2()[2] - 128 / 255f) < 1e-6,
                    "colour and colour2 read as 0..255 channels");
            check(h, Arrays.equals(e.velocity(), new double[]{1, 2.5, 3}), "velocity read");
            // malformed values fall back
            ap.emit("odd", opts("color", List.of(1, 2), "velocity", List.of(1, "x", 3), "particle", 5, "rate", "fast", "bogus", 1));
            var o = AvatarParticles.BY_ENTITY.get(ids.get(0)).get(2);
            check(h, Arrays.equals(o.color(), new float[]{1, 1, 1}) && Arrays.equals(o.velocity(), new double[]{1, 0, 3}) && o.particle().equals("5") && o.rate() == 0.3,
                    "a 2-item colour -> white, a non-number velocity item -> 0, a number particle -> its text, a text rate -> default; unknown keys ignored");
            // colour2 alone: colour stays white
            ap.emit("only2", opts("color2", List.of(0, 255, 0)));
            var c2 = AvatarParticles.BY_ENTITY.get(ids.get(0)).get(3);
            check(h, Arrays.equals(c2.color(), new float[]{1, 1, 1}) && c2.color2()[1] == 1f && c2.color2()[0] == 0f, "colour2 without colour: colour white, colour2 as given");
            check(h, AvatarParticles.BY_ENTITY.get(ids.get(0)).size() == 4, "emits keep their order: 4 emitters");
            // repeated declarations for one entity add up; a bare id gets the mod's namespace
            EUApi.avatarParticles("eu_probe:avatar_a").emit("again", opts());
            check(h, AvatarParticles.BY_ENTITY.get(ids.get(0)).size() == 5, "a second avatarParticles(id) in one load adds to the same list");
            EUApi.avatarParticles("avatar_bare").emit("x", opts());
            check(h, AvatarParticles.BY_ENTITY.containsKey(ids.get(2)), "a bare entity id gets the mod's namespace");
            check(h, thrown(() -> EUApi.avatarParticles("")) instanceof IllegalArgumentException, "a blank entity id is refused");
            h.succeed();
        } finally {
            for (var id : ids) AvatarParticles.BY_ENTITY.remove(id);
        }
    }

    /** reset() (run before startup scripts load) forgets every declaration, so a reload does not stack emitters. */
    private static void avatarReset(GameTestHelper h) {
        var snapshot = new HashMap<>(AvatarParticles.BY_ENTITY);
        var id = rl("eu_probe:avatar_reset");
        try {
            check(h, !snapshot.isEmpty(), "the example pack declared avatar emitters");
            AvatarParticles.reset();
            check(h, AvatarParticles.BY_ENTITY.isEmpty(), "reset() forgot every declaration");
            EUApi.avatarParticles(id.toString()).emit("a", opts());
            EUApi.avatarParticles(id.toString()).emit("b", opts());
            check(h, AvatarParticles.BY_ENTITY.get(id).size() == 2, "declaring after a reset starts a fresh list");
            AvatarParticles.reset();
            EUApi.avatarParticles(id.toString()).emit("a", opts());
            check(h, AvatarParticles.BY_ENTITY.get(id).size() == 1, "a reload (reset, then the same declaration) leaves one emitter, not two");
            h.succeed();
        } finally {
            AvatarParticles.BY_ENTITY.clear();
            AvatarParticles.BY_ENTITY.putAll(snapshot);
        }
    }

    // ---- research: builder ----

    private static void researchBuilderValidation(GameTestHelper h) {
        try {
            check(h, thrown(() -> EUApi.research("minecraft:x")) instanceof IllegalArgumentException, "research('minecraft:x') must use the pack's namespace");
            var err = register(research("eu_probe:rv_nostars"), EURegistry.Stage.RESEARCH, "eu_probe:rv_nostars");
            check(h, has(err, "has no .stars"), "no stars: " + err);
            var scratch = research("eu_probe:rv_scratch");
            undeclare(EURegistry.Stage.RESEARCH, "eu_probe:rv_scratch");
            check(h, thrown(() -> scratch.stars(0)) instanceof IllegalArgumentException && thrown(() -> scratch.stars(-1)) instanceof IllegalArgumentException, "stars(n) needs n >= 1");
            check(h, thrown(() -> scratch.task(0, T.xp(1))) instanceof IllegalArgumentException, "task(step 0) is refused: steps are 1-based");
            check(h, thrown(() -> scratch.task(1, null)) instanceof IllegalArgumentException, "a null task is refused");
            check(h, thrown(() -> scratch.foundOn("")) instanceof IllegalArgumentException, "a blank foundOn is refused");
            check(h, thrown(() -> scratch.foundBy("bogus")) instanceof IllegalArgumentException && thrown(() -> scratch.discoveredBy("bogus")) instanceof IllegalArgumentException,
                    "an unknown foundBy / discoveredBy trigger is refused");
            check(h, com.bluelotuscoding.eidolonunchained.api.condition.Discoveries.all().stream().noneMatch(d -> d.id().getPath().startsWith("research/rv_scratch/")),
                    "a refused trigger leaves no half-declared discovery behind");
            err = register(research("eu_probe:rv_step").stars(1).task(2, T.xp(1)), EURegistry.Stage.RESEARCH, "eu_probe:rv_step");
            check(h, has(err, "step 2") && has(err, "1 star"), "a task on a step beyond the stars: " + err);
            err = register(research("eu_probe:rv_source").stars(1).foundOn("eu_probe:nothing"), EURegistry.Stage.RESEARCH, "eu_probe:rv_source");
            check(h, has(err, "neither a block nor an entity"), "an unknown foundOn id: " + err);
            regResearch(h, research("eu_probe:rv_dup").stars(1), "eu_probe:rv_dup");
            err = register(research("eu_probe:rv_dup").stars(1), EURegistry.Stage.RESEARCH, "eu_probe:rv_dup");
            check(h, has(err, "already exists"), "a second research with the same id: " + err);
            // the task builders
            check(h, thrown(() -> T.items("eu_probe:nothing", 1)) instanceof IllegalArgumentException, "T.items with an unknown item is refused");
            check(h, thrown(() -> T.kill("minecraft:zombie", 0)) instanceof IllegalArgumentException && thrown(() -> T.kill("minecraft:zombie", 1).count(0)) instanceof IllegalArgumentException, "a task count below 1 is refused");
            var bad = thrown(() -> T.on("bogus"));
            check(h, bad instanceof IllegalArgumentException && has(bad.getMessage(), "unknown task trigger"), "T.on(unknown trigger), got " + bad);
            check(h, ResearchProbe.kind(T.on("KILL")).equals("kill"), "a trigger name is case-insensitive");
            check(h, thrown(() -> T.dimension("")) instanceof IllegalArgumentException && thrown(() -> T.ritual("", 1)) instanceof IllegalArgumentException, "a blank ritual / dimension id is refused");
            for (var id : List.of("rv_nostars", "rv_step", "rv_source", "rv_dup"))
                check(h, !EURegistry.isDeclared(EURegistry.Stage.RESEARCH, rl("eu_probe:" + id)), id + " left no declaration");
            h.succeed();
        } finally {
            purgeDiscoveries("eu_probe");
        }
    }

    private static void researchBuilderRegistration(GameTestHelper h) {
        var level = h.getLevel();
        var a = regResearch(h, research("eu_probe:reg_a").stars(3).foundOn("minecraft:lodestone").foundOn("minecraft:glow_squid")
                .task(1, T.kill("minecraft:zombie", 2)).task(1, T.items("minecraft:bone", 1)).task(1, T.items("minecraft:stick", 2))
                .task(3, T.xp(1)), "eu_probe:reg_a");
        check(h, a.getStars() == 3 && rl("eu_probe:reg_a").equals(a.getRegistryName()), "stars(3) and the id");
        check(h, Researches.getBlockResearches(Blocks.LODESTONE).contains(a) && !Researches.getBlockResearches(Blocks.STONE).contains(a), "foundOn(block): found on that block only");
        check(h, Researches.getEntityResearches(EntityType.GLOW_SQUID.create(level)).contains(a) && !Researches.getEntityResearches(EntityType.COW.create(level)).contains(a), "foundOn(entity): found on that entity only");
        check(h, EUApi.researches().contains("eu_probe:reg_a"), "EUApi.researches() lists it");
        // steps: scripted step -> one set (default random(false)); an unscripted step -> Eidolon's random tasks
        var s1 = a.getTasks(7, 0);
        check(h, s1.size() == 1 && ResearchProbe.kinds(s1.get(0)).equals(List.of("kill", "items", "items")), "step 1: one set with the three tasks in script order, got " + s1.size());
        check(h, s1.get(0).getSlotCount() == 2, "two items tasks -> two hand-in slots");
        check(h, ResearchProbe.trackedKinds(s1.get(0)).equals(List.of("kill")), "only the kill task is event-tracked");
        check(h, a.getTasks(7, 1).size() == 3 && !ResearchProbe.isTaskSet(a.getTasks(7, 1).get(0)), "step 2 has no script: Eidolon's 3 random tasks");
        var s3 = a.getTasks(7, 2);
        check(h, s3.size() == 1 && ResearchProbe.kinds(s3.get(0)).equals(List.of("xp")) && s3.get(0).getSlotCount() == 0, "step 3: the xp set, no slots");
        check(h, a.getTasks(7, 0).get(0) != s1.get(0), "every getTasks gives a fresh set (its slot container is per table session)");
        // random(true)
        var b = regResearch(h, research("eu_probe:reg_b").stars(2).task(1, T.xp(1)).random(true), "eu_probe:reg_b");
        var mix = b.getTasks(7, 0);
        check(h, mix.size() == 3 && ResearchProbe.isTaskSet(mix.get(2)) && !ResearchProbe.isTaskSet(mix.get(0)) && !ResearchProbe.isTaskSet(mix.get(1)),
                "random(true): two of Eidolon's random tasks, then the scripted set");
        h.succeed();
    }

    private static void researchTaskLabelsIcons(GameTestHelper h) {
        record IconCase(com.bluelotuscoding.eidolonunchained.research.ScriptTask task, Item icon, String what) {
        }
        for (var c : List.of(
                new IconCase(T.kill("minecraft:zombie", 1), Items.ZOMBIE_SPAWN_EGG, "kill: the entity's spawn egg"),
                new IconCase(T.kill("#minecraft:skeletons", 1), Items.SKELETON_SKULL, "kill a tag: a skull"),
                new IconCase(T.kill("eu_probe:nothing", 1), Items.SKELETON_SKULL, "kill an unknown entity: a skull"),
                new IconCase(T.biome("minecraft:plains"), Items.GRASS_BLOCK, "biome"),
                new IconCase(T.structure("minecraft:village_plains"), Items.FILLED_MAP, "structure"),
                new IconCase(T.dimension("minecraft:the_nether"), Items.NETHERRACK, "nether"),
                new IconCase(T.dimension("minecraft:the_end"), Items.END_STONE, "end"),
                new IconCase(T.dimension("minecraft:overworld"), Items.GRASS_BLOCK, "overworld"),
                new IconCase(T.dimension("eu_probe:other"), Items.ENDER_EYE, "another dimension"),
                new IconCase(T.ritual("eu_examples:storm_rite", 1), item("eidolon:brazier"), "ritual: the brazier"),
                new IconCase(T.chant("eu_probe:chant", 1), item("eidolon:codex"), "chant: the codex"),
                new IconCase(T.craft("minecraft:stick", 1), Items.STICK, "craft an item: the item"),
                new IconCase(T.craft("#minecraft:logs", 1), Items.CRAFTING_TABLE, "craft a tag: a crafting table"),
                new IconCase(T.xp(2), Items.EXPERIENCE_BOTTLE, "xp: an experience bottle"),
                new IconCase(T.items("minecraft:bone", 8), Items.BONE, "items: the stack"),
                new IconCase(T.on("pickup"), Items.CRAFTING_TABLE, "pickup with no item: a crafting table"),
                new IconCase(T.on("pickup").icon("minecraft:diamond"), Items.DIAMOND, ".icon(id)"),
                new IconCase(T.on("pickup").icon("eu_probe:nothing"), Items.PAPER, ".icon(unknown id): paper")))
            check(h, ResearchProbe.icon(c.task()).is(c.icon()), "icon of " + c.what() + ", got " + ResearchProbe.icon(c.task()));
        check(h, ResearchProbe.icon(T.items("minecraft:bone", 8)).getCount() == 8, "the items icon keeps the count");
        // labels: .text wins (a lang key, or plain text as its own fallback); else a lang key by kind
        check(h, ResearchProbe.label(T.kill("minecraft:zombie", 3).text("Slay the undead")).getString().equals("Slay the undead"), ".text(plain) is the label");
        record LabelCase(com.bluelotuscoding.eidolonunchained.research.ScriptTask task, String key) {
        }
        for (var c : List.of(new LabelCase(T.kill("minecraft:zombie", 1), "eidolonunchained.task.kill"), new LabelCase(T.biome("minecraft:plains"), "eidolonunchained.task.biome"),
                new LabelCase(T.structure("minecraft:village_plains"), "eidolonunchained.task.structure"), new LabelCase(T.dimension("minecraft:the_nether"), "eidolonunchained.task.dimension"),
                new LabelCase(T.ritual("eu_examples:storm_rite", 1), "eidolonunchained.task.ritual"), new LabelCase(T.chant("eu_probe:chant", 1), "eidolonunchained.task.chant"),
                new LabelCase(T.craft("minecraft:stick", 1), "eidolonunchained.task.craft"), new LabelCase(T.xp(2), "eidolonunchained.task.xp"),
                new LabelCase(T.items("minecraft:bone", 8), "eidolonunchained.task.items"), new LabelCase(T.on("pickup"), "eidolonunchained.task.on"),
                new LabelCase(T.on("tame"), "eidolonunchained.task.on")))
            check(h, ResearchProbe.label(c.task()).getContents() instanceof TranslatableContents tc && tc.getKey().equals(c.key()), "label key " + c.key() + ", got " + ResearchProbe.label(c.task()).getContents());
        // count and the trigger a task listens for
        check(h, ResearchProbe.count(T.kill("minecraft:zombie", 5)) == 5 && ResearchProbe.count(T.biome("minecraft:plains")) == 1 && ResearchProbe.count(T.on("kill").count(9)) == 9, "task counts (default 1)");
        check(h, ResearchProbe.kind(T.xp(1)).equals("xp") && ResearchProbe.kind(T.items("minecraft:bone", 1)).equals("items") && ResearchProbe.kind(T.chant("eu_probe:chant", 1)).equals("chant"), "task kinds");
        h.succeed();
    }

    // ---- research: foundBy / discoveredBy / maxFound ----

    private static void researchFoundByOptions(GameTestHelper h) {
        var p = player(h);
        try {
            var gate = new AtomicBoolean(false);
            regResearch(h, research("eu_probe:found_a").stars(1).task(1, T.xp(1)).maxFound(3).foundBy("kill", C.entity("minecraft:glow_squid")), "eu_probe:found_a");   // maxFound before foundBy
            regResearch(h, research("eu_probe:found_b").stars(1).foundBy("kill", C.entity("minecraft:cod"), C.test(ctx -> gate.get())).maxFound(2), "eu_probe:found_b");   // after, and two conditions
            regResearch(h, research("eu_probe:found_d").stars(1).foundBy("kill", C.entity("minecraft:squid")), "eu_probe:found_d");                                    // the default: once
            regResearch(h, research("eu_probe:found_e").stars(1).foundBy("kill", C.entity("minecraft:pufferfish")).foundBy("kill", C.entity("minecraft:tropical_fish")), "eu_probe:found_e");
            regResearch(h, research("eu_probe:found_c").stars(1).discoveredBy("kill", C.entity("minecraft:salmon")), "eu_probe:found_c");
            for (var id : List.of("eu_probe:research/found_a/found_kill_0", "eu_probe:research/found_e/found_kill_0", "eu_probe:research/found_e/found_kill_1", "eu_probe:research/found_c/kill_0"))
                check(h, Discoveries.all().stream().anyMatch(d -> d.id().equals(rl(id))), "the builder declared the discovery " + id);

            killEvent(p, EntityType.GLOW_SQUID);
            check(h, notesOf(p, "eu_probe:found_a") == 0, "foundBy needs Notetaking Tools in the inventory");
            p.getInventory().add(new ItemStack(Registry.NOTETAKING_TOOLS.get(), 20));
            for (int i = 0; i < 4; i++) killEvent(p, EntityType.GLOW_SQUID);
            check(h, notesOf(p, "eu_probe:found_a") == 3, "maxFound(3) before foundBy: exactly 3 notes from 4 kills, got " + notesOf(p, "eu_probe:found_a"));
            check(h, EUGameTests.count(p, new ItemStack(Registry.NOTETAKING_TOOLS.get())) == 17, "each found notes used one tool");
            for (var s : p.getInventory().items)
                if (s.is(Registry.RESEARCH_NOTES.get())) check(h, s.getTag().getInt("stepsDone") == 0, "found notes start at step 0");
            killEvent(p, EntityType.COD);
            check(h, notesOf(p, "eu_probe:found_b") == 0, "a second condition that fails blocks the find");
            gate.set(true);
            for (int i = 0; i < 3; i++) killEvent(p, EntityType.COD);
            check(h, notesOf(p, "eu_probe:found_b") == 2, "maxFound(2) after foundBy: 2 notes from 3 kills, got " + notesOf(p, "eu_probe:found_b"));
            for (int i = 0; i < 3; i++) killEvent(p, EntityType.SQUID);
            check(h, notesOf(p, "eu_probe:found_d") == 1, "default maxFound: once per player, got " + notesOf(p, "eu_probe:found_d"));
            for (int i = 0; i < 2; i++) killEvent(p, EntityType.PUFFERFISH);
            for (int i = 0; i < 2; i++) killEvent(p, EntityType.TROPICAL_FISH);
            check(h, notesOf(p, "eu_probe:found_e") == 2, "each foundBy gives its own once: 2 notes, got " + notesOf(p, "eu_probe:found_e"));
            check(h, EUGameTests.count(p, new ItemStack(Registry.NOTETAKING_TOOLS.get())) == 20 - 3 - 2 - 1 - 2, "one tool per find, got " + EUGameTests.count(p, new ItemStack(Registry.NOTETAKING_TOOLS.get())));
            // discoveredBy: the research itself, no tools needed
            check(h, !KnowledgeUtil.knowsResearch(p, rl("eu_probe:found_c")), "not known yet");
            killEvent(p, EntityType.COD);
            check(h, !KnowledgeUtil.knowsResearch(p, rl("eu_probe:found_c")), "another kill does not grant it");
            killEvent(p, EntityType.SALMON);
            check(h, KnowledgeUtil.knowsResearch(p, rl("eu_probe:found_c")), "discoveredBy granted the research outright");
            check(h, notesOf(p, "eu_probe:found_c") == 0, "and no notes");
            h.succeed();
        } finally {
            purgeDiscoveries("eu_probe");
            leave(p);
        }
    }

    // ---- research: tracked tasks ----

    private static void researchTrackedTasks(GameTestHelper h) {
        var p = player(h);
        try {
            var done = new AtomicInteger();
            var biome = p.level().getBiome(p.blockPosition()).unwrapKey().orElseThrow().location();
            regResearch(h, research("eu_probe:tracked").stars(2)
                    .task(1, T.biome(biome.toString()))                                          // 0
                    .task(1, T.dimension("minecraft:overworld"))                                  // 1
                    .task(1, T.ritual("eu_examples:storm_rite", 2))                               // 2
                    .task(1, T.chant("eu_probe:fake_chant", 1))                                   // 3
                    .task(1, T.craft("minecraft:stick", 2))                                       // 4
                    .task(1, T.kill("#minecraft:skeletons", 1))                                   // 5
                    .task(1, T.on("pickup").when(ctx -> ctx.getItem().is(Items.DIAMOND)).when(C.always()).count(2)   // 6: two .when must both hold
                            .text("Gather two diamonds").icon("minecraft:diamond").onComplete(ctx -> done.incrementAndGet()))
                    .task(1, T.structure("eu_probe:nowhere")), "eu_probe:tracked");                // 7: never
            var notes = probeNotes(p, "eu_probe:tracked", 0);
            var later = probeNotes(p, "eu_probe:tracked", 1);   // a different step: nothing counts
            check(h, EUGameTests.progress(notes, 0).length == 0, "nothing counted yet");
            told(p);

            Consumer<EventContext> fire = ResearchEvents::track;
            fire.accept(new EventContext("biome").player(p).id(biome).with("biome", biome));
            fire.accept(new EventContext("biome_left").player(p).id(biome).with("biome", biome));
            var overworld = rl("minecraft:overworld");
            var nether = rl("minecraft:the_nether");
            fire.accept(new EventContext("dimension").player(p).id(nether).with("dimension", nether));
            fire.accept(new EventContext("dimension").player(p).id(overworld).with("dimension", overworld));
            var storm = STORM;
            for (int i = 0; i < 3; i++) fire.accept(new EventContext("ritual").player(p).id(i == 0 ? RENUNCIATION : storm).with("ritual", i == 0 ? RENUNCIATION : storm));   // 1 other, then 2 storm
            fire.accept(new EventContext("ritual").player(p).id(storm).with("ritual", storm));                                                                          // a third: past the count
            var chant = rl("eu_probe:fake_chant");
            fire.accept(new EventContext("chant").player(p).id(rl("eu_probe:other_chant")).with("chant", rl("eu_probe:other_chant")));
            fire.accept(new EventContext("chant").player(p).id(chant).with("chant", chant));
            fire.accept(new EventContext("craft").player(p).item(new ItemStack(Items.DIRT)).id(rl("minecraft:dirt")));
            for (int i = 0; i < 2; i++) fire.accept(new EventContext("craft").player(p).item(new ItemStack(Items.STICK)).id(rl("minecraft:stick")));
            killEvent(p, EntityType.COW);
            killEvent(p, EntityType.SKELETON);
            check(h, Arrays.equals(EUGameTests.progress(notes, 0), new int[]{1, 1, 2, 1, 2, 1, 0, 0}),
                    "progress per tracked task in script order, got " + Arrays.toString(EUGameTests.progress(notes, 0)));
            fire.accept(new EventContext("pickup").player(p).item(new ItemStack(Items.DIRT)).id(rl("minecraft:dirt")));
            check(h, EUGameTests.progress(notes, 0)[6] == 0, "a pickup of dirt fails the first .when");
            told(p);
            fire.accept(new EventContext("pickup").player(p).item(new ItemStack(Items.DIAMOND)).id(rl("minecraft:diamond")));
            check(h, EUGameTests.progress(notes, 0)[6] == 1 && done.get() == 0, "first diamond: 1/2, onComplete not yet");
            check(h, told(p).stream().anyMatch(l -> l.contains("Gather two diamonds 1/2")), ".text is the progress line (label 1/2)");
            fire.accept(new EventContext("pickup").player(p).item(new ItemStack(Items.DIAMOND)).id(rl("minecraft:diamond")));
            check(h, EUGameTests.progress(notes, 0)[6] == 2 && done.get() == 1, "second diamond completes the task: onComplete ran once");
            check(h, told(p).stream().anyMatch(l -> l.contains("Gather two diamonds 2/2") || l.contains("eidolonunchained.task.done")), "the done line");
            fire.accept(new EventContext("pickup").player(p).item(new ItemStack(Items.DIAMOND)).id(rl("minecraft:diamond")));
            check(h, EUGameTests.progress(notes, 0)[6] == 2 && done.get() == 1, "a third diamond counts for nothing and onComplete does not run again");
            check(h, !later.getTag().contains("eu_progress"), "notes at another step are not touched");
            // stale progress of another step is ignored; a shorter saved array (older notes) is padded
            notes.getTag().putInt("eu_step", 1);
            notes.getTag().putIntArray("eu_progress", new int[]{9, 9, 9, 9, 9, 9, 9, 9});
            fire.accept(new EventContext("dimension").player(p).id(overworld).with("dimension", overworld));
            check(h, Arrays.equals(EUGameTests.progress(notes, 0), new int[]{0, 1, 0, 0, 0, 0, 0, 0}), "progress saved for another step starts over, got " + Arrays.toString(EUGameTests.progress(notes, 0)));
            notes.getTag().putIntArray("eu_progress", new int[]{2});
            fire.accept(new EventContext("dimension").player(p).id(overworld).with("dimension", overworld));
            check(h, Arrays.equals(EUGameTests.progress(notes, 0), new int[]{2, 1, 0, 0, 0, 0, 0, 0}), "a shorter saved array is padded, got " + Arrays.toString(EUGameTests.progress(notes, 0)));
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** A set of tracked + xp + items tasks at Eidolon's table: every task must be done, hand-in tasks fire their onComplete on submit. */
    private static void researchTableTrackedSet(GameTestHelper h) {
        var p = player(h);
        ResearchTableContainer menu = null;
        try {
            var xpDone = new AtomicInteger();
            var itemsDone = new AtomicInteger();
            var contexts = new ArrayList<EventContext>();
            regResearch(h, research("eu_probe:table").stars(1)
                    .task(1, T.on("pickup").when(ctx -> ctx.getItem().is(Items.DIAMOND)))
                    .task(1, T.xp(2).onComplete(ctx -> {
                        xpDone.incrementAndGet();
                        contexts.add(ctx);
                    }))
                    .task(1, T.items("minecraft:bone", 1).onComplete(ctx -> itemsDone.incrementAndGet())), "eu_probe:table");
            var at = new BlockPos(4, 1, 2);
            h.setBlock(at, Registry.RESEARCH_TABLE.get());
            var table = (ResearchTableTileEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
            var notes = new ItemStack(Registry.RESEARCH_NOTES.get());
            notes.getOrCreateTag().putString("research", "eu_probe:table");
            notes.getOrCreateTag().putInt("stepsDone", 0);
            table.setItem(0, notes);
            menu = new ResearchTableContainer(0, p.getInventory(), table, table.dataAccess);
            check(h, menu.slots.size() == 39, "the items task adds one hand-in slot, got " + (menu.slots.size() - 38));
            menu.getSlot(38).set(new ItemStack(Items.BONE, 1));
            p.giveExperienceLevels(2);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 0, "the tracked task is not done: not submitted");
            setProgress(table.getItem(0), 0, 1);
            p.giveExperienceLevels(-1);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 0 && xpDone.get() == 0 && itemsDone.get() == 0, "1 of 2 levels: not submitted, no hand-in hook ran");
            p.giveExperienceLevels(1);
            menu.getSlot(38).set(ItemStack.EMPTY);
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 0, "no bone: not submitted");
            menu.getSlot(38).set(new ItemStack(Items.BONE, 1));
            menu.trySubmitGoal(p, 0);
            check(h, table.dataAccess.get(0) == 200 && p.experienceLevel == 0, "all three done: submitted, 2 levels paid, left " + p.experienceLevel);
            check(h, xpDone.get() == 1 && itemsDone.get() == 1, "the xp and items tasks' onComplete ran once each, got " + xpDone.get() + "/" + itemsDone.get());
            var ctx = contexts.get(0);
            check(h, ctx.getKind().equals("research_task") && "eu_probe:table".equals(ctx.getId()) && ctx.getPlayer() == p, "hand-in ctx: kind research_task, research id, the player: " + ctx);
            h.succeed();
        } finally {
            if (menu != null) menu.removed(p);
            leave(p);
        }
    }

    private static void researchLearnedHook(GameTestHelper h) {
        var p = player(h);
        try {
            var seen = new AtomicReference<EventContext>();
            var learned = regResearch(h, research("eu_probe:learned").stars(1).onResearchComplete(seen::set), "eu_probe:learned");
            regResearch(h, research("eu_probe:learned_bad").stars(1).onResearchComplete(ctx -> {
                throw new IllegalStateException("probe");
            }), "eu_probe:learned_bad");
            regResearch(h, research("eu_probe:learned_none").stars(1), "eu_probe:learned_none");
            KnowledgeUtil.grantResearch(p, learned);
            var ctx = seen.get();
            check(h, KnowledgeUtil.knowsResearch(p, rl("eu_probe:learned")) && ctx != null, "learned, and the hook ran");
            check(h, ctx.getKind().equals("research") && "eu_probe:learned".equals(ctx.getId()) && rl("eu_probe:learned").equals(ctx.idOf("research")) && ctx.getPlayer() == p,
                    "hook ctx: kind research, the research id, the player: " + ctx);
            KnowledgeUtil.grantResearch(p, Researches.find(rl("eu_probe:learned_bad")));
            check(h, KnowledgeUtil.knowsResearch(p, rl("eu_probe:learned_bad")), "a throwing onResearchComplete does not stop the research being learned");
            KnowledgeUtil.grantResearch(p, Researches.find(rl("eu_probe:learned_none")));
            check(h, KnowledgeUtil.knowsResearch(p, rl("eu_probe:learned_none")), "no hook: learned all the same");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    // ---- incense ----

    private static void incenseOptions(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 1, 2));
        var ages = new ArrayList<Integer>();
        try {
            var b = open(() -> EUApi.incense("eu_probe:inc_a")).item("minecraft:debug_stick").duration(30).color(0x336699).range(3)
                    .effect("minecraft:speed", 2).effect("minecraft:jump_boost", 1, 100).onTick((l, pos, age) -> ages.add(age));
            var err = register(b, EURegistry.Stage.INCENSE, "eu_probe:inc_a");
            check(h, err == null, "incense registers: " + err);
            var near = h.spawn(EntityType.PIG, new BlockPos(3, 1, 2));
            var far = h.spawn(EntityType.PIG, new BlockPos(6, 1, 7));
            level.setBlockAndUpdate(at, Registry.CENSER.get().defaultBlockState());
            var censer = (CenserTileEntity) level.getBlockEntity(at);
            use(censer, p, at, new ItemStack(Items.DEBUG_STICK));
            check(h, p.getMainHandItem().isEmpty(), "the censer took the incense item");
            use(censer, p, at, new ItemStack(Items.FLINT_AND_STEEL));
            check(h, censer.incense() instanceof IncenseBuilder.ScriptedIncense && level.getBlockState(at).getValue(BlockStateProperties.LIT), "lit with the scripted incense");
            var ritual = censer.incense();
            check(h, Math.abs(ritual.getRed() - 0x33 / 255f) < 1e-3 && Math.abs(ritual.getGreen() - 0x66 / 255f) < 1e-3 && Math.abs(ritual.getBlue() - 0x99 / 255f) < 1e-3, ".color(0x336699) is the flame colour");
            for (int i = 0; i < 29; i++) censer.tick();
            // effects once a second (age 20): everything living within range 3, nothing beyond
            var speed = p.getEffect(MobEffects.MOVEMENT_SPEED);
            var jump = p.getEffect(MobEffects.JUMP);
            check(h, speed != null && speed.getAmplifier() == 2 && speed.getDuration() <= 200 && speed.getDuration() > 150, "the player 2 blocks away: Speed III for the default 200 ticks, got " + speed);
            check(h, jump != null && jump.getAmplifier() == 1 && jump.getDuration() <= 100 && jump.getDuration() > 50, "and Jump Boost II for the given 100 ticks, got " + jump);
            check(h, near.hasEffect(MobEffects.MOVEMENT_SPEED) && near.hasEffect(MobEffects.JUMP), "a mob beside the censer is affected too (every living entity)");
            check(h, !far.hasEffect(MobEffects.MOVEMENT_SPEED) && !far.hasEffect(MobEffects.JUMP), ".range(3): a mob 5+ blocks away is not");
            // onTick: (level, pos, age) every tick while it burns, age = ticks burned
            check(h, ages.size() == 29 && ages.get(0) == 1 && ages.get(28) == 29, "onTick ran every tick with the age 1..29, got " + ages.size() + " " + ages);
            check(h, level.getBlockState(at).getValue(BlockStateProperties.LIT), "still burning before its duration");
            censer.tick();
            check(h, !level.getBlockState(at).getValue(BlockStateProperties.LIT), ".duration(30): the censer went out at age 30");
            check(h, ages.size() == 29, "no tick effects after it went out");
            h.succeed();
        } finally {
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            leave(p);
        }
    }

    private static void incenseTickError(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 1, 2));
        var calls = new AtomicInteger();
        try {
            var b = open(() -> EUApi.incense("eu_probe:inc_b")).item("minecraft:knowledge_book").duration(25).effect("minecraft:speed", 0).onTick((l, pos, age) -> {
                calls.incrementAndGet();
                throw new IllegalStateException("probe");
            });
            check(h, register(b, EURegistry.Stage.INCENSE, "eu_probe:inc_b") == null, "incense registers");
            level.setBlockAndUpdate(at, Registry.CENSER.get().defaultBlockState());
            var censer = (CenserTileEntity) level.getBlockEntity(at);
            use(censer, p, at, new ItemStack(Items.KNOWLEDGE_BOOK));
            use(censer, p, at, new ItemStack(Items.FLINT_AND_STEEL));
            check(h, censer.incense() instanceof IncenseBuilder.ScriptedIncense, "lit");
            for (int i = 0; i < 24; i++) censer.tick();   // a throwing onTick must not stop the censer or the effects
            check(h, calls.get() == 24, "the throwing onTick was called every tick, " + calls.get());
            var speed = p.getEffect(MobEffects.MOVEMENT_SPEED);
            check(h, speed != null && speed.getAmplifier() == 0, "the effect still reached the player, got " + speed);
            check(h, level.getBlockState(at).getValue(BlockStateProperties.LIT), "the censer still burns");
            h.succeed();
        } finally {
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            leave(p);
        }
    }

    private static void incenseBuilderChecks(GameTestHelper h) {
        // defaults: duration 800, range 10, flame colour (255, 128, 77)
        var d = open(() -> EUApi.incense("eu_probe:inc_d")).item("minecraft:structure_void").effect("minecraft:speed", 0);
        check(h, register(d, EURegistry.Stage.INCENSE, "eu_probe:inc_d") == null, "a minimal incense registers");
        var byItem = IncenseRegistry.getIncenseRitual(Items.STRUCTURE_VOID);
        check(h, byItem instanceof IncenseBuilder.ScriptedIncense && byItem == IncenseRegistry.getIncenseRitual(rl("eu_probe:inc_d")) || IncenseRegistry.getIncenseRitual(rl("eu_probe:inc_d")) instanceof IncenseBuilder.ScriptedIncense,
                "found by its item and by its id");
        try {
            var duration = IncenseRitual.class.getDeclaredField("maxDuration");
            duration.setAccessible(true);
            check(h, duration.getInt(byItem) == 800, "default duration 800, got " + duration.getInt(byItem));
            var range = IncenseBuilder.ScriptedIncense.class.getDeclaredMethod("range");
            range.setAccessible(true);
            check(h, (int) range.invoke(byItem) == 10, "default range 10, got " + range.invoke(byItem));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        check(h, Math.abs(byItem.getRed() - 1f) < 1e-3 && Math.abs(byItem.getGreen() - 128 / 255f) < 1e-3 && Math.abs(byItem.getBlue() - 77 / 255f) < 1e-3, "default flame colour (255, 128, 77)");
        // an incense of onTick alone is enough; the colour form with three channels
        var c = open(() -> EUApi.incense("eu_probe:inc_c")).item("minecraft:barrier").color(10, 20, 30).onTick((l, pos, age) -> {
        });
        check(h, register(c, EURegistry.Stage.INCENSE, "eu_probe:inc_c") == null && IncenseRegistry.getIncenseRitual(Items.BARRIER) instanceof IncenseBuilder.ScriptedIncense, "onTick alone registers");
        check(h, Math.abs(IncenseRegistry.getIncenseRitual(Items.BARRIER).getGreen() - 20 / 255f) < 1e-3, "color(r, g, b)");
        // validation
        var err = register(open(() -> EUApi.incense("eu_probe:iv_noitem")).effect("minecraft:speed", 0), EURegistry.Stage.INCENSE, "eu_probe:iv_noitem");
        check(h, has(err, "has no .item"), "no item: " + err);
        err = register(open(() -> EUApi.incense("eu_probe:iv_baditem")).item("eu_probe:nothing").effect("minecraft:speed", 0), EURegistry.Stage.INCENSE, "eu_probe:iv_baditem");
        check(h, has(err, "unknown item"), "unknown item: " + err);
        err = register(open(() -> EUApi.incense("eu_probe:iv_noeffect")).item("minecraft:light"), EURegistry.Stage.INCENSE, "eu_probe:iv_noeffect");
        check(h, has(err, "has no .effect"), "no effect and no onTick: " + err);
        err = register(open(() -> EUApi.incense("eu_probe:iv_dur")).item("minecraft:light").effect("minecraft:speed", 0).duration(0), EURegistry.Stage.INCENSE, "eu_probe:iv_dur");
        check(h, has(err, "duration must be positive"), "duration 0: " + err);
        err = register(open(() -> EUApi.incense("eu_probe:iv_effect")).item("minecraft:light").effect("eu_probe:nothing", 0), EURegistry.Stage.INCENSE, "eu_probe:iv_effect");
        check(h, has(err, "unknown effect"), "unknown effect: " + err);
        var scratch = open(() -> EUApi.incense("eu_probe:iv_scratch"));
        undeclare(EURegistry.Stage.INCENSE, "eu_probe:iv_scratch");
        check(h, thrown(() -> scratch.color(256, 0, 0)) instanceof IllegalArgumentException && thrown(() -> scratch.item("")) instanceof IllegalArgumentException
                && thrown(() -> scratch.effect("", 0)) instanceof IllegalArgumentException, "a colour channel above 255, a blank item id and a blank effect id are refused");
        check(h, thrown(() -> EUApi.incense("minecraft:x")) instanceof IllegalArgumentException, "incense('minecraft:x') must use the pack's namespace");
        h.succeed();
    }

    // ---- codex declarations ----

    private static void codexChapters(GameTestHelper h) {
        var codex = CodexApi.INSTANCE;
        var ids = List.of("ch_all", "ch_min", "ch_append", "ch_lim", "ch_nopage").stream().map(s -> rl("eu_probe:" + s)).toList();
        try {
            codex.chapter("eu_probe:ch_all").category("eu_probe:cat").title("eu_probe.t").icon("minecraft:book")
                    .titlePage("k.title").titlePage("k.title2", "minecraft:book").textPage("k.text").codePage("k.code").codePage("k.head", "k.code2")
                    .signPage("eu_probe:sign_a").signIndexPage("eu_probe:sign_a", "eu_probe:sign_b").craftingPage("minecraft:torch")
                    .craftingPage("minecraft:torch", "minecraft:torch_alt").worktablePage("eidolon:unholy_symbol").cruciblePage("eidolon:death_essence")
                    .smeltingPage("minecraft:iron_ingot", "minecraft:raw_iron").entityPage("minecraft:zombie").ritualPage("eu_probe:storm")
                    .chantPage("k.chant", "eu_probe:spell").at(2)
                    .order(-3).before("eu_probe:ch_min").after("eu_probe:ch_append").linkItems("minecraft:book", "minecraft:paper")
                    .requiresFact("eu_probe:fact").requiresResearch("eu_probe:research").requiresSign("eu_probe:sign_a").requiresDiscovery("eu_probe:discovery")
                    .requiresReputation("eidolon:light", 10);
            var all = CodexDecls.chapters().get(rl("eu_probe:ch_all"));
            check(h, all.titleKey.equals("eu_probe.t") && all.icon.equals("minecraft:book") && all.category.equals(rl("eu_probe:cat")) && all.appendTo == null, "title, icon, category");
            var kinds = all.pages.stream().map(CodexDecls.PageDecl::kind).toList();
            check(h, kinds.equals(List.of("title", "title_item", "text", "code", "code_titled", "sign", "sign_index", "crafting", "crafting_recipe", "worktable", "crucible",
                    "smelting", "entity", "ritual", "chant")), "page kinds in builder order, got " + kinds);
            check(h, all.pages.get(0).args().equals(List.of("k.title")) && all.pages.get(1).args().equals(List.of("k.title2", "minecraft:book"))
                    && all.pages.get(4).args().equals(List.of("k.head", "k.code2")) && all.pages.get(6).args().equals(List.of("eu_probe:sign_a", "eu_probe:sign_b"))
                    && all.pages.get(8).args().equals(List.of("minecraft:torch", "minecraft:torch_alt")) && all.pages.get(11).args().equals(List.of("minecraft:iron_ingot", "minecraft:raw_iron"))
                    && all.pages.get(14).args().equals(List.of("k.chant", "eu_probe:spell")), "page arguments");
            check(h, all.pages.get(14).at == 2 && all.pages.get(13).at == null, ".at(2) positions the last page only");
            check(h, all.pages.get(12).entity != null && all.pages.get(12).entity.equals(CodexDecls.EntityOptions.DEFAULT), "entityPage(id) with no options: Eidolon's defaults");
            check(h, all.order == 0 && all.before.equals(rl("eu_probe:ch_min")) && all.after.equals(rl("eu_probe:ch_append")), "order(-3) clamps to 0, before, after");
            check(h, all.linkItems.equals(List.of(rl("minecraft:book"), rl("minecraft:paper"))), "linkItems");
            check(h, all.requiredFacts.equals(List.of(rl("eu_probe:fact"))) && all.requiredResearch.equals(List.of(rl("eu_probe:research"))) && all.requiredSigns.equals(List.of(rl("eu_probe:sign_a")))
                    && all.requiredDiscoveries.equals(List.of(rl("eu_probe:discovery"))) && all.requiredReputation.equals(List.of(new CodexDecls.ReputationRequirement(LIGHT, 10))), "every lock kind recorded");
            check(h, all.locked(), "locked() once any requirement exists");
            check(h, CodexDecls.isPlaced(rl("eu_probe:sign_a")) && CodexDecls.isPlaced(rl("eu_probe:sign_b")) && !CodexDecls.isPlaced(rl("eu_probe:sign_other")), "signIndexPage marks its signs as placed");

            codex.chapter("eu_probe:ch_min").textPage("k.one");
            var min = CodexDecls.chapters().get(rl("eu_probe:ch_min"));
            check(h, min.titleKey.equals("eu_probe.codex.chapter.ch_min") && min.category == null && min.appendTo == null && min.icon == null && min.order == null
                    && min.before == null && min.after == null && !min.locked() && min.linkItems.isEmpty(), "defaults: title key from the id, nothing else set, not locked");
            codex.chapter("eu_probe:ch_min").textPage("k.two").at(-5);
            check(h, min.pages.size() == 2 && codex.chapter("eu_probe:ch_min") != null && CodexDecls.chapters().get(rl("eu_probe:ch_min")) == min, "chapter(id) again continues the same chapter");
            check(h, min.pages.get(1).at == 0, "at(-5) clamps to 0");
            codex.chapter("eu_probe:ch_append").appendTo("eidolon:signs_index").signPage("eu_probe:sign_c");
            var app = CodexDecls.chapters().get(rl("eu_probe:ch_append"));
            check(h, app.appendTo.equals(rl("eidolon:signs_index")) && app.category == null, "appendTo");
            // refusals
            var lim = codex.chapter("eu_probe:ch_lim");
            check(h, thrown(() -> lim.signIndexPage()) instanceof IllegalArgumentException && thrown(() -> lim.signIndexPage("a:1", "a:2", "a:3", "a:4", "a:5", "a:6", "a:7")) instanceof IllegalArgumentException, "signIndexPage takes 1 to 6 signs");
            check(h, thrown(() -> lim.signIndexPage("a:1", "a:2", "a:3", "a:4", "a:5", "a:6")) == null, "six signs are fine");
            check(h, thrown(() -> codex.chapter("eu_probe:ch_nopage").at(1)) instanceof IllegalStateException, ".at() before any page is refused");
            check(h, CodexDecls.chapters().get(rl("eu_probe:ch_nopage")).pages.isEmpty(), "and adds nothing");
            for (var bad : List.of("minecraft:x", "eidolon:x", ""))
                check(h, thrown(() -> codex.chapter(bad)) instanceof IllegalArgumentException, "chapter('" + bad + "') must use the pack's namespace");
            // hidden signs, targets
            CodexDecls.hideSign(rl("eu_probe:hidden_sign"));
            check(h, CodexDecls.isHidden(rl("eu_probe:hidden_sign")) && !CodexDecls.isHidden(rl("eu_probe:sign_a")), "hideSign / isHidden");
            var targets = codex.eidolonTargets();
            check(h, targets.size() == 12 && targets.containsAll(List.of("eidolon:nature", "eidolon:rituals", "eidolon:artifice", "eidolon:theurgy", "eidolon:signs", "eidolon:spells",
                    "eidolon:nature_index", "eidolon:rituals_index", "eidolon:artifice_index", "eidolon:theurgy_index", "eidolon:signs_index", "eidolon:spells_index")), "eidolonTargets lists the 6 categories and 6 index chapters");
            h.succeed();
        } finally {
            for (var id : ids) CodexDecls.chapters().remove(id);
        }
    }

    private static void codexEntityOptions(GameTestHelper h) {
        var id = rl("eu_probe:ch_entity");
        try {
            var chapter = CodexApi.INSTANCE.chapter(id.toString());
            var decl = CodexDecls.chapters().get(id);
            chapter.entityPage("minecraft:zombie", opts("text", "k.t"));
            check(h, decl.pages.get(0).entity.equals(new CodexDecls.EntityOptions(1, null, -30, null, null, false, null, "k.t", false)), "text only: Eidolon's own bestiary page, no GeckoLib options");
            chapter.entityPage("minecraft:zombie", opts("scale", 2, "arrivalScale", 0.5, "rotate", 10, "animation", "a", "then", "b", "hideBelowGround", true, "hideBehind", 3, "text", "k.t"));
            check(h, decl.pages.get(1).entity.equals(new CodexDecls.EntityOptions(2.0, 0.5, 10.0, "a", "b", true, 3.0, "k.t", true)), "every option read, GeckoLib options flagged");
            chapter.entityPage("minecraft:zombie", opts("rotate", 45));
            check(h, decl.pages.get(2).entity.geckoOptions() && decl.pages.get(2).entity.rotate() == 45 && decl.pages.get(2).entity.scale() == 1, "rotate alone: flagged, scale default 1");
            int pages = decl.pages.size();
            record Bad(Map<String, Object> options, String part) {
            }
            for (var bad : List.of(new Bad(opts("bogus", 1), "unknown option 'bogus'"), new Bad(opts("scale", 0), "scales must be > 0"), new Bad(opts("arrivalScale", -1, "animation", "a"), "scales must be > 0"),
                    new Bad(opts("then", "idle"), "need an 'animation'"), new Bad(opts("arrivalScale", 0.5), "need an 'animation'"), new Bad(opts("scale", "big"), "must be a number"),
                    new Bad(opts("hideBelowGround", "yes"), "must be true or false"))) {
                var t = thrown(() -> chapter.entityPage("minecraft:zombie", bad.options()));
                check(h, t instanceof IllegalArgumentException && has(t.getMessage(), bad.part()), "entityPage " + bad.options() + " -> " + bad.part() + ", got " + t);
            }
            check(h, decl.pages.size() == pages, "a refused entityPage adds no page");
            h.succeed();
        } finally {
            CodexDecls.chapters().remove(id);
        }
    }

    private static void codexCategories(GameTestHelper h) {
        var codex = CodexApi.INSTANCE;
        var ids = List.of(rl("eu_probe:cat_full"), rl("eu_probe:cat_min"), rl("eu_probe:cat_packed"));
        try {
            codex.category("eu_probe:cat_full").name("k.cat").icon("minecraft:wither_skeleton_skull").color(1, 2, 3).order(-1).before("eu_probe:cat_min").after("eu_probe:cat_packed")
                    .entry("eu_probe:one").entry("eu_probe:two");
            var full = CodexDecls.categories().get(rl("eu_probe:cat_full"));
            check(h, full.nameKey.equals("k.cat") && full.icon.equals("minecraft:wither_skeleton_skull") && full.color == Ids.rgb(1, 2, 3), "name, icon, colour(r, g, b)");
            check(h, full.order == 0 && full.before.equals(rl("eu_probe:cat_min")) && full.after.equals(rl("eu_probe:cat_packed")), "order(-1) clamps to 0, before, after");
            check(h, full.entries.equals(List.of(rl("eu_probe:one"), rl("eu_probe:two"))), "entries in order");
            codex.category("eu_probe:cat_packed").color(0x6FF5D8);
            check(h, CodexDecls.categories().get(rl("eu_probe:cat_packed")).color == Ids.rgb(0x6FF5D8), "colour(packed)");
            codex.category("eu_probe:cat_min");
            var min = CodexDecls.categories().get(rl("eu_probe:cat_min"));
            check(h, min.nameKey.equals("eu_probe.codex.category.cat_min") && min.icon.equals("minecraft:book") && min.color == 0xFFFFFFFF && min.order == null
                    && min.before == null && min.after == null && min.entries.isEmpty(), "defaults: name key from the id, a book, white, no order");
            codex.category("eu_probe:cat_min").entry("eu_probe:x");
            check(h, CodexDecls.categories().get(rl("eu_probe:cat_min")) == min && min.entries.size() == 1, "category(id) again continues the same category");
            check(h, thrown(() -> codex.category("minecraft:x")) instanceof IllegalArgumentException && thrown(() -> codex.category("eidolon:x")) instanceof IllegalArgumentException, "category ids use the pack's namespace");
            check(h, thrown(() -> codex.category("eu_probe:cat_min").color(300, 0, 0)) instanceof IllegalArgumentException, "colour channels above 255 are refused");
            h.succeed();
        } finally {
            for (var id : ids) CodexDecls.categories().remove(id);
        }
    }

    /** The example pack's startup scripts reached the declaration maps (both sides run them). */
    private static void codexExamples(GameTestHelper h) {
        var chapters = CodexDecls.chapters();
        var necromancy = CodexDecls.categories().get(rl("eu_examples:necromancy"));
        check(h, necromancy != null && necromancy.icon.equals("minecraft:wither_skeleton_skull") && necromancy.color == Ids.rgb(111, 245, 216) && !necromancy.entries.isEmpty(), "the necromancy category");
        var deepDark = CodexDecls.categories().get(rl("eu_examples:deep_dark"));
        check(h, rl("eu_examples:scripture_of_the_apostle").equals(necromancy.book) && deepDark != null && rl("eu_examples:scripture_of_the_deep").equals(deepDark.book)
                && deepDark.entries.contains(rl("eu_examples:eldritch_deity_lore")), "each new god's tab is in its own codex book");
        check(h, CodexDecls.categories().get(rl("eu_examples:player_intro")).book == null, "the Player Intro stays in the standard codex");
        var mock = h.makeMockPlayer();
        check(h, thrown(() -> com.bluelotuscoding.eidolonunchained.api.codex.CodexApi.INSTANCE.openBook(mock, "eu_examples:scripture_of_the_apostle")) == null, "openBook accepts a declared book");
        check(h, thrown(() -> com.bluelotuscoding.eidolonunchained.api.codex.CodexApi.INSTANCE.openBook(mock, "eu_examples:no_such_book")) instanceof IllegalArgumentException, "openBook refuses a book no tab is in");
        check(h, net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(rl("eu_examples:scripture_of_the_apostle")) && net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(rl("eu_examples:scripture_of_the_deep")), "the book items are KubeJS items");
        check(h, CodexDecls.categories().values().stream().anyMatch(c -> rl("eu_examples:dev_tutorial").equals(c.before)), "a category placed .before the dev tab");
        check(h, chapters.get(rl("eu_examples:pantheon")) != null && rl("eidolon:theurgy").equals(chapters.get(rl("eu_examples:pantheon")).category), "pantheon is listed in Eidolon's theurgy category");
        check(h, chapters.values().stream().anyMatch(c -> rl("eu_examples:signs").equals(c.appendTo)), "a chapter appended to an existing one");
        check(h, chapters.values().stream().anyMatch(c -> c.requiredFacts.contains(rl("eu_examples:guide_pledged")) && c.locked()), "a fact-locked chapter");
        check(h, chapters.values().stream().anyMatch(c -> c.linkItems.contains(rl("eu_examples:grave_incense"))), "linkItems from the example");
        check(h, chapters.values().stream().anyMatch(c -> !c.requiredDiscoveries.isEmpty()), "a discovery-locked chapter");
        check(h, chapters.values().stream().anyMatch(c -> c.pages.stream().anyMatch(pg -> pg.kind().equals("entity"))), "an entity page");
        check(h, chapters.values().stream().anyMatch(c -> c.pages.stream().anyMatch(pg -> pg.kind().equals("code"))) && chapters.values().stream().anyMatch(c -> c.pages.stream().anyMatch(pg -> pg.kind().equals("ritual"))), "code and ritual pages");
        h.succeed();
    }

    // ---- helpers ----

    private static boolean scripted(ResourceLocation id) {
        return id.getPath().startsWith("kjs/");   // KubeJS names script recipes without an .id() '<type ns>:kjs/...'
    }

    private static Item item(String id) {
        return ForgeRegistries.ITEMS.getValue(rl(id));
    }

    private static Recipe<?> recipe(GameTestHelper h, String id) {
        return h.getLevel().getRecipeManager().byKey(rl(id)).orElse(null);
    }

    private static JsonObject json(RitualRecipe r) {
        return r.asRecipe().getAsJsonObject();
    }

    private static void setProgress(ItemStack notes, int step, int count) {
        notes.getOrCreateTag().putInt("eu_step", step);
        notes.getOrCreateTag().putIntArray("eu_progress", new int[]{count});
    }

    private static void aside(GameTestHelper h, ServerPlayer p) {
        var at = h.absolutePos(ASIDE);
        p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    private static void use(CenserTileEntity censer, ServerPlayer p, BlockPos at, ItemStack held) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        censer.onActivated(censer.getBlockState(), at, p, InteractionHand.MAIN_HAND);
    }

    /** The brazier in the middle of the area with this reagent, lit. */
    private static BrazierTileEntity brazier(GameTestHelper h, ItemStack reagent) {
        var at = h.absolutePos(BRAZIER);
        h.getLevel().setBlockAndUpdate(at, Registry.BRAZIER.get().defaultBlockState());
        var b = (BrazierTileEntity) h.getLevel().getBlockEntity(at);
        b.setItem(0, reagent.copy());
        b.startBurning();
        return b;
    }

    /** Stone hands around the brazier holding these items (placed the way a player does). */
    private static void hands(GameTestHelper h, ServerPlayer p, ItemStack... items) {
        for (int i = 0; i < items.length; i++) {
            var at = h.absolutePos(HANDS.get(i));
            if (!(h.getLevel().getBlockEntity(at) instanceof HandTileEntity))
                h.getLevel().setBlockAndUpdate(at, Registry.STONE_HAND.get().defaultBlockState());
            var hand = (HandTileEntity) h.getLevel().getBlockEntity(at);
            p.setItemInHand(InteractionHand.MAIN_HAND, items[i].copy());
            hand.onActivated(hand.getBlockState(), at, p, InteractionHand.MAIN_HAND);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            check(h, ItemStack.isSameItem(hand.provide(), items[i]), "pedestal " + HANDS.get(i) + " holds " + items[i]);
        }
    }

    private static HandTileEntity hand(GameTestHelper h, BlockPos rel) {
        return (HandTileEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
    }

    private static void tick(BrazierTileEntity b, int ticks) {
        for (int i = 0; i < ticks; i++) b.tick();
    }

    private static net.minecraft.nbt.CompoundTag saved(BrazierTileEntity b) {
        return b.saveWithoutMetadata();
    }
}
