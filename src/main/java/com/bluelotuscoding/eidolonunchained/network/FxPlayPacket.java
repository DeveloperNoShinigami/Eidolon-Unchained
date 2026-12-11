package com.bluelotuscoding.eidolonunchained.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Server -> clients tracking the chunk: play effect {@code id} here (anchor overrides in model units; length in blocks, -1 =
 * whole effect; delay in ticks before it starts; tick = the server game tick it was played on, so a client starts it on that tick).
 */
public record FxPlayPacket(ResourceLocation id, double x, double y, double z, float yaw, float pitch, float scale, int seed,
                           float length, int delay, Map<String, float[]> anchors, long tick) {
    public static void encode(FxPlayPacket p, FriendlyByteBuf buf) {
        buf.writeResourceLocation(p.id);
        buf.writeDouble(p.x).writeDouble(p.y).writeDouble(p.z);
        buf.writeFloat(p.yaw).writeFloat(p.pitch).writeFloat(p.scale);
        buf.writeVarInt(p.seed);
        buf.writeFloat(p.length);
        buf.writeVarInt(p.delay);
        buf.writeVarInt(p.anchors.size());
        for (var e : p.anchors.entrySet()) {
            buf.writeUtf(e.getKey(), 64);
            for (float v : e.getValue()) buf.writeFloat(v);
        }
        buf.writeVarLong(p.tick);
    }

    public static FxPlayPacket decode(FriendlyByteBuf buf) {
        var id = buf.readResourceLocation();
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        float yaw = buf.readFloat(), pitch = buf.readFloat(), scale = buf.readFloat();
        int seed = buf.readVarInt();
        float length = buf.readFloat();
        int delay = buf.readVarInt();
        int n = buf.readVarInt();
        Map<String, float[]> a = new HashMap<>();
        for (int i = 0; i < Math.min(n, 64); i++) a.put(buf.readUtf(64), new float[]{buf.readFloat(), buf.readFloat(), buf.readFloat()});
        return new FxPlayPacket(id, x, y, z, yaw, pitch, scale, seed, length, delay, a, buf.readVarLong());
    }

    /**
     * The effect's age on a client whose game time is {@code now} when it arrives: ticks since the server played it (the
     * stamp, never later than now) less the delay. 0 on the tick the effect starts, which is the cast's tick plus delay.
     */
    public int startAge(long now) {
        return (int) (now - Math.min(tick, now)) - delay;
    }

    public static void handle(FxPlayPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> playHere(p));          // on the client thread, before its next tick
        ctx.get().setPacketHandled(true);
    }

    public static void playHere(FxPlayPacket p) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.bluelotuscoding.eidolonunchained.client.FxClient.play(p));
    }
}
