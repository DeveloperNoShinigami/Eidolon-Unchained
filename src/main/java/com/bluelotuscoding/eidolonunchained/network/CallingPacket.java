package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.client.CallingClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Server -> one client: a god speaks (callings, step 4; dialogue, Wave C). The client types the lines out on the action
 * bar letter by letter (the server has no client language files, so it can't type translated text itself). {@code awaitAnswer}
 * keeps the last line and the "(answer in chat)" hint up until the next packet; an empty packet ends the conversation.
 * {@code vars} fills {@code %deed:name%}-style placeholders in translated lines (dialogue).
 */
public record CallingPacket(Component speaker, int color, net.minecraft.resources.ResourceLocation voice, List<Component> lines, boolean awaitAnswer,
                            Map<String, String> vars) {
    public CallingPacket(Component speaker, int color, net.minecraft.resources.ResourceLocation voice, List<Component> lines, boolean awaitAnswer) {
        this(speaker, color, voice, lines, awaitAnswer, Map.of());
    }

    public static void encode(CallingPacket p, FriendlyByteBuf buf) {
        buf.writeComponent(p.speaker);
        buf.writeInt(p.color);
        buf.writeResourceLocation(p.voice);
        buf.writeCollection(p.lines, FriendlyByteBuf::writeComponent);
        buf.writeBoolean(p.awaitAnswer);
        buf.writeMap(p.vars, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeUtf);
    }

    public static CallingPacket decode(FriendlyByteBuf buf) {
        var speaker = buf.readComponent();
        int color = buf.readInt();
        var voice = buf.readResourceLocation();
        var lines = buf.readCollection(ArrayList::new, FriendlyByteBuf::readComponent);
        boolean await = buf.readBoolean();
        return new CallingPacket(speaker, color, voice, lines, await, buf.readMap(FriendlyByteBuf::readUtf, FriendlyByteBuf::readUtf));
    }

    private static final java.util.regex.Pattern VAR = java.util.regex.Pattern.compile("%(deed|deed_since):([a-z0-9_./-]+)%");

    /** Fills {@code %deed:name%} / {@code %deed_since:name%} from vars (0 when the player never did it). */
    public static String fill(String template, Map<String, String> vars) {
        if (template.indexOf('%') < 0) return template;
        var m = VAR.matcher(template);
        var out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(vars.getOrDefault(m.group(1) + ":" + m.group(2), "0")));
        return m.appendTail(out).toString();
    }

    public static void handle(CallingPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CallingClient.accept(p));
        ctx.get().setPacketHandled(true);
    }
}
