package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.mixin.AltarEntriesAccessor;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.api.altar.AltarEntry;
import elucent.eidolon.api.altar.AltarKeys;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * {@code EidolonUnchained.altarEntry('mypack:bone_candle').light().power(2).capacity(1)} - ends in an entry of Eidolon's
 * {@code AltarEntries} map: a block placed on an altar adds its power and capacity to the altar's attribute of that kind.
 * Eidolon looks pieces up by block, so there are no tag entries. A block Eidolon already lists is replaced.
 */
public final class AltarEntryBuilder {
    final ResourceLocation block;
    ResourceLocation key;
    double power, capacity;

    AltarEntryBuilder(ResourceLocation block) {
        this.block = block;
        EURegistry.declare(EURegistry.Stage.ALTAR_ENTRIES, block, "altar entry", this::register);
    }

    @Info("A light piece (Eidolon's torches, lanterns, candles)")
    public AltarEntryBuilder light() {
        return key(AltarKeys.LIGHT_KEY);
    }

    @Info("A skull piece (Eidolon's skeleton, zombie and wither skulls)")
    public AltarEntryBuilder skull() {
        return key(AltarKeys.SKULL_KEY);
    }

    @Info("A plant piece (Eidolon's potted roots, fungi and wither rose)")
    public AltarEntryBuilder plant() {
        return key(AltarKeys.PLANT_KEY);
    }

    @Info("An offering piece (Eidolon's goblet and censer)")
    public AltarEntryBuilder goblet() {
        return key(AltarKeys.OFFERS_KEY);
    }

    @Info("Any other altar attribute id, e.g. one another mod reads")
    public AltarEntryBuilder key(String id) {
        return key(Ids.of(id, "altar key"));
    }

    private AltarEntryBuilder key(ResourceLocation key) {
        this.key = key;
        return this;
    }

    @Info("Power this piece adds to its kind")
    public AltarEntryBuilder power(double power) {
        this.power = power;
        return this;
    }

    @Info("Capacity this piece adds to its kind")
    public AltarEntryBuilder capacity(double capacity) {
        this.capacity = capacity;
        return this;
    }

    private void register(ResourceLocation id) {
        if (key == null) throw new IllegalStateException("altar entry '" + id + "' has no kind: .light() / .skull() / .plant() / .goblet() / .key(id)");
        if (!ForgeRegistries.BLOCKS.containsKey(id)) throw new IllegalStateException("altar entry: unknown block '" + id + "'");
        AltarEntriesAccessor.getEntries().put(ForgeRegistries.BLOCKS.getValue(id), new AltarEntry(key).setPower(power).setCapacity(capacity));
    }
}
