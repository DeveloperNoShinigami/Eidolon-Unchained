package com.bluelotuscoding.eidolonunchained.kubejs;

import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.BooleanComponent;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentBuilderMap;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import dev.latvian.mods.kubejs.util.TinyMap;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * Timing rule T2 (D26): sign sequences are Eidolon recipes, and these schemas let server scripts create them without a
 * datapack. Each schema's fields are exactly what the matching Eidolon serializer reads (Repraised 0.3.13):
 * <ul>
 *   <li>{@code eidolon:chant}: {@code signs[]} — {@code ChantRecipe.Serializer}</li>
 *   <li>{@code eidolon:command_chant}: {@code signs[]}, {@code commands[]}, {@code mana_cost} — {@code CommandChantRecipe.Serializer}</li>
 *   <li>{@code eidolon:conversion_chant}: {@code signs[]}, {@code mana_cost} — {@code BaseConversionChantRecipe.Serializer}</li>
 *   <li>{@code eidolon:chant_conversion}: {@code input}, {@code output}, {@code min_devotion}, {@code conversion_cost}, {@code deity} — {@code ChantConversionRecipe.Serializer}</li>
 * </ul>
 * For the three chant types the recipe id <em>is</em> the spell id ({@code ChantRecipe.getChant()} = {@code Spells.find(id)}),
 * so the first script argument is the spell id and {@link ChantRecipeJS} uses it as the recipe id.
 */
public final class EURecipeSchemas {
    /** Optional so KubeJS can also parse Eidolon's own chant recipes (which carry no "spell": their id is the spell). */
    public static final RecipeKey<String> SPELL = StringComponent.ID.key("spell").optional("");
    public static final RecipeKey<String[]> SIGNS = StringComponent.ID.asArray().key("signs");
    public static final RecipeKey<String[]> COMMANDS = StringComponent.NON_BLANK.asArray().key("commands");
    public static final RecipeKey<Integer> MANA_COST = NumberComponent.INT.key("mana_cost").optional(0);
    public static final RecipeKey<InputItem> INPUT = ItemComponents.INPUT.key("input");
    public static final RecipeKey<OutputItem> OUTPUT = ItemComponents.OUTPUT.key("output");
    public static final RecipeKey<Float> MIN_DEVOTION = NumberComponent.FLOAT.key("min_devotion").optional(0f);
    public static final RecipeKey<Float> CONVERSION_COST = NumberComponent.FLOAT.key("conversion_cost").optional(-1f);
    public static final RecipeKey<String> DEITY = StringComponent.ID.key("deity").optional("");

    public static final RecipeSchema CHANT = new RecipeSchema(ChantRecipeJS.class, ChantRecipeJS::new, SPELL, SIGNS)
            .constructor(SPELL, SIGNS);
    public static final RecipeSchema COMMAND_CHANT = new RecipeSchema(ChantRecipeJS.class, ChantRecipeJS::new, SPELL, SIGNS, COMMANDS, MANA_COST)
            .constructor(SPELL, SIGNS, COMMANDS)
            .constructor(SPELL, SIGNS, COMMANDS, MANA_COST);
    public static final RecipeSchema CONVERSION_CHANT = new RecipeSchema(ChantRecipeJS.class, ChantRecipeJS::new, SPELL, SIGNS, MANA_COST)
            .constructor(SPELL, SIGNS)
            .constructor(SPELL, SIGNS, MANA_COST);
    public static final RecipeSchema CHANT_CONVERSION = new RecipeSchema(OUTPUT, INPUT, MIN_DEVOTION, CONVERSION_COST, DEITY)
            .uniqueOutputId(OUTPUT)
            .constructor(OUTPUT, INPUT)
            .constructor(OUTPUT, INPUT, MIN_DEVOTION, CONVERSION_COST, DEITY);

    // Ritual recipes (RitualRecipe.getPedestalItems: every item list is a JSON array of ingredients; the reagent too).
    public static final RecipeKey<String> RITUAL = StringComponent.ID.key("ritual");
    public static final RecipeKey<InputItem[]> REAGENT = ItemComponents.INPUT.asArray().key("reagent");   // Eidolon reads it with getAsJsonArray
    public static final RecipeKey<InputItem[]> PEDESTAL_ITEMS = ItemComponents.INPUT.asArray().key("pedestalItems").optional(new InputItem[0]).alwaysWrite();
    public static final RecipeKey<InputItem[]> FOCUS_ITEMS = ItemComponents.INPUT.asArray().key("focusItems").optional(new InputItem[0]).alwaysWrite();
    public static final RecipeKey<InputItem[]> INVARIANT_ITEMS = ItemComponents.INPUT.asArray().key("invariantItems").optional(new InputItem[0]);
    public static final RecipeKey<Float> HEALTH = NumberComponent.FLOAT.key("healthRequirement").optional(0f);
    public static final RecipeKey<Boolean> KEEP_NBT = BooleanComponent.BOOLEAN.key("keepNbtOfReagent").optional(false);

    /** {@code eidolon:ritual_brazier}: reagent + pedestal/focus items trigger a registered ritual ({@code GenericRitualRecipe.Serializer}). */
    public static final RecipeSchema RITUAL_BRAZIER = new RecipeSchema(RitualRecipeJS.class, RitualRecipeJS::new, RITUAL, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH, INVARIANT_ITEMS)
            .constructor(RITUAL, REAGENT)
            .constructor(RITUAL, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS)
            .constructor(RITUAL, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH)
            .constructor(RITUAL, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH, INVARIANT_ITEMS);
    /** {@code eidolon:ritual_brazier_crafting}: Eidolon's crafting ritual ({@code ItemRitualRecipe.Serializer}). */
    public static final RecipeSchema RITUAL_BRAZIER_CRAFTING = new RecipeSchema(OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH, KEEP_NBT)
            .uniqueOutputId(OUTPUT)
            .constructor(OUTPUT, REAGENT)
            .constructor(OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS)
            .constructor(OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH, KEEP_NBT);

    // The other ritual types: same base, their own output (SummonRitualRecipe / CommandRitualRecipe / LocationRitualRecipe.Serializer).
    public static final RecipeKey<String> ENTITY = StringComponent.ID.key("entity");
    public static final RecipeKey<Integer> COUNT = NumberComponent.INT.key("count").optional(1);
    /** {@code output: {entity, count}}; a plain string in scripts is the entity id. */
    public static final RecipeKey<RecipeComponentBuilderMap> SUMMON_OUTPUT = RecipeComponent.builder(ENTITY, COUNT)
            .mapIn(o -> o instanceof CharSequence c ? Map.of("entity", c.toString()) : o).key("output");
    /** {@code output: {structure}}: a structure tag id (no '#'), e.g. {@code minecraft:village}. */
    public static final RecipeKey<String> STRUCTURE = StringComponent.ID.key("structure");
    public static final RecipeKey<RecipeComponentBuilderMap> LOCATION_OUTPUT = RecipeComponent.builder(STRUCTURE)
            .mapIn(o -> o instanceof CharSequence c ? Map.of("structure", c.toString()) : o).key("output");
    /** Eidolon also reads a single {@code command}; scripts may pass one string or a list. */
    public static final RecipeKey<String[]> RITUAL_COMMANDS = StringComponent.NON_BLANK.asArrayOrSelf().key("commands").alt("command");
    public static final RecipeKey<Integer> COLOR = NumberComponent.INT.key("color");
    public static final RecipeKey<String> SYMBOL = StringComponent.ID.key("symbol").optional("");

    /** {@code eidolon:ritual_brazier_summoning}: summons {@code count} of an entity. Recipe id: {@code <ns>:summon_<path>} of the entity, like Eidolon's own. */
    public static final RecipeSchema RITUAL_BRAZIER_SUMMONING = new RecipeSchema(SummonRitualRecipeJS.class, SummonRitualRecipeJS::new, SUMMON_OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH)
            .constructor(SUMMON_OUTPUT, REAGENT)
            .constructor(SUMMON_OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS);
    /** {@code eidolon:ritual_brazier_command}: runs commands; {@code color} is the ritual's colour (int). Needs {@code .id(...)}. */
    public static final RecipeSchema RITUAL_BRAZIER_COMMAND = new RecipeSchema(CommandRitualRecipeJS.class, CommandRitualRecipeJS::new, RITUAL_COMMANDS, COLOR, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH, SYMBOL)
            .constructor(RITUAL_COMMANDS, COLOR, REAGENT)
            .constructor(RITUAL_COMMANDS, COLOR, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS);
    /** {@code eidolon:ritual_brazier_location}: points to the nearest structure of a tag. Recipe id: {@code <ns>:locate_<path>} of the tag. */
    public static final RecipeSchema RITUAL_BRAZIER_LOCATION = new RecipeSchema(LocationRitualRecipeJS.class, LocationRitualRecipeJS::new, LOCATION_OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS, HEALTH)
            .constructor(LOCATION_OUTPUT, REAGENT)
            .constructor(LOCATION_OUTPUT, REAGENT, PEDESTAL_ITEMS, FOCUS_ITEMS);

    // Crafting stations (CrucibleRecipe / WorktableRecipe / DyeRecipe / ForagingRecipe.Serializer).
    public static final RecipeKey<OutputItem> RESULT = ItemComponents.OUTPUT.key("result");
    /** One crucible step: the items to throw in, then how many stirs (Eidolon: absent = 0). */
    public static final RecipeKey<RecipeComponentBuilderMap[]> STEPS = RecipeComponent.builder(
            ItemComponents.INPUT.asArray().key("items").optional(new InputItem[0]),
            NumberComponent.INT.key("stirs").optional(0)).asArray().key("steps");
    public static final RecipeKey<String[]> PATTERN = StringComponent.ANY.asArray().key("pattern");
    public static final RecipeKey<String> REAGENTS = StringComponent.ANY.key("reagents");
    public static final RecipeKey<TinyMap<Character, InputItem>> KEY = ItemComponents.INPUT.asPatternKey().key("key");
    public static final RecipeKey<InputItem[]> INGREDIENTS = ItemComponents.INPUT.asArray().key("ingredients");
    public static final RecipeKey<InputItem> BLOCK = ItemComponents.INPUT.key("block");

    /** {@code crucible(result, [{items: [...], stirs: 1}, ...])} */
    public static final RecipeSchema CRUCIBLE = new RecipeSchema(RESULT, STEPS).uniqueOutputId(RESULT).constructor(RESULT, STEPS);
    /** {@code worktable(result, ['abc', 'def', 'ghi'], 'wxyz', {a: ...})}: 3x3 pattern + 4 reagent slots, both keyed by {@code key}; space = empty. Each key is one item or '#tag' (Eidolon reads a key as one ingredient, so a list of items fails to load: use a tag). */
    public static final RecipeSchema WORKTABLE = new RecipeSchema(RESULT, PATTERN, REAGENTS, KEY).uniqueOutputId(RESULT).constructor(RESULT, PATTERN, REAGENTS, KEY);
    /** {@code dye(result, ingredients)}: Eidolon's dyeing recipe (the result keeps the dyed item's NBT and takes the dye colour). */
    public static final RecipeSchema DYE = new RecipeSchema(RESULT, INGREDIENTS).uniqueOutputId(RESULT).constructor(RESULT, INGREDIENTS);
    /** {@code athame_foraging(output, block)}: cutting the block with an athame drops the output. */
    public static final RecipeSchema ATHAME_FORAGING = new RecipeSchema(OUTPUT, BLOCK).uniqueOutputId(OUTPUT).constructor(OUTPUT, BLOCK);

    // Scripted imbue / protect recipes (ImbueRecipe.Serializer): the chant, what the centre item must match, shard slots.
    /** Optional so KubeJS can also parse the two generic recipes this mod ships (no chant: read from the scroll). */
    public static final RecipeKey<String> CHANT_ID = StringComponent.ID.key("chant").optional("");
    public static final RecipeKey<InputItem> WEAPON = ItemComponents.INPUT.key("weapon").optional(InputItem.EMPTY);   // left out: not written (any weapon)
    public static final RecipeKey<Integer> SHARDS = NumberComponent.INT.key("shards").optional(-1);   // left out: not written (alwaysWrite gave 0 = free), so -1 = the chant's own cost

    /**
     * {@code event.recipes.eidolonunchained.imbue('mypack:call_storm', '#minecraft:swords', 2)}: at the worktable, an item the
     * ingredient matches in the centre + the written scroll of that chant in a reagent slot (Eidolon's way) + that many
     * soul shard slots → the same item with the chant. {@code shards} -1 = the chant's own cost. A weapon a scripted
     * recipe names is taken out of the generic scroll recipe: another chant's scroll does nothing on it.
     */
    public static final RecipeSchema IMBUE = new RecipeSchema(CHANT_ID, WEAPON, SHARDS)
            .uniqueId(r -> {
                var w = r.getValue(WEAPON);
                String weapon = "any";
                if (w != null && !w.isEmpty()) {
                    var json = w.ingredient.toJson();
                    if (json.isJsonObject() && json.getAsJsonObject().has("item")) weapon = json.getAsJsonObject().get("item").getAsString();
                    else if (json.isJsonObject() && json.getAsJsonObject().has("tag")) weapon = "tag_" + json.getAsJsonObject().get("tag").getAsString();
                    else weapon = Integer.toHexString(json.toString().hashCode());
                }
                return (r.getValue(CHANT_ID) + "_" + weapon).replaceAll("[^a-z0-9_./-]", "_");
            })
            .constructor(CHANT_ID)
            .constructor(CHANT_ID, WEAPON)
            .constructor(CHANT_ID, WEAPON, SHARDS);

    private EURecipeSchemas() {
    }

    public static void register(RegisterRecipeSchemasEvent event) {
        event.namespace("eidolonunchained")
                .register("imbue", IMBUE)
                .register("protect", IMBUE);
        event.namespace("eidolon")
                .register("chant", CHANT)
                .register("command_chant", COMMAND_CHANT)
                .register("conversion_chant", CONVERSION_CHANT)
                .register("chant_conversion", CHANT_CONVERSION)
                .register("ritual_brazier", RITUAL_BRAZIER)
                .register("ritual_brazier_crafting", RITUAL_BRAZIER_CRAFTING)
                .register("ritual_brazier_summoning", RITUAL_BRAZIER_SUMMONING)
                .register("ritual_brazier_command", RITUAL_BRAZIER_COMMAND)
                .register("ritual_brazier_location", RITUAL_BRAZIER_LOCATION)
                .register("crucible", CRUCIBLE)
                .register("worktable", WORKTABLE)
                .register("dye", DYE)
                .register("athame_foraging", ATHAME_FORAGING);
    }

    /**
     * A {@code ritual_brazier} recipe whose id is the ritual id it names ({@code mypack:storm_rite}), like chant recipes.
     * Without this KubeJS would name it {@code eidolon:kjs/...}, and Eidolon's codex {@code RitualPage} rewrites every
     * {@code eidolon:} recipe id to {@code eidolon:rituals/...}, so a codex ritual page could never find it.
     * {@code .id(...)} still overrides it (e.g. two recipes for one ritual). Subclasses name the id for the other ritual types.
     */
    public static class RitualRecipeJS extends RecipeJS {
        protected String ritualId() {
            return getValue(RITUAL);
        }

        @Override
        public ResourceLocation getOrCreateId() {
            if (id == null) {
                var ritual = ritualId();
                if (ritual != null && ResourceLocation.isValidResourceLocation(ritual) && !ritual.startsWith("eidolon:")) id = new ResourceLocation(ritual);
            }
            return super.getOrCreateId();
        }
    }

    /** {@code minecraft:skeleton} -> {@code minecraft:summon_skeleton} (Eidolon's own summon recipes are {@code eidolon:summon_<entity>}). */
    public static class SummonRitualRecipeJS extends RitualRecipeJS {
        @Override
        protected String ritualId() {
            var out = getValue(SUMMON_OUTPUT);
            return out == null ? null : prefixed((String) out.get(ENTITY), "summon_");
        }

        public SummonRitualRecipeJS count(int count) {
            var out = getValue(SUMMON_OUTPUT);
            out.put(COUNT, count);
            setValue(SUMMON_OUTPUT, out);
            return this;
        }
    }

    /** {@code minecraft:village} -> {@code minecraft:locate_village}. */
    public static class LocationRitualRecipeJS extends RitualRecipeJS {
        @Override
        protected String ritualId() {
            var out = getValue(LOCATION_OUTPUT);
            return out == null ? null : prefixed((String) out.get(STRUCTURE), "locate_");
        }
    }

    /** A command ritual has nothing to name it after: the script gives {@code .id('mypack:my_rite')}. */
    public static class CommandRitualRecipeJS extends RitualRecipeJS {
        @Override
        protected String ritualId() {
            return null;
        }

        @Override
        public ResourceLocation getOrCreateId() {
            if (id == null) ConsoleJS.SERVER.error("eidolon:ritual_brazier_command needs .id('mypack:my_rite') so a codex ritual page can find it: " + json);
            return super.getOrCreateId();
        }
    }

    private static String prefixed(String id, String prefix) {
        if (id == null || !ResourceLocation.isValidResourceLocation(id)) return null;
        var rl = new ResourceLocation(id);
        return rl.getNamespace() + ":" + prefix + rl.getPath();
    }

    /** A chant recipe whose id is the spell id it names. */
    public static class ChantRecipeJS extends RecipeJS {
        @Override
        public ResourceLocation getOrCreateId() {
            if (id == null) {
                var spell = getValue(SPELL);
                if (spell != null && !spell.isEmpty() && ResourceLocation.isValidResourceLocation(spell)) {
                    id = new ResourceLocation(spell);
                }
            }
            return super.getOrCreateId();
        }
    }
}
