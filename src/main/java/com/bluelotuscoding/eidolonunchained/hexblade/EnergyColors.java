package com.bluelotuscoding.eidolonunchained.hexblade;

import elucent.eidolon.common.deity.Deities;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The colour of a god's energy: the particles of a hexblade's blade, as a bright core and a darker edge (0xRRGGBB each).
 * Set per god with {@code EidolonUnchained.deity(..)/extendDeity(..).energyColor(core, edge)}, or per blade with the
 * hexblade builder's {@code .energyColor(core, edge)}. Without either, a god's own signature colour is the core and a
 * darker shade of it the edge; with no god at all, {@link #DEFAULT}.
 */
public final class EnergyColors {
    private EnergyColors() {
    }

    public record Pair(int core, int edge) {
        public float coreR() {
            return (core >> 16 & 255) / 255f;
        }

        public float coreG() {
            return (core >> 8 & 255) / 255f;
        }

        public float coreB() {
            return (core & 255) / 255f;
        }

        public float edgeR() {
            return (edge >> 16 & 255) / 255f;
        }

        public float edgeG() {
            return (edge >> 8 & 255) / 255f;
        }

        public float edgeB() {
            return (edge & 255) / 255f;
        }
    }

    /** Teal (#6ff5d8 over #1a7366): the fallback when neither the blade nor a known god gives a colour. */
    public static final Pair DEFAULT = new Pair(0x6FF5D8, 0x1A7366);

    private static final Map<ResourceLocation, Pair> BY_DEITY = new HashMap<>();

    public static void declare(ResourceLocation deity, int core, int edge) {
        BY_DEITY.put(deity, new Pair(core & 0xFFFFFF, edge & 0xFFFFFF));
    }

    /** The blade's own colour if it has one, else its god's declared colour, else one derived from the god, else {@link #DEFAULT}. */
    public static Pair of(@Nullable ResourceLocation deity, @Nullable Pair own) {
        if (own != null) return own;
        if (deity == null) return DEFAULT;
        Pair declared = BY_DEITY.get(deity);
        if (declared != null) return declared;
        var god = Deities.find(deity);
        if (god == null) return DEFAULT;
        int r = Math.round(god.getRed() * 255f), g = Math.round(god.getGreen() * 255f), b = Math.round(god.getBlue() * 255f);
        return new Pair(r << 16 | g << 8 | b, Math.round(r * 0.45f) << 16 | Math.round(g * 0.45f) << 8 | Math.round(b * 0.45f));
    }
}
