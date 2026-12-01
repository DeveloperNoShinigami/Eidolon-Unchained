// D61 example: a hex suit, the Apostle's Bone Armor, matching the Bone Blade (hexblade.js). A hex suit is four KubeJS armour
// pieces ('eidolonunchained:hex_helmet' | 'hex_chestplate' | 'hex_leggings' | 'hex_boots', each with .suit(id)) and one
// 'eidolonunchained:hex_focus' with the same .suit(id): the focus carries the deity, effects, attributes and options, and every suit needs one.
//  - The focus's effects and attributes apply while all four pieces are worn AND the focus is held in either hand or worn as a charm
//    (Curios charm slot; the focus is tagged curios:charm for you). They go the moment either stops holding.
//  - The crest gem glows in the god's colour while the full set is worn.
//  - Spirit form: the full set + an awakened hexblade bound to the same god in either hand (here the Bone Blade). The suit's
//    model has the clips dormant / awaken / awakened / sleep, so they play when the blade awakens or sleeps. This suit's
//    spirit layers are bones in its own model, revealed by the awaken clip; a suit may instead ship
//    textures/armor/<name>_spirit.png (+ _spirit_glowmask.png, same size and UVs as the main texture) to swap while awakened.
// GeckoLib files (assets/eu_examples): geo/armor/apostle_bone_armor.geo.json, animations/armor/apostle_bone_armor.animation.json,
// textures/armor/apostle_bone_armor.png (+ _glowmask). Item icons: textures/item/apostle_bone_*.png (placeholders).
StartupEvents.registry('item', event => {
    var armour = [['helmet', 'Helm'], ['chestplate', 'Cuirass'], ['leggings', 'Greaves'], ['boots', 'Sabatons']]
    armour.forEach(piece => {
        event.create('eu_examples:apostle_bone_' + piece[0], 'eidolonunchained:hex_' + piece[0])
            .suit('eu_examples:apostle_bone_armor')                   // required: the suit all five items share
            .displayName("Apostle's Bone " + piece[1])
            .texture('eu_examples:item/apostle_bone_' + piece[0])     // the inventory icon: the worn look is the suit's geoModel
            .tier('iron')                                              // KubeJS armour: protection, durability, enchantability (modifyTier(...) to change)
    })

    event.create('eu_examples:apostle_bone_focus', 'eidolonunchained:hex_focus')
        .suit('eu_examples:apostle_bone_armor')                        // required
        .deity('eu_examples:apostle_of_the_soul_deity')                // required: the crest glows in his colour; spirit form needs a blade bound to him
        .displayName("Apostle's Bone Focus")
        .texture('eu_examples:item/apostle_bone_focus')
        .geoModel('eu_examples:apostle_bone_armor')                    // optional: the GeckoLib look of all four pieces (without it: vanilla armour textures)
        .attribute('minecraft:generic.max_health', 4)                  // +2 hearts ('addition' by default)
        .attribute('eu_examples:necrotic_resistance', 0.25, 'multiply_total')   // +25% necrotic resistance ('addition' | 'multiply_base' | 'multiply_total')
        .effect('minecraft:fire_resistance', 0)                        // kept topped up, removed when the bonus stops
        .whileWorn((wearer, spirit) => {                               // every tick the bonus holds; spirit = the wearer is in spirit form
            if (spirit && wearer.age % 40 == 0) wearer.potionEffects.add('minecraft:speed', 45, 0)
        })
        // .awakenWhen(EidolonUnchained.conditions.player().patron('eu_examples:apostle_of_the_soul_deity'))   // optional: replaces the awakened-blade trigger
})
