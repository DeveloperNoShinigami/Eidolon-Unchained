// Test pack: a second hex suit with an .awakenWhen override (HexSuitGameTests). No GeckoLib model, no textures: the server never needs them.
StartupEvents.registry('item', event => {
    ['helmet', 'chestplate', 'leggings', 'boots'].forEach(piece => {
        event.create('eu_tests:ash_' + piece, 'eidolonunchained:hex_' + piece).suit('eu_tests:ash')
    })
    event.create('eu_tests:ash_focus', 'eidolonunchained:hex_focus')
        .suit('eu_tests:ash')
        .deity('eu_examples:apostle_of_the_soul_deity')
        .effect('minecraft:night_vision', 0)
        .effect('minecraft:jump_boost', 2)      // a strong one: HexSuitGameTests puts a weaker player potion of it under the suit's
        .awakenWhen(EidolonUnchained.conditions.player().patron('eu_examples:apostle_of_the_soul_deity'))   // no blade needed: being his major patron awakens the suit
})
