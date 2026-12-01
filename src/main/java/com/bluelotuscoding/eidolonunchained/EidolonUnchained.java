package com.bluelotuscoding.eidolonunchained;

import com.bluelotuscoding.eidolonunchained.api.EURegistry;
import com.bluelotuscoding.eidolonunchained.api.EidolonApiValidation;
import com.bluelotuscoding.eidolonunchained.entity.EUEntities;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * Eidolon Unchained 2.0: a KubeJS-centric extension layer for Eidolon Repraised.
 * <p>
 * Phase 1 ("clean base") only establishes the mod, its pinned dependency baseline, the KubeJS plugin and an
 * API validation pass. Every later system is added as a thin wrapper over a real Eidolon API (spec §2).
 */
@Mod(EidolonUnchained.MOD_ID)
public final class EidolonUnchained {
    public static final String MOD_ID = "eidolonunchained";
    public static final Logger LOGGER = LogUtils.getLogger();

    public EidolonUnchained(FMLJavaModLoadingContext context) {
        context.registerConfig(ModConfig.Type.COMMON, EUConfig.SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, EUClientConfig.SPEC);
        context.getModEventBus().addListener(this::commonSetup);
        context.getModEventBus().addListener(this::loadComplete);
        EUNetwork.register();
        EUEntities.register(context.getModEventBus());
        com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.ITEMS.register(context.getModEventBus());
        com.bluelotuscoding.eidolonunchained.thrall.ThrallScreens.register(context.getModEventBus());
        com.bluelotuscoding.eidolonunchained.imbue.EUEnchantments.register(context.getModEventBus());
        com.bluelotuscoding.eidolonunchained.imbue.ImbueRecipe.register(context.getModEventBus());
        MinecraftForge.EVENT_BUS.register(this);
        LOGGER.info("Eidolon Unchained {} loading (Eidolon {}, KubeJS {}, GeckoLib {})",
                version(), modVersion("eidolon"), modVersion("kubejs"), modVersion("geckolib"));
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (EUConfig.VALIDATE_EIDOLON_API.get()) {
                EidolonApiValidation.run();
            }
            EURegistry.registerAll();
            com.bluelotuscoding.eidolonunchained.hexsuit.HexSuits.validate();           // every hex suit complete: four pieces and a focus, known god, effects and attributes
            com.bluelotuscoding.eidolonunchained.damage.DivineDamages.validate();      // T1: replay the startup scripts' declarations into Eidolon, in order
        });
    }

    private void loadComplete(net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        event.enqueueWork(EURegistry::registerLate);   // after Eidolon's AltarEntries.init / IncenseRegistry.init
    }

    /** This mod's version as declared in its mod file. */
    public static String version() {
        return modVersion(MOD_ID);
    }

    /** The loaded version of a mod, or "absent" when it is not loaded. */
    public static String modVersion(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(c -> c.getModInfo().getVersion().toString())
                .orElse("absent");
    }
}
