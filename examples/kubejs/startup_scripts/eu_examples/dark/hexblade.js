// A Dark hexblade, the Eclipse Blade: a dark-metal hilt with twisted ridges and a purple ring, four claws holding a
// black energy cube. Awakening, the Dark's sign (an eye) opens over the cube (fx eu_examples:dark_eye, keyed in its
// awaken clip) and the cube shrinks as the sword grows out of it (fx eu_examples:eclipse_melt: a soft glow).
// Two looks: .bladeFx(...) draws the blade with the fx effect's particles locked to it (the VFX look: a black core in a
// violet rim, flowing toward the tip); a player who sets the client config hexblades.energy = MODEL sees the textured
// black crystal blade instead.
// GeckoLib assets: geo/item/eclipse_blade.geo.json (+ animations, models/item/eclipse_blade_geo.json,
// textures/item/eclipse_blade_geo[_glowmask].png).
StartupEvents.registry('item', event => {
    event.create('eu_examples:eclipse_blade', 'eidolonunchained:hexblade')
        .displayName('Eclipse Blade')
        .texture('eu_examples:item/eclipse_blade')  // only the break particle: with geoModel the 3D model shows everywhere
        .geoModel('eu_examples:eclipse_blade')
        .bladeFx('eu_examples:eclipse_blade_energy') // the VFX look by default; hexblades.energy = MODEL shows the textures
        .energyColor(0x2C1898, 0x3820B0)            // deep: ~3 wisps overlap per pixel in game and add up to violet, not white
        .tier('netherite')
        .attackDamageBaseline(4)
        .speedBaseline(-2.4)
        .maxDamage(1250)
        .deity('eidolon:dark')
        .rechargePerTick(5).drainPerTick(2).hitEnergy(10)
        .awakenedDamage(devotion => 2 + devotion / 10)
        .flavor('A cube of black light, held in claws of dark metal.')
        .awakenedTooltip('Awakened, the eye opens and a black blade forms from the cube')
        .textColor(0xB58CFF)
})
