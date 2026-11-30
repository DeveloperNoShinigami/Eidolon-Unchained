// Wave C example: scripted effigies. Eidolon prays, sacrifices and burns prayer incense only at an effigy within 4 blocks;
// a block of type 'eidolonunchained:effigy' is a real one (stand it on an altar like Eidolon's own). These three are
// PLACEHOLDERS: they borrow Eidolon's own effigy models and a plain grey pillar, the final god effigies are a later step.

StartupEvents.registry('block', event => {
    // Any god's prayers count here, as at Eidolon's own effigies (no .deity). Eidolon's straw effigy model.
    event.create('eu_examples:plain_effigy', 'eidolonunchained:effigy')
        .displayName('Plain Effigy')
        .model('eidolon:item/straw_effigy')
        .tagBlock('minecraft:mineable/pickaxe')

    // Only prayers to the Apostle of the Soul Deity count here: another god's prayer, sacrifice or incense is refused with an
    // action-bar line. Eidolon's unholy effigy model, a faint glow (KubeJS lightLevel, 0..1) and a custom shape.
    event.create('eu_examples:apostle_effigy', 'eidolonunchained:effigy')
        .displayName('Effigy of the Apostle')
        .deity('eu_examples:apostle_of_the_soul_deity')
        .model('eidolon:item/unholy_effigy')
        .lightLevel(0.4)
        .box(2, 0, 4, 10, 16, 12)                  // boxes are authored facing north and turn with the block
        .requiresTool()
        .tagBlock('minecraft:mineable/pickaxe')

    // The GeckoLib look: assets/eu_examples/geo/block/placeholder_effigy.geo.json, animations/block/placeholder_effigy.animation.json
    // (the idle clip bobs the head), textures/block/placeholder_effigy_geo.png. Add placeholder_effigy_geo_glowmask.png to make
    // parts glow. The inventory icon is the flat item texture eu_examples:item/placeholder_effigy.
    event.create('eu_examples:placeholder_effigy', 'eidolonunchained:effigy')
        .displayName('Placeholder Effigy')
        .deity('eidolon:light')
        .geoModel('eu_examples:placeholder_effigy')
        .tagBlock('minecraft:mineable/pickaxe')
})
