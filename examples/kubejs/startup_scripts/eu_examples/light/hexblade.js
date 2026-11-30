// A Light hexblade: the Light's energy colour (deity.js energyColor, gold) shows in its awakened blade of wisps.
// GeckoLib assets: geo/item/sun_blade.geo.json (+ animations, models/item/sun_blade_geo.json, textures/item/sun_blade_geo[_glowmask].png).
StartupEvents.registry('item', event => {
    event.create('eu_examples:sun_blade', 'eidolonunchained:hexblade')
        .displayName('Sun Blade')
        .texture('eu_examples:item/sun_blade')      // only the break particle: with geoModel the 3D model shows everywhere
        .geoModel('eu_examples:sun_blade')
        .wispBlade(true)                            // awakened, the blade is Eidolon's wisps (the modelled energy bone is hidden); without it the bone is drawn with a wreath of flames
        .tier('netherite')
        .attackDamageBaseline(4)
        .speedBaseline(-2.4)
        .maxDamage(1250)
        .deity('eidolon:light')
        .rechargePerTick(5).drainPerTick(2).hitEnergy(10)
        .awakenedDamage(devotion => 2 + devotion / 10)
        .flavor('A broken blade the Light has not finished mending.')
        .awakenedTooltip('Awakened, a blade of gold light rises from the break')
        .textColor(0xFFE675)
})
