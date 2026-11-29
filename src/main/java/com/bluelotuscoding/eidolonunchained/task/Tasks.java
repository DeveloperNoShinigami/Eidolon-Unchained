package com.bluelotuscoding.eidolonunchained.task;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player progress of prophecies and fates, in the persisted player data so it survives death and restarts:
 * {@code eidolonunchained.tasks {active: {id: {kind, progress: [I;…], done, seer?}}, completed: {id: n}, cooldown: {id: game time}, lost: [id…]}}.
 * Every EU event ({@code WorldEvents.fire}) counts toward the player's active ones ({@link #track}). The declarations
 * (prophecies in {@code EidolonUnchainedEvents.seer}, fates in {@code EidolonUnchainedEvents.dialogue}) are rebuilt on
 * server start and {@code /reload}; a record whose declaration is gone simply waits.
 */
public final class Tasks {
    private static final String ROOT = EidolonUnchained.MOD_ID, NBT = "tasks";
    private static final Map<ResourceLocation, TaskBuilder<?>> DECLARED = new LinkedHashMap<>();

    private Tasks() {
    }

    // ---- declarations ----

    public static void beginScripted() {
        DECLARED.clear();
    }

    public static <T extends TaskBuilder<T>> T declare(T task) {
        var old = DECLARED.put(task.id, task);
        if (old != null) EidolonUnchained.LOGGER.warn("{} '{}' declared twice; the last one wins", task.kind(), task.id);
        return task;
    }

    /** After the scripts: drops (with an error) any declaration without objectives. */
    public static void endScripted() {
        for (var it = DECLARED.values().iterator(); it.hasNext(); ) {
            var t = it.next();
            try {
                t.check();
            } catch (IllegalArgumentException e) {
                EidolonUnchained.LOGGER.error(e.getMessage());
                it.remove();
            }
        }
        EidolonUnchained.LOGGER.info("Prophecies and fates declared: {}", DECLARED.size());
    }

    public static @Nullable TaskBuilder<?> find(ResourceLocation id) {
        return DECLARED.get(id);
    }

    public static List<TaskBuilder<?>> all() {
        return List.copyOf(DECLARED.values());
    }

    // ---- per-player state ----

    public static boolean isActive(Player player, ResourceLocation id) {
        return active(player).contains(id.toString());
    }

    /** Active and every objective met (a prophecy's letter is unsealed, waiting to be opened). */
    public static boolean isDone(Player player, ResourceLocation id) {
        return active(player).getCompound(id.toString()).getBoolean("done");
    }

    public static int[] progress(Player player, ResourceLocation id) {
        return active(player).getCompound(id.toString()).getIntArray("progress");
    }

    /** The Seer who gave this prophecy, or null. */
    public static @Nullable UUID seer(Player player, ResourceLocation id) {
        var rec = active(player).getCompound(id.toString());
        return rec.hasUUID("seer") ? rec.getUUID("seer") : null;
    }

    public static List<ResourceLocation> activeIds(Player player) {
        var out = new ArrayList<ResourceLocation>();
        for (var key : active(player).getAllKeys()) {
            var rl = ResourceLocation.tryParse(key);
            if (rl != null) out.add(rl);
        }
        return out;
    }

    public static int completed(Player player, ResourceLocation id) {
        return data(player).getCompound("completed").getInt(id.toString());
    }

    public static long cooldownUntil(Player player, ResourceLocation id) {
        return data(player).getCompound("cooldown").getLong(id.toString());
    }

    public static boolean isLost(Player player, ResourceLocation id) {
        var list = data(player).getList("lost", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) if (list.getString(i).equals(id.toString())) return true;
        return false;
    }

    /** Starts it for the player (progress at zero). */
    public static void start(Player player, TaskBuilder<?> task, @Nullable UUID seer) {
        var data = data(player);
        var active = data.getCompound("active");
        var rec = new CompoundTag();
        rec.putString("kind", task.kind());
        rec.putIntArray("progress", new int[task.objectives.size()]);
        if (seer != null) rec.putUUID("seer", seer);
        active.put(task.id.toString(), rec);
        data.put("active", active);
        save(player, data);
    }

    /** Ends an active one without fulfilling it (given up, burnt); true when it was active. */
    public static boolean drop(Player player, ResourceLocation id) {
        var data = data(player);
        var active = data.getCompound("active");
        if (!active.contains(id.toString())) return false;
        active.remove(id.toString());
        data.put("active", active);
        save(player, data);
        return true;
    }

    /** Fulfilled: no longer active, counted as completed. */
    public static void finish(Player player, ResourceLocation id) {
        drop(player, id);
        var data = data(player);
        var done = data.getCompound("completed");
        done.putInt(id.toString(), done.getInt(id.toString()) + 1);
        data.put("completed", done);
        save(player, data);
    }

    public static void cooldown(Player player, ResourceLocation id, long untilGameTime) {
        var data = data(player);
        var cds = data.getCompound("cooldown");
        cds.putLong(id.toString(), untilGameTime);
        data.put("cooldown", cds);
        save(player, data);
    }

    /** Lost for good (a burnt letter): never offered to this player again. */
    public static void markLost(Player player, ResourceLocation id) {
        if (isLost(player, id)) return;
        var data = data(player);
        var list = data.getList("lost", Tag.TAG_STRING);
        list.add(StringTag.valueOf(id.toString()));
        data.put("lost", list);
        save(player, data);
    }

    /** {@code /eu discoveries reset}: every prophecy and fate of the player. */
    public static void forget(Player player) {
        save(player, new CompoundTag());
    }

    // ---- tracking ----

    /** Every EU event: count it toward each active, unfinished prophecy and fate of its player. */
    public static void track(EventContext ctx) {
        if (!(ctx.getPlayer() instanceof ServerPlayer sp) || sp instanceof net.minecraftforge.common.util.FakePlayer) return;
        var active = active(sp);
        if (active.isEmpty()) return;
        for (var key : List.copyOf(active.getAllKeys())) {
            var rec = active.getCompound(key);
            var rl = ResourceLocation.tryParse(key);
            var task = rl == null ? null : DECLARED.get(rl);
            if (task == null || rec.getBoolean("done")) continue;
            var p = rec.getIntArray("progress");
            if (p.length != task.objectives.size()) p = java.util.Arrays.copyOf(p, task.objectives.size());   // the script changed
            boolean changed = false, all = true;
            for (int i = 0; i < p.length; i++) {
                var o = task.objectives.get(i);
                if (p[i] < o.count() && o.accepts(ctx)) {
                    p[i]++;
                    changed = true;
                    var line = o.label().copy();
                    if (o.count() > 1) line.append(" " + p[i] + "/" + o.count());
                    if (p[i] >= o.count()) {
                        sp.displayClientMessage(Component.translatable("eidolonunchained.task.done", line).withStyle(ChatFormatting.GREEN), true);
                        o.complete(ctx);
                    } else sp.displayClientMessage(line.withStyle(ChatFormatting.GRAY), true);
                }
                if (p[i] < o.count()) all = false;
            }
            if (!changed && !all) continue;                             // all met without a step (the script lowered a count): still done
            var data = data(sp);
            var act = data.getCompound("active");
            var r = act.getCompound(key);
            r.putIntArray("progress", p);
            if (all) r.putBoolean("done", true);
            act.put(key, r);
            data.put("active", act);
            save(sp, data);
            task.progressChanged(sp, p);
            if (all) task.objectivesMet(sp, ctx);
        }
    }

    // ---- storage ----

    /** An offline player's active records, read from the saved player file; null when there is no file or it cannot be read. */
    public static @Nullable CompoundTag offlineActive(net.minecraft.server.MinecraftServer server, UUID player) {
        var file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(player + ".dat").toFile();
        if (!file.isFile()) return null;
        try {
            return net.minecraft.nbt.NbtIo.readCompressed(file).getCompound("ForgeData").getCompound(Player.PERSISTED_NBT_TAG)
                    .getCompound(ROOT).getCompound(NBT).getCompound("active");
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private static CompoundTag active(Player player) {
        return data(player).getCompound("active");
    }

    private static CompoundTag data(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ROOT).getCompound(NBT);
    }

    private static void save(Player player, CompoundTag data) {
        data.putInt("v", 1);
        var persisted = player.getPersistentData();
        var tag = persisted.getCompound(Player.PERSISTED_NBT_TAG);
        var root = tag.getCompound(ROOT);
        root.put(NBT, data);
        tag.put(ROOT, root);
        persisted.put(Player.PERSISTED_NBT_TAG, tag);
    }

    /** For a list of objective labels (chat, the letter): "label n/count". */
    public static List<Component> lines(TaskBuilder<?> task, int[] progress) {
        var out = new ArrayList<Component>();
        for (int i = 0; i < task.objectives.size(); i++) {
            var o = task.objectives.get(i);
            int n = i < progress.length ? progress[i] : 0;
            var line = o.label().copy();
            if (o.count() > 1) line.append(" " + n + "/" + o.count());
            out.add(line.withStyle(n >= o.count() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
        return out;
    }
}
