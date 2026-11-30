package com.bluelotuscoding.eidolonunchained;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client config: each player's own look choices. */
public final class EUClientConfig {
    public enum HexbladeEnergy { BLADE, WISPS, MODEL }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<HexbladeEnergy> HEXBLADE_ENERGY;

    static {
        var b = new ForgeConfigSpec.Builder();
        b.push("hexblades");
        HEXBLADE_ENERGY = b.comment("How an awakened hexblade's energy is drawn.",
                        "BLADE: as each blade's script sets it (.wispBlade(true) = Eidolon wisps, otherwise the modelled energy).",
                        "WISPS: Eidolon wisps for every blade whose model has the energy locators (edge_l/edge_r).",
                        "MODEL: always the modelled energy texture.")
                .defineEnum("energy", HexbladeEnergy.BLADE);
        b.pop();
        SPEC = b.build();
    }

    private EUClientConfig() {
    }
}
