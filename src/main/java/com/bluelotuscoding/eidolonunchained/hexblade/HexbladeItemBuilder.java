package com.bluelotuscoding.eidolonunchained.hexblade;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.item.custom.HandheldItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * KubeJS item type {@code 'eidolonunchained:hexblade'} (also {@code 'hexblade'}): Hexblades Renewed's weapon system
 * with any deity. Everything a sword builder has (tier, attackDamageBaseline, speedBaseline, texture, displayName…)
 * plus the hexblade parts below. Registered in {@code StartupEvents.registry('item', …)} like any KubeJS item.
 */
public class HexbladeItemBuilder extends HandheldItemBuilder {
    public transient final HexbladeItem.Settings settings = new HexbladeItem.Settings();

    public HexbladeItemBuilder(ResourceLocation id) {
        super(id, 3F, -2.4F);
        maxDamage = 1250;                 // the energy pool (Hexblades' patron tier: 1250)
    }

    @Info("""
            GeckoLib look 'ns:name': the 3D model everywhere, GUI slots included (texture() is then only the break particle).
            Files: geo/item/name.geo.json, animations/item/name.animation.json (clips awaken, awakened, sleep and dormant: all four are required, or no awakening state plays),
            textures/item/name_geo.png (+ name_geo_glowmask.png to glow), models/item/name_geo.json (display transforms)""")
    public HexbladeItemBuilder geoModel(String id) {
        settings.geoModel = new ResourceLocation(id);
        return this;
    }

    /** With geoModel: the item model is the display model (builtin/entity), so the GeckoLib renderer draws every view, GUI included. */
    @Override
    public void generateAssetJsons(AssetJsonGenerator generator) {
        if (settings.geoModel == null || modelJson != null) {
            super.generateAssetJsons(generator);
            return;
        }
        var model = new JsonObject();
        model.addProperty("parent", HexbladeGeo.displayModel(settings.geoModel).toString());
        var particle = new JsonObject();
        particle.addProperty("particle", textureJson.has("layer0") ? textureJson.get("layer0").getAsString()
                : settings.geoModel.getNamespace() + ":item/" + settings.geoModel.getPath() + "_geo");
        model.add("textures", particle);
        generator.json(AssetJsonGenerator.asItemModelLocation(id), model);
    }

    @Info("Required: the deity the blade is bound to. Devotion (reputation) with it scales the awakened powers, and awakened hits deal its divine damage")
    public HexbladeItemBuilder deity(String deityId) {
        settings.deity = Ids.of(deityId, "deity");
        return this;
    }

    @Info("Energy recharged per tick while dormant (default 5); also the reserve kept when the blade sleeps")
    public HexbladeItemBuilder rechargePerTick(int energy) {
        settings.rechargePerTick = Math.max(0, energy);
        return this;
    }

    @Info("Energy drained per tick while awakened (default 2)")
    public HexbladeItemBuilder drainPerTick(int amount) {
        settings.drainPerTick = Math.max(0, amount);
        return this;
    }

    @Info("Energy restored per hit (default 10)")
    public HexbladeItemBuilder hitEnergy(int amount) {
        settings.hitEnergy = Math.max(0, amount);
        return this;
    }

    @Info("Which of the god's divine damages awakened hits deal, e.g. 'eu_examples:necrotic' (default: the first the god owns). Awakened, the whole hit (weapon damage plus elemental power) is that damage; dormant hits stay physical")
    public HexbladeItemBuilder divineDamage(String damageId) {
        settings.divineDamage = Ids.of(damageId, "divine damage");
        return this;
    }

    @Info("Elemental power = devotion / ratio while awakened, added to a .divineDamage blade's hit (default 10; 0 disables)")
    public HexbladeItemBuilder elementalRatio(double ratio) {
        settings.elementalRatio = ratio;
        return this;
    }

    @Info("(devotion) => extra attack damage while awakened (default devotion / 10)")
    public HexbladeItemBuilder awakenedDamage(HexbladeItem.DevotionFn fn) {
        settings.awakenedDamage = fn;
        return this;
    }

    @Info("(devotion) => extra attack speed while awakened (default 0)")
    public HexbladeItemBuilder awakenedSpeed(HexbladeItem.DevotionFn fn) {
        settings.awakenedSpeed = fn;
        return this;
    }

    @Info("(stack, target, attacker, awakened) => …; runs on every hit, awakened or not")
    public HexbladeItemBuilder onHit(HexbladeItem.HitFn fn) {
        settings.onHit = fn;
        return this;
    }

    @Info("(player, stack, awakened) => …; every tick while held (Hexblades' hex bonus)")
    public HexbladeItemBuilder whileHeld(HexbladeItem.HeldFn fn) {
        settings.whileHeld = fn;
        return this;
    }

    @Info("Lines the blade says (one at random) when it awakens")
    public HexbladeItemBuilder dialogue(String... lines) {
        settings.dialogue = List.of(lines);
        return this;
    }

    @Info("Italic flavour text in the blade's colour")
    public HexbladeItemBuilder flavor(String... lines) {
        var out = new ArrayList<Component>();
        for (var l : lines) out.add(Component.literal(l));
        settings.flavor = out;
        return this;
    }

    @Info("Extra lines shown while Shift is held")
    public HexbladeItemBuilder awakenedTooltip(String... lines) {
        var out = new ArrayList<Component>();
        for (var l : lines) out.add(Component.literal(l));
        settings.awakenedTooltip = out;
        return this;
    }

    @Info("Text colour for flavour and dialogue (0xRRGGBB)")
    public HexbladeItemBuilder textColor(int rgb) {
        settings.textColor = rgb & 0xFFFFFF;
        return this;
    }

    @Info("The colour of the blade's energy (the wisps the awakened blade is made of): core and edge as 0xRRGGBB. Default: the god's own .energyColor, else its signature colour")
    public HexbladeItemBuilder energyColor(int core, int edge) {
        settings.energyColor = new EnergyColors.Pair(core & 0xFFFFFF, edge & 0xFFFFFF);
        return this;
    }

    @Info("The awakened blade is drawn from Eidolon's wisp particles filling the model's edge_l<k>/edge_r<k>/blade_tip locators, and the modelled 'energy' bone is hidden. Default false: the modelled energy bone is drawn, with a wreath of the god's coloured flames")
    public HexbladeItemBuilder wispBlade(boolean value) {
        settings.wispBlade = value;
        return this;
    }

    @Info("The awakened blade is drawn by an fx effect (EidolonUnchained.fx): its preset's emitters with shape type 'blade' fill the model's edge_l<k>/edge_r<k>/blade_tip locators with particles locked to the blade (they move with it every frame). The modelled 'energy' bone is hidden, as with .wispBlade")
    public HexbladeItemBuilder bladeFx(String fx) {
        settings.bladeFx = com.bluelotuscoding.eidolonunchained.api.Ids.of(fx, "blade fx");
        return this;
    }

    @Info("Hits ignore invulnerability frames (Hexblades' behaviour; default true)")
    public HexbladeItemBuilder noInvulnerabilityFrames(boolean value) {
        settings.noInvulnerabilityFrames = value;
        return this;
    }

    public HexbladeItemBuilder talkOnAwaken(boolean value) {
        settings.talkOnAwaken = value;
        return this;
    }

    @Override
    public Item createObject() {
        if (settings.deity == null) throw new IllegalArgumentException("Eidolon Unchained: hexblade '" + id + "' needs .deity(...): a hexblade is always bound to a god");
        return new HexbladeItem(settings, toolTier, (int) attackDamageBaseline, speedBaseline, createItemProperties());
    }
}
