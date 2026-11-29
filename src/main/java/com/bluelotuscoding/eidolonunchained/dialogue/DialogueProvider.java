package com.bluelotuscoding.eidolonunchained.dialogue;

import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The AI hook (Wave C item 6, off by default): an optional provider, set with {@link Dialogue#setProvider}, gets every
 * line the dialogue is about to speak, with the same trigger and context the scripts saw, and may return other words.
 * It only changes words: rewards and costs come from the scripts' callbacks, which have already run, and the frequency
 * limits apply before it is asked. No provider ships with EU.
 */
public interface DialogueProvider {
    /**
     * @param trigger       {@code prayer:<kind>}, {@code refuse:<kind>}, {@code talk:<topic word>}, {@code fallback},
     *                      {@code goodbye}, {@code listen} or {@code speech}
     * @param speaker       the god (any speaker id later)
     * @param scriptedLines the lines the script wrote (lang keys or text), spoken when the provider gives none
     * @param playerMessage what the player typed (talk), else null
     * @param deeds         the player's deed memory with this speaker: name -> {count, since, last game time}
     */
    record Request(String trigger, ServerPlayer player, ResourceLocation speaker, EventContext context, List<String> scriptedLines,
                   @Nullable String playerMessage, Map<String, long[]> deeds) {
    }

    /** The words to say instead, or null / empty for the scripted lines. May complete later (off the server thread). */
    CompletableFuture<List<String>> respond(Request request);
}
