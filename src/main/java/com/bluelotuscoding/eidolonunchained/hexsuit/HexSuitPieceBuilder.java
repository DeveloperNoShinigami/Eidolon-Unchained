package com.bluelotuscoding.eidolonunchained.hexsuit;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import dev.latvian.mods.kubejs.item.custom.ArmorItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;

/**
 * KubeJS item types {@code 'eidolonunchained:hex_helmet'}, {@code hex_chestplate}, {@code hex_leggings} and {@code hex_boots}:
 * one piece of a hex suit. Everything KubeJS's armour builders have (tier, modifyTier, texture, displayName, modifyAttribute...)
 * plus {@code .suit(id)}, which ties it to the suit its focus ({@link HexFocusBuilder}) describes.
 */
public class HexSuitPieceBuilder extends ArmorItemBuilder {
    private transient ResourceLocation suit;

    public HexSuitPieceBuilder(ResourceLocation id, ArmorItem.Type type) {
        super(id, type);
    }

    @Info("Required: the suit this piece belongs to, an id in your pack's namespace shared by all four pieces and the focus, e.g. 'mypack:bone_armor'")
    public HexSuitPieceBuilder suit(String suitId) {
        suit = Ids.newId(suitId, "hex suit");
        return this;
    }

    @Override
    public Item createObject() {
        if (suit == null) throw new IllegalArgumentException("Eidolon Unchained: hex suit piece '" + id + "' needs .suit('mypack:name'): the suit its focus describes");
        var piece = new HexSuitPieceItem(suit, armorTier, armorType, createItemProperties(), attributes);
        var s = HexSuits.of(suit);
        if (s.pieces.put(armorType, piece) != null) throw new IllegalArgumentException("Eidolon Unchained: hex suit '" + suit + "' has two " + armorType.getName() + " pieces ('" + id + "' is the second)");
        return piece;
    }
}
