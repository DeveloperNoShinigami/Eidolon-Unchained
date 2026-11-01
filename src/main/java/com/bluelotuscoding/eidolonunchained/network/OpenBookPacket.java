package com.bluelotuscoding.eidolonunchained.network;

import com.bluelotuscoding.eidolonunchained.client.EUCodex;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> one client: open a codex book ({@code EidolonUnchained.codex.openBook}). */
public record OpenBookPacket(ResourceLocation book) {
    public static void encode(OpenBookPacket p, FriendlyByteBuf buf) {
        buf.writeResourceLocation(p.book);
    }

    public static OpenBookPacket decode(FriendlyByteBuf buf) {
        return new OpenBookPacket(buf.readResourceLocation());
    }

    public static void handle(OpenBookPacket p, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> EUCodex.openBook(p.book));
        ctx.get().setPacketHandled(true);
    }
}
