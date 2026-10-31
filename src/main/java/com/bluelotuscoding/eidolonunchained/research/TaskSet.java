package com.bluelotuscoding.eidolonunchained.research;

import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import elucent.eidolon.api.research.ResearchTask;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * One research step's scripted tasks as a single card at Eidolon's research table: item slots first (Eidolon's own
 * {@link ResearchTask.TaskItems}), then one tile per other task with its progress. The card can be submitted only when
 * every task is done. Progress of tracked tasks lives on the notes ({@code eu_step}, {@code eu_progress}), so it is
 * per notes, starts when the step starts, and reaches the client with the item.
 */
final class TaskSet extends ResearchTask {
    private static final String STEP = "eu_step", PROGRESS = "eu_progress";
    final ResourceLocation research;
    final int step;                        // 0-based
    final List<ScriptTask> tasks;
    final List<ScriptTask> tracked = new ArrayList<>();
    final List<ScriptTask> handIns = new ArrayList<>();   // items and xp, done at the table
    private final List<ItemStack> stacks = new ArrayList<>();
    private final int levels;
    private final TaskItems items;         // fresh per copy: its slot container is per table session

    TaskSet(ResourceLocation research, int step, List<ScriptTask> tasks) {
        this.research = research;
        this.step = step;
        this.tasks = List.copyOf(tasks);
        int xp = 0;
        for (var t : tasks) {
            if (t.tracked()) tracked.add(t);
            else handIns.add(t);
            if (t.kind.equals("items")) stacks.add(t.stack);
            if (t.kind.equals("xp")) xp += t.levels;
        }
        this.levels = xp;
        this.items = stacks.isEmpty() ? null : new TaskItems(stacks);
    }

    TaskSet copy() {
        return new TaskSet(research, step, tasks);
    }

    // ---- progress on the notes ----

    int[] progress(ItemStack notes) {
        var tag = notes.getTag();
        var p = new int[tracked.size()];
        if (tag == null || tag.getInt(STEP) != step) return p;
        var saved = tag.getIntArray(PROGRESS);
        System.arraycopy(saved, 0, p, 0, Math.min(saved.length, p.length));
        return p;
    }

    /** A trigger fired for a player carrying these notes at this step: count it for every task it matches. */
    void track(ItemStack notes, EventContext ctx, ServerPlayer player) {
        var p = progress(notes);
        boolean changed = false;
        for (int i = 0; i < tracked.size(); i++) {
            var t = tracked.get(i);
            if (p[i] >= t.count || !t.accepts(ctx)) continue;
            p[i]++;
            changed = true;
            var line = t.label().copy();
            if (t.count > 1) line.append(" " + p[i] + "/" + t.count);
            if (p[i] >= t.count) {
                player.displayClientMessage(Component.translatable("eidolonunchained.task.done", line).withStyle(ChatFormatting.GREEN), true);
                t.complete(ctx);
            } else player.displayClientMessage(line.withStyle(ChatFormatting.GRAY), true);
        }
        if (!changed) return;
        var tag = notes.getOrCreateTag();
        tag.putInt(STEP, step);
        tag.putIntArray(PROGRESS, p);
    }

    private boolean trackedDone(ItemStack notes) {
        var p = progress(notes);
        for (int i = 0; i < tracked.size(); i++) if (p[i] < tracked.get(i).count) return false;
        return true;
    }

    // ---- the table ----

    @Override
    public CompletenessResult isComplete(AbstractContainerMenu menu, Player player, int slotStart) {
        boolean done = trackedDone(menu.getSlot(0).getItem()) && player.experienceLevel >= levels;
        int next = slotStart;
        if (items != null) {
            var r = items.isComplete(menu, player, slotStart);
            done &= r.complete();
            next = r.nextSlot();
        }
        return new CompletenessResult(next, done);
    }

    @Override
    public void onComplete(AbstractContainerMenu menu, Player player, int slotStart) {
        if (items != null) items.onComplete(menu, player, slotStart);
        if (levels > 0) player.giveExperienceLevels(-levels);
        if (player instanceof ServerPlayer sp) {
            var ctx = new EventContext("research_task").player(sp).id(research);
            for (var t : handIns) t.complete(ctx);
        }
    }

    @Override
    public int getSlotCount() {
        return stacks.size();
    }

    @Override
    public void modifyContainer(AbstractContainerMenu menu, int x, int y) {
        if (items != null) items.modifyContainer(menu, x, y);
    }

    @Override
    public CompoundTag write() {
        return new CompoundTag();   // the set is rebuilt from the script, never saved
    }

    @Override
    public void read(CompoundTag tag) {
    }

    // ---- drawing (client) ----

    private int tiles() {
        return tracked.size() + (levels > 0 ? 1 : 0);
    }

    @Override
    public int getWidth() {
        return getDefaultWidth() + (items == null ? 0 : 8 + 17 * stacks.size()) + (tiles() == 0 ? 0 : 3 + 22 * tiles());
    }

    @Override
    public void drawIcon(GuiGraphics g, ResourceLocation texture, int x, int y) {
        // the items to hand in, as Eidolon's own item task shows them (its slots are empty); the tiles show the rest
        if (items != null) items.drawIcon(g, texture, x, y);
        else g.renderItem(tasks.get(0).iconStack(), x, y);
    }

    @Override
    public int drawCustom(@NotNull GuiGraphics g, ResourceLocation texture, int x, int y) {
        int start = x;
        if (items != null) x += items.drawCustom(g, texture, x, y);
        if (tiles() == 0) return x - start;
        var mc = Minecraft.getInstance();
        var p = progress(notes());
        g.blit(texture, x, y, 0, 88, 224, 1, 32, 256, 256);
        x += 1;
        for (int i = 0; i < tiles(); i++) {
            boolean xp = i == tracked.size();
            var t = xp ? null : tracked.get(i);
            var icon = xp ? new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE) : t.iconStack();
            boolean done = xp ? mc.player != null && mc.player.experienceLevel >= levels : p[i] >= t.count;
            String count = xp ? String.valueOf(levels) : t.count > 1 ? p[i] + "/" + t.count : done ? "✔" : "";
            g.blit(texture, x, y, 0, 192, 0, 22, 32, 256, 256);
            g.renderItem(icon, x + 3, y + 8);
            g.renderItemDecorations(mc.font, icon, x + 3, y + 8, (done ? "§a" : "§f") + count);
            x += 22;
        }
        g.blit(texture, x, y, 0, 88, 224, 2, 32, 256, 256);
        return x + 2 - start;
    }

    @Override
    public void drawTooltip(@NotNull GuiGraphics g, AbstractContainerScreen<?> gui, double mouseX, double mouseY) {
        var p = progress(gui.getMenu().getSlot(0).getItem());
        var lines = new ArrayList<Component>();
        int ti = 0;
        for (var t : tasks) {
            var line = t.label().copy();
            if (t.tracked()) {
                int n = p[ti++];
                if (t.count > 1) line.append(" " + n + "/" + t.count);
                line.withStyle(n >= t.count ? ChatFormatting.GREEN : ChatFormatting.GRAY);
            }
            lines.add(line);
        }
        g.renderComponentTooltip(Minecraft.getInstance().font, lines, (int) mouseX, (int) mouseY);
    }

    private static ItemStack notes() {
        return Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> s ? s.getMenu().getSlot(0).getItem() : ItemStack.EMPTY;
    }
}
