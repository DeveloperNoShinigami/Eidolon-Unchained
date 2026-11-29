package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.bluelotuscoding.eidolonunchained.network.ThrallOpenPacket;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallScreens;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the thrall screen: the "open thrall screen" key (default Y, rebindable) raycasts the mob being looked at and
 * asks the server to open its screen (the server re-validates owner and distance), and the screen is registered for the menu.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class ThrallClient {
    public static final KeyMapping OPEN = new KeyMapping("key." + EidolonUnchained.MOD_ID + ".thrall_screen", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, ChantClient.CATEGORY);
    private static final double RANGE = 6;

    private ThrallClient() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) {
            var player = mc.player;
            if (player == null || mc.screen != null) continue;
            var eye = player.getEyePosition();
            var look = player.getViewVector(1.0F).scale(RANGE);
            var hit = ProjectileUtil.getEntityHitResult(player, eye, eye.add(look), player.getBoundingBox().expandTowards(look).inflate(1.0),
                    e -> e instanceof Mob && e.isPickable() && !e.isSpectator(), RANGE * RANGE);
            if (hit != null) EUNetwork.sendToServer(new ThrallOpenPacket(hit.getEntity().getId()));
        }
    }

    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {
        }

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(ThrallScreens.MENU.get(), ThrallScreen::new));
        }
    }
}
