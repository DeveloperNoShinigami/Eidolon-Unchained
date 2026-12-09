// An Eldritch hexblade, the Sculkbrand: a greatsword with sculk energy in a channel between two honed steel edges, and
// vines that wrap the edges. Awakened, the channel fills with Eidolon's wisps (locked to the blade: .bladeFx); the modelled glow core (energy_fill bones)
// is the backup a player can pick with the client config hexblades.energy = MODEL. The vines and the front/back pulses always draw.
// GeckoLib assets: geo/item/sculkbrand.geo.json (+ animations, models/item/sculkbrand_geo.json, textures/item/sculkbrand_geo[_glowmask].png).
StartupEvents.registry('item', event => {
    event.create('eu_examples:sculkbrand', 'eidolonunchained:hexblade')
        .displayName('Sculkbrand')
        .texture('eu_examples:item/sculkbrand')     // only the break particle: with geoModel the 3D model shows everywhere
        .geoModel('eu_examples:sculkbrand')
        .bladeFx('eu_examples:sculkbrand_energy')   // the channel's wisps, locked to the blade (fx.js)
        .energyColor(0x29DFEB, 0x0F6E7D)            // the sculk teal of the model's channel
        .tier('netherite')
        .attackDamageBaseline(6)
        .speedBaseline(-2.8)                        // a greatsword: heavier and slower than the Sun Blade
        .maxDamage(1500)
        .deity('eu_examples:eldritch_deity')
        .rechargePerTick(5).drainPerTick(2).hitEnergy(10)
        .awakenedDamage(devotion => 3 + devotion / 10)
        .flavor('Steel the deep dark has grown into.')
        .awakenedTooltip('Awakened, the sculk in its channel wakes and the vines take hold')
        .textColor(0x49C6D9)
})
