package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.thrall.ThrallMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the thrall screen's rename field changed. Applied to the thrall of the menu the sender has open. */
public record ThrallRenamePacket(String name) {
    public static void encode(ThrallRenamePacket p, FriendlyByteBuf buf) {
        buf.writeUtf(p.name, 50);
    }

    public static ThrallRenamePacket decode(FriendlyByteBuf buf) {
        return new ThrallRenamePacket(buf.readUtf(50));
    }

    public static void handle(ThrallRenamePacket p, Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null && player.containerMenu instanceof ThrallMenu menu) menu.rename(p.name);
        ctx.get().setPacketHandled(true);
    }
}
