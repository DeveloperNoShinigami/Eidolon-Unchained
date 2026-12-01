package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.client.AvatarCueClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> clients tracking a god's avatar entity: play this clip once ({@code talk}, {@code manifest}) if its model has it. */
public record AvatarCuePacket(int entityId, String clip) {
    public static void encode(AvatarCuePacket p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.entityId);
        buf.writeUtf(p.clip, 64);
    }

    public static AvatarCuePacket decode(FriendlyByteBuf buf) {
        return new AvatarCuePacket(buf.readVarInt(), buf.readUtf(64));
    }

    public static void handle(AvatarCuePacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> AvatarCueClient.play(p));
        ctx.get().setPacketHandled(true);
    }
}
