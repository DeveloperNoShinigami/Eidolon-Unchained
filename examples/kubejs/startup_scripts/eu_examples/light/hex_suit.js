// D61 example: the Light Hex Armor, the hex suit of the Unveiling Sun, matching the Sun Blade (hexblade.js). Same shape as the Soul suit in
// apostle_of_the_soul_deity/hex_suit.js (read its comments): four armour pieces and a focus sharing one suit id; the focus carries the
// god, bonus and model. Worn set + focus held or worn as a charm = bonus; worn set + an awakened Sun Blade = spirit form (the
// suit's spirit bones and textures/armor/light_hex_armor_spirit.png swap in).
// GeckoLib files (assets/eu_examples): geo/armor/light_hex_armor.geo.json, animations/armor/light_hex_armor.animation.json,
// textures/armor/light_hex_armor.png (+ _glowmask, _spirit, _spirit_glowmask). Item icons: textures/item/light_hex_*.png.
StartupEvents.registry('item', event => {
    var armour = [['helmet', 'Helm'], ['chestplate', 'Cuirass'], ['leggings', 'Greaves'], ['boots', 'Sabatons']]
    armour.forEach(piece => {
        event.create('eu_examples:light_hex_' + piece[0], 'eidolonunchained:hex_' + piece[0])
            .suit('eu_examples:light_hex_armor')                       // required: the suit all five items share
            .displayName('Light Hex ' + piece[1])
            .texture('eu_examples:item/light_hex_' + piece[0])     // the inventory icon: the worn look is the suit's geoModel
            .tier('iron')                                              // KubeJS armour: protection, durability, enchantability (modifyTier(...) to change)
    })

    event.create('eu_examples:light_hex_focus', 'eidolonunchained:hex_focus')
        .suit('eu_examples:light_hex_armor')                           // required
        .deity('eidolon:light')                // required: the crest glows in his colour; spirit form needs a blade bound to him
        .displayName('Light Hex Focus')
        .texture('eu_examples:item/light_hex_focus')
        .geoModel('eu_examples:light_hex_armor')                       // optional: the GeckoLib look of all four pieces (without it: vanilla armour textures)
        .attribute('minecraft:generic.max_health', 4)                  // +2 hearts ('addition' by default)
        .attribute('eu_examples:radiant_resistance', 0.25, 'multiply_total')   // +25% radiant resistance (the Light's own damage type, light/damage.js)
        .effect('minecraft:fire_resistance', 0)                        // the sun does not burn its wearer
        .whileWorn((wearer, spirit) => {                               // every tick the bonus holds; spirit = the wearer is in spirit form
            if (spirit && wearer.age % 40 == 0) wearer.potionEffects.add('minecraft:regeneration', 45, 0)
        })
        // .awakenWhen(EidolonUnchained.conditions.player().patron('eidolon:light'))   // optional: replaces the awakened-blade trigger
})
