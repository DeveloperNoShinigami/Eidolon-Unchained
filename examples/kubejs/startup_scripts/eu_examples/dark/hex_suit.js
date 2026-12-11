// D61 example: the Dark Hex Armor, the hex suit of the Black Eclipse, matching the Eclipse Blade (hexblade.js). Same shape as the Soul suit in
// apostle_of_the_soul_deity/hex_suit.js (read its comments): four armour pieces and a focus sharing one suit id; the focus carries the
// god, bonus and model. Worn set + focus held or worn as a charm = bonus; worn set + an awakened Eclipse Blade = spirit form (the
// suit's spirit bones and textures/armor/dark_hex_armor_spirit.png swap in).
// GeckoLib files (assets/eu_examples): geo/armor/dark_hex_armor.geo.json, animations/armor/dark_hex_armor.animation.json,
// textures/armor/dark_hex_armor.png (+ _glowmask, _spirit, _spirit_glowmask). Item icons: textures/item/dark_hex_*.png.
StartupEvents.registry('item', event => {
    var armour = [['helmet', 'Helm'], ['chestplate', 'Cuirass'], ['leggings', 'Greaves'], ['boots', 'Sabatons']]
    armour.forEach(piece => {
        event.create('eu_examples:dark_hex_' + piece[0], 'eidolonunchained:hex_' + piece[0])
            .suit('eu_examples:dark_hex_armor')                       // required: the suit all five items share
            .displayName('Dark Hex ' + piece[1])
            .texture('eu_examples:item/dark_hex_' + piece[0])     // the inventory icon: the worn look is the suit's geoModel
            .tier('iron')                                              // KubeJS armour: protection, durability, enchantability (modifyTier(...) to change)
    })

    event.create('eu_examples:dark_hex_focus', 'eidolonunchained:hex_focus')
        .suit('eu_examples:dark_hex_armor')                           // required
        .deity('eidolon:dark')                // required: the crest glows in his colour; spirit form needs a blade bound to him
        .displayName('Dark Hex Focus')
        .texture('eu_examples:item/dark_hex_focus')
        .geoModel('eu_examples:dark_hex_armor')                       // optional: the GeckoLib look of all four pieces (without it: vanilla armour textures)
        .attribute('minecraft:generic.max_health', 4)                  // +2 hearts ('addition' by default)
        .attribute('eu_examples:umbral_resistance', 0.25, 'multiply_total')    // +25% umbral resistance (the Dark's own damage type, dark/damage.js)
        .effect('minecraft:night_vision', 0)                        // the dark holds no secrets from its wearer
        .whileWorn((wearer, spirit) => {                               // every tick the bonus holds; spirit = the wearer is in spirit form
            if (spirit && wearer.age % 40 == 0) wearer.potionEffects.add('minecraft:speed', 45, 0)
        })
        // .awakenWhen(EidolonUnchained.conditions.player().patron('eidolon:dark'))   // optional: replaces the awakened-blade trigger
})
