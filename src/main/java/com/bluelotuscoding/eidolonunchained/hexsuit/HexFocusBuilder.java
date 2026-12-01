package com.bluelotuscoding.eidolonunchained.hexsuit;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;

/**
 * KubeJS item type {@code 'eidolonunchained:hex_focus'}: the focus every hex suit needs. It carries the suit's deity, effects,
 * attributes and options; they apply while all four pieces are worn and the focus is held in a hand or equipped in a Curios
 * slot (the item is tagged {@code curios:charm}). Everything an item builder has (texture, displayName...) works too.
 */
public class HexFocusBuilder extends ItemBuilder {
    public transient final HexFocusItem.Settings settings = new HexFocusItem.Settings();

    public HexFocusBuilder(ResourceLocation id) {
        super(id);
        maxStackSize = 1;
        tag(new ResourceLocation("curios", "charm"));
    }

    @Info("Required: the suit this focus belongs to, an id in your pack's namespace shared by the four pieces ('eidolonunchained:hex_helmet' ... 'hex_boots'), e.g. 'mypack:bone_armor'")
    public HexFocusBuilder suit(String suitId) {
        settings.suit = Ids.newId(suitId, "hex suit");
        return this;
    }

    @Info("Required: the deity the suit is sacred gear of. Spirit form (full set + an awakened hexblade bound to this deity) is this god's spirit form, and the crest gem glows in its colour")
    public HexFocusBuilder deity(String deityId) {
        settings.deity = Ids.of(deityId, "deity");
        return this;
    }

    @Info("GeckoLib look 'ns:name' for all four pieces: one model, each piece drawing its own bones (armorHead, armorBody, armorLeftArm, armorRightArm, armorLeftLeg, armorRightLeg, armorLeftBoot, armorRightBoot; a bone named crest_gem glows).\n"
            + "Files: geo/armor/name.geo.json, animations/armor/name.animation.json, textures/armor/name.png (+ name_glowmask.png to glow). With the clips animation.name.dormant|awaken|awakened|sleep the suit has an awakening state; "
            + "textures/armor/name_spirit.png (+ name_spirit_glowmask.png) replace the texture while awakened. Without a geoModel the pieces wear like any KubeJS armour")
    public HexFocusBuilder geoModel(String id) {
        settings.geoModel = Ids.of(id, "hex suit geoModel");
        return this;
    }

    @Info("A lasting potion effect (id, amplifier) while the bonus holds; kept topped up and removed when it stops (a weaker potion of the player's is kept under it and returns). Instant effects, Health Boost and Absorption are rejected (use .attribute for hearts)")
    public HexFocusBuilder effect(String effectId, int amplifier) {
        var id = Ids.of(effectId, "effect");
        var problem = HexSuits.effectProblem(id);
        if (problem != null) throw new IllegalArgumentException("Eidolon Unchained: hex suit effect '" + id + "' " + problem);
        settings.effects.add(new HexFocusItem.Effect(id, Math.max(0, amplifier)));
        return this;
    }

    @Info("An attribute modifier while the bonus holds: (attribute id, amount), as 'addition'")
    public HexFocusBuilder attribute(String attributeId, double amount) {
        return attribute(attributeId, amount, "addition");
    }

    @Info("The same with its operation: 'addition', 'multiply_base' or 'multiply_total'")
    public HexFocusBuilder attribute(String attributeId, double amount, String operation) {
        var op = switch (operation.toLowerCase(java.util.Locale.ROOT)) {
            case "addition" -> AttributeModifier.Operation.ADDITION;
            case "multiply_base" -> AttributeModifier.Operation.MULTIPLY_BASE;
            case "multiply_total" -> AttributeModifier.Operation.MULTIPLY_TOTAL;
            default -> throw new IllegalArgumentException("Eidolon Unchained: attribute operation '" + operation + "' is not 'addition', 'multiply_base' or 'multiply_total'");
        };
        settings.attributes.add(new HexFocusItem.Attr(Ids.of(attributeId, "attribute"), amount, op));
        return this;
    }

    @Info("Replaces the awakening trigger (default: an awakened hexblade bound to the deity in either hand) with a condition on the wearer, e.g. C.player().patron('mypack:god'). The full set is still required")
    public HexFocusBuilder awakenWhen(Condition condition) {
        settings.awakenWhen = condition;
        return this;
    }

    @Info("(wearer, spirit) => ...; every tick while the bonus holds; spirit is true in spirit form")
    public HexFocusBuilder whileWorn(HexSuits.WornFn fn) {
        settings.whileWorn = fn;
        return this;
    }

    @Override
    public Item createObject() {
        if (settings.suit == null) throw new IllegalArgumentException("Eidolon Unchained: hex focus '" + id + "' needs .suit('mypack:name'): the suit it is the focus of");
        if (settings.deity == null) throw new IllegalArgumentException("Eidolon Unchained: hex focus '" + id + "' needs .deity(...): a hex suit is always sacred gear of a god");
        var focus = new HexFocusItem(settings, createItemProperties());
        HexSuits.of(settings.suit).focuses.add(focus);
        return focus;
    }
}
