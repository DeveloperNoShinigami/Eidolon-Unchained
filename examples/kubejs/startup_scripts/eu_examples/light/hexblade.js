// A Light hexblade: awakened, a blade of gold light rises from the break (.bladeFx, fx.js eu_examples:sun_blade_energy),
// in the Light's energy colour (deity.js energyColor). A player who sets the client config hexblades.energy = MODEL sees
// the modelled energy blade instead.
// GeckoLib assets: geo/item/sun_blade.geo.json (+ animations, models/item/sun_blade_geo.json, textures/item/sun_blade_geo[_glowmask].png).
StartupEvents.registry('item', event => {
    event.create('eu_examples:sun_blade', 'eidolonunchained:hexblade')
        .displayName('Sun Blade')
        .texture('eu_examples:item/sun_blade')      // only the break particle: with geoModel the 3D model shows everywhere
        .geoModel('eu_examples:sun_blade')
        .bladeFx('eu_examples:sun_blade_energy')    // the VFX look (the modelled energy bone is hidden)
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
