package com.bluelotuscoding.eidolonunchained.research;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.api.condition.Conditions;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One task in a research step's task set ({@code EidolonUnchained.tasks.*}). Hand-in tasks ({@code items}, {@code xp})
 * are paid at the research table; tracked tasks count matching events (any discovery trigger plus conditions) while
 * the player carries the research notes at that step.
 */
public final class ScriptTask {
    final String kind;                       // "items", "xp", or a discovery trigger kind
    @Nullable final ResourceLocation kindId; // the trigger's own id (ritual, chant, dimension), if any
    final List<Condition> conditions = new ArrayList<>();
    final ItemStack stack;                   // items: what to hand in
    final int levels;                        // xp: levels to pay
    int count = 1;
    @Nullable String icon, text;
    final String subject;                    // id or #tag the task is about, for its label
    @Nullable Discovery.Action onComplete;

    private ScriptTask(String kind, @Nullable ResourceLocation kindId, String subject, ItemStack stack, int levels) {
        this.kind = kind;
        this.kindId = kindId;
        this.subject = subject;
        this.stack = stack;
        this.levels = levels;
    }

    public static ScriptTask items(ItemStack stack) {
        return new ScriptTask("items", null, "", stack, 0);
    }

    public static ScriptTask xp(int levels) {
        return new ScriptTask("xp", null, "", ItemStack.EMPTY, levels);
    }

    public static ScriptTask on(String kind, @Nullable ResourceLocation kindId, String subject) {
        var k = kind.toLowerCase();
        if (!Discovery.KINDS.contains(k)) throw new IllegalArgumentException("Eidolon Unchained: unknown task trigger '" + kind + "', expected one of " + Discovery.KINDS);
        return new ScriptTask(k, kindId, subject, ItemStack.EMPTY, 0);
    }

    @dev.latvian.mods.rhino.util.HideFromJS
    public boolean tracked() {
        return !kind.equals("items") && !kind.equals("xp");
    }

    // ---- script surface ----

    @Info("A condition that must also hold (several .when calls must all hold)")
    public ScriptTask when(Condition condition) {
        conditions.add(condition);
        return this;
    }

    @Info("The same with a plain function: ctx => boolean")
    public ScriptTask when(Conditions.ContextTest fn) {
        return when(Condition.of(fn));
    }

    @Info("How many matching events it takes (default 1)")
    public ScriptTask count(int n) {
        if (n < 1) throw new IllegalArgumentException("Eidolon Unchained: task count(n) needs n >= 1");
        this.count = n;
        return this;
    }

    @Info("The item shown for this task at the research table")
    public ScriptTask icon(String itemId) {
        this.icon = itemId;
        return this;
    }

    @Info("The task's description at the table: a lang key or plain text")
    public ScriptTask text(String keyOrText) {
        this.text = keyOrText;
        return this;
    }

    @Info("Runs when this task is done: ctx => { ctx.player … }")
    public ScriptTask onComplete(Discovery.Action fn) {
        this.onComplete = fn;
        return this;
    }

    // ---- runtime (research task sets, prophecy and fate objectives) ----

    /** How many matching events it takes. */
    public int count() {
        return count;
    }

    @dev.latvian.mods.rhino.util.HideFromJS
    public boolean accepts(EventContext ctx) {
        if (!kind.equals(ctx.getKind())) return false;
        if (kindId != null && !kindId.equals(ctx.idOf(kind))) return false;
        for (var c : conditions) if (!c.matches(ctx)) return false;
        return true;
    }

    @dev.latvian.mods.rhino.util.HideFromJS
    public void complete(EventContext ctx) {
        if (onComplete == null) return;
        try {
            onComplete.run(ctx);
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("research task onComplete threw: {}", e.toString());
        }
    }

    ItemStack iconStack() {
        if (icon != null) return item(icon);
        return switch (kind) {
            case "kill", "tame", "enthrall" -> {
                var rl = subject.startsWith("#") ? null : ResourceLocation.tryParse(subject);
                // the entity registry answers an unknown id with its default (pig): only a registered id gets its egg
                var type = rl == null || !ForgeRegistries.ENTITY_TYPES.containsKey(rl) ? null : ForgeRegistries.ENTITY_TYPES.getValue(rl);
                var egg = type == null ? null : ForgeSpawnEggItem.fromEntityType(type);
                yield egg != null ? new ItemStack(egg) : new ItemStack(Items.SKELETON_SKULL);
            }
            case "biome" -> new ItemStack(Items.GRASS_BLOCK);
            case "structure" -> new ItemStack(Items.FILLED_MAP);
            case "dimension" -> new ItemStack(subject.equals("minecraft:the_nether") ? Items.NETHERRACK
                    : subject.equals("minecraft:the_end") ? Items.END_STONE : subject.equals("minecraft:overworld") ? Items.GRASS_BLOCK : Items.ENDER_EYE);
            case "ritual" -> item("eidolon:brazier");
            case "chant" -> item("eidolon:codex");
            case "craft", "pickup", "equip" -> subject.startsWith("#") || subject.isEmpty() ? new ItemStack(Items.CRAFTING_TABLE) : item(subject);
            case "xp" -> new ItemStack(Items.EXPERIENCE_BOTTLE);
            case "items" -> stack;
            default -> new ItemStack(Items.PAPER);
        };
    }

    @dev.latvian.mods.rhino.util.HideFromJS
    public Component label() {
        if (text != null) return Component.translatableWithFallback(text, text);
        if (kind.equals("items")) return Component.translatable("eidolonunchained.task.items", stack.getCount(), stack.getHoverName());
        if (kind.equals("xp")) return Component.translatable("eidolonunchained.task.xp", levels);
        return Component.translatable("eidolonunchained.task." + switch (kind) {
            case "kill", "biome", "structure", "dimension", "ritual", "chant", "craft" -> kind;
            default -> "on";
        }, subjectName(), kind);
    }

    private Component subjectName() {
        if (subject.isEmpty()) return Component.literal(conditions.isEmpty() ? "" : conditions.get(0).describe());
        if (subject.startsWith("#")) return Component.literal(subject);
        var id = ResourceLocation.tryParse(subject);
        if (id == null) return Component.literal(subject);
        var pretty = pretty(id.getPath());
        return switch (kind) {
            case "kill" -> ForgeRegistries.ENTITY_TYPES.containsKey(id) ? ForgeRegistries.ENTITY_TYPES.getValue(id).getDescription() : Component.literal(pretty);
            case "craft" -> item(subject).getHoverName();
            case "biome" -> Component.translatableWithFallback("biome." + id.getNamespace() + "." + id.getPath(), pretty);
            default -> Component.translatableWithFallback(id.getNamespace() + "." + kind + "." + id.getPath(), pretty);
        };
    }

    private static String pretty(String path) {
        var words = path.substring(path.lastIndexOf('/') + 1).split("_");
        var sb = new StringBuilder();
        for (var w : words) if (!w.isEmpty()) sb.append(sb.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return sb.toString();
    }

    private static ItemStack item(String id) {
        var rl = ResourceLocation.tryParse(id);
        var it = rl == null ? null : ForgeRegistries.ITEMS.getValue(rl);
        return it == null || it == Items.AIR ? new ItemStack(Items.PAPER) : new ItemStack(it);
    }
}
