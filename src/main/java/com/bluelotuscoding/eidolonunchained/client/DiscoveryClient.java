package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The local player's discoveries, as last sent by the server ({@code DiscoveriesPacket}); read by locked codex entries. */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class DiscoveryClient {
    private static final Set<ResourceLocation> KNOWN = new HashSet<>();

    private DiscoveryClient() {
    }

    public static void accept(List<String> ids) {
        KNOWN.clear();
        for (var id : ids) {
            var rl = ResourceLocation.tryParse(id);
            if (rl != null) KNOWN.add(rl);
        }
    }

    public static boolean has(ResourceLocation id) {
        return KNOWN.contains(id);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        KNOWN.clear();
    }
}
