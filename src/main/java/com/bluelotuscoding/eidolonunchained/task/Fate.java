package com.bluelotuscoding.eidolonunchained.task;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * A fate (Wave D, carried forward from 1.x): the gods' task. Declared in {@code EidolonUnchainedEvents.dialogue(e =>
 * e.fate(id)…)}; a god hands it out from a prayer answer's, a talk topic's or a speech trigger's {@code .run} with
 * {@code EidolonUnchained.giveFate(ctx.player, id)}. Its objectives count like a prophecy's; when all are met it is
 * fulfilled at once: the god's lines, the script reward, then the next fate of the storyline ({@code .then}).
 */
public final class Fate extends TaskBuilder<Fate> {
    public @Nullable ResourceLocation god;
    public @Nullable String text;
    public List<String> fulfilled = List.of();

    public Fate(ResourceLocation id) {
        super(id);
    }

    @Override
    public String kind() {
        return "fate";
    }

    @Info("The god whose fate it is: its name heads the fate in chat and it speaks the .fulfilled lines")
    public Fate god(String deityId) {
        this.god = Ids.of(deityId, "deity");
        return this;
    }

    @Info("What the fate asks, shown in chat when it is given (lang key or text); its objectives follow")
    public Fate text(String keyOrText) {
        this.text = keyOrText;
        return this;
    }

    @Info("The god's lines when the fate is fulfilled (typed out as its speech; lang keys or text, %s = the player)")
    public Fate fulfilled(String... lines) {
        this.fulfilled = List.of(lines);
        return this;
    }

    /** Gives the fate. False when the player already has it, or it is once and already fulfilled. */
    public static boolean give(ServerPlayer player, ResourceLocation id) {
        if (!(Tasks.find(id) instanceof Fate f)) throw new IllegalArgumentException("Eidolon Unchained: giveFate: no fate '" + id + "' is declared");
        if (Tasks.isActive(player, id) || f.once && Tasks.completed(player, id) > 0) return false;
        Tasks.start(player, f, null);
        player.sendSystemMessage(Component.translatable("eidolonunchained.fate.given", header(f)).withStyle(ChatFormatting.GOLD));
        if (f.text != null) player.sendSystemMessage(Component.translatableWithFallback(f.text, f.text, player.getDisplayName()));
        for (var line : Tasks.lines(f, new int[0])) player.sendSystemMessage(Component.literal(" - ").append(line));
        return true;
    }

    private static Component header(Fate f) {
        return f.god == null ? Component.translatable("eidolonunchained.fate.name") : Patrons.deityName(f.god);
    }

    @Override
    protected void objectivesMet(ServerPlayer player, EventContext ctx) {
        Tasks.finish(player, id);
        player.sendSystemMessage(Component.translatable("eidolonunchained.fate.done", header(this)).withStyle(ChatFormatting.GOLD));
        if (god != null && !fulfilled.isEmpty()) {
            List<Component> lines = fulfilled.stream().map(l -> (Component) Component.translatableWithFallback(l, l, player.getDisplayName())).toList();
            if (com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.inConversation(player)) lines.forEach(player::sendSystemMessage);   // never cut into a conversation
            else Callings.speak(player, god, false, Map.of(), lines);
        }
        runOnComplete(new EventContext("fate").player(player).id(id).with("fate", id));
        if (then != null) {
            if (Tasks.find(then) instanceof Fate) give(player, then);
            else EidolonUnchained.LOGGER.warn("fate '{}': .then('{}') is not a declared fate", id, then);
        }
    }
}
