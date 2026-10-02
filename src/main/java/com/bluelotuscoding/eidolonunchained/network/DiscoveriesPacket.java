package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.client.DiscoveryClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Server → one client: every discovery the player has made (the whole set each time; it is small). Sent on login, when a
 * discovery is made and when discoveries are forgotten, so codex chapters locked with {@code .requiresDiscovery(id)} can
 * check it on the client.
 */
public record DiscoveriesPacket(List<String> ids) {
    public static void encode(DiscoveriesPacket p, FriendlyByteBuf buf) {
        buf.writeCollection(p.ids, (b, s) -> b.writeUtf(s, 255));
    }

    public static DiscoveriesPacket decode(FriendlyByteBuf buf) {
        return new DiscoveriesPacket(buf.readCollection(ArrayList::new, b -> b.readUtf(255)));
    }

    public static void handle(DiscoveriesPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DiscoveryClient.accept(p.ids));
        ctx.get().setPacketHandled(true);
    }
}
