package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.thrall.ThrallScreens;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the thrall-screen hotkey, naming the entity the player is looking at. The server re-validates owner and distance. */
public record ThrallOpenPacket(int entityId) {
    public static void encode(ThrallOpenPacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
    }

    public static ThrallOpenPacket decode(FriendlyByteBuf buf) {
        return new ThrallOpenPacket(buf.readVarInt());
    }

    public static void handle(ThrallOpenPacket p, Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) ThrallScreens.openById(player, p.entityId);
        ctx.get().setPacketHandled(true);
    }
}
