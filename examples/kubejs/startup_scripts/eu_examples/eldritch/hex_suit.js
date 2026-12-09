// D61 example: the Eldritch Hex Armor, the hex suit of the Sovereign of the Deep Dark, matching the Sculkbrand (hexblade.js). Same shape as the Soul suit in
// apostle_of_the_soul_deity/hex_suit.js (read its comments): four armour pieces and a focus sharing one suit id; the focus carries the
// god, bonus and model. Worn set + focus held or worn as a charm = bonus; worn set + an awakened Sculkbrand = spirit form (the
// suit's spirit bones and textures/armor/eldritch_hex_armor_spirit.png swap in).
// GeckoLib files (assets/eu_examples): geo/armor/eldritch_hex_armor.geo.json, animations/armor/eldritch_hex_armor.animation.json,
// textures/armor/eldritch_hex_armor.png (+ _glowmask, _spirit, _spirit_glowmask). Item icons: textures/item/eldritch_hex_*.png.
StartupEvents.registry('item', event => {
    var armour = [['helmet', 'Helm'], ['chestplate', 'Cuirass'], ['leggings', 'Greaves'], ['boots', 'Sabatons']]
    armour.forEach(piece => {
        event.create('eu_examples:eldritch_hex_' + piece[0], 'eidolonunchained:hex_' + piece[0])
            .suit('eu_examples:eldritch_hex_armor')                       // required: the suit all five items share
            .displayName('Eldritch Hex ' + piece[1])
            .texture('eu_examples:item/eldritch_hex_' + piece[0])     // the inventory icon: the worn look is the suit's geoModel
            .tier('iron')                                              // KubeJS armour: protection, durability, enchantability (modifyTier(...) to change)
    })

    event.create('eu_examples:eldritch_hex_focus', 'eidolonunchained:hex_focus')
        .suit('eu_examples:eldritch_hex_armor')                           // required
        .deity('eu_examples:eldritch_deity')                // required: the crest glows in his colour; spirit form needs a blade bound to him
        .displayName('Eldritch Hex Focus')
        .texture('eu_examples:item/eldritch_hex_focus')
        .geoModel('eu_examples:eldritch_hex_armor')                       // optional: the GeckoLib look of all four pieces (without it: vanilla armour textures)
        .attribute('minecraft:generic.max_health', 4)                  // +2 hearts ('addition' by default)
        .attribute('minecraft:generic.knockback_resistance', 0.5)              // a vanilla attribute works too: the deep does not shove
        .effect('minecraft:slow_falling', 0)                        // kept topped up, removed when the bonus stops
        .whileWorn((wearer, spirit) => {                               // every tick the bonus holds; spirit = the wearer is in spirit form
            if (spirit && wearer.age % 40 == 0) wearer.potionEffects.add('minecraft:jump_boost', 45, 1)
        })
        // .awakenWhen(EidolonUnchained.conditions.player().patron('eu_examples:eldritch_deity'))   // optional: replaces the awakened-blade trigger
})
