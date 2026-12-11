// Phase 3 example: a scripted hexblade. Hexblades Renewed's weapon system (awaken on right-click, devotion-scaled
// power, durability as the energy pool, no invulnerability frames, on-hit effects, dialogue) bound to ANY deity:
// here the Apostle of the Soul Deity. It is a KubeJS item of type 'eidolonunchained:hexblade', so texture, name and tier come from KubeJS.
StartupEvents.registry('item', event => {
    event.create('eu_examples:bone_blade', 'eidolonunchained:hexblade')
        .displayName('Bone Blade of the Apostle')
        .texture('eu_examples:item/bone_blade')     // only the break particle: with geoModel the 3D model shows everywhere
        // GeckoLib look in every view (inventory, hand, ground, item frames, other players and mobs): assets/eu_examples/
        // geo/item/bone_blade.geo.json, animations/item/bone_blade.animation.json, textures/item/bone_blade_geo.png
        // (+ _glowmask: the skull's eyes glow) and models/item/bone_blade_geo.json (hand/world display transforms).
        // The blade's energy takes its god's colour (deity.js .energyColor); a blade can override it with .energyColor(core, edge).
        // Awakening plays the 'awaken' transformation (the spine spreads, barbs and horns grow, the skull's jaw drops and its
        // eyes light), loops 'awakened', and on sleep plays 'sleep' back to the 'dormant' blade.
        .geoModel('eu_examples:bone_blade')
        .bladeFx('eu_examples:bone_blade_energy')   // awakened: soul flames pour off every bone segment in the god's colour (fx.js)
        .tier('netherite')
        .attackDamageBaseline(4)                 // dormant damage = baseline + tier bonus
        .speedBaseline(-2.4)
        .maxDamage(1250)                         // the energy pool (drains while awakened, recharges while dormant)
        .deity('eu_examples:apostle_of_the_soul_deity')             // required: devotion with the Apostle of the Soul Deity scales the awakened powers
        .rechargePerTick(5).drainPerTick(2).hitEnergy(10)
        .elementalRatio(10)                      // elemental power = devotion / 10
        .divineDamage('eu_examples:necrotic')   // which of the god's divine damages (default: the first it owns): awakened, the whole hit (damage + elemental power) is necrotic
        .awakenedDamage(devotion => 2 + devotion / 10)
        .awakenedSpeed(devotion => 0.2)
        .onHit((stack, target, attacker, awakened) => {
            if (awakened) {
                target.potionEffects.add('minecraft:wither', 60, 0)
            }
        })
        .whileHeld((player, stack, awakened) => {
            // no swirl particles (ambient false, showParticles false): they pop up in the first-person camera
            if (awakened && player.age % 40 == 0) player.potionEffects.add('minecraft:speed', 45, 0, false, false)
        })
        .dialogue('The grave is patient. I am not.', 'Feed me, and I will remember you.', 'Bones know the way home.')
        .flavor('A blade that hums with the Apostle of the Soul Deity\'s hunger.')
        .awakenedTooltip('Awakened hits wither the target')
        .textColor(0x9AC7A0)
})

// The Blade of the First Grave: the Apostle's first soul blade (bone-cream crossguard, a dark core with a teal soul channel,
// a wrapped grip and a soul-lantern pommel). Awakened, the channel bursts and the soul energy settles into a sword of soul
// light around and past the blade (.bladeFx eu_examples:first_grave_energy, fx.js), in the god's energy colour; sleep draws it back in.
// GeckoLib assets: geo/item/first_grave_blade.geo.json (+ animations, models/item/first_grave_blade_geo.json, textures/item/first_grave_blade_geo[_glowmask].png).
StartupEvents.registry('item', event => {
    event.create('eu_examples:first_grave_blade', 'eidolonunchained:hexblade')
        .displayName('Blade of the First Grave')
        .texture('eu_examples:item/first_grave_blade_geo')   // only the break particle: with geoModel the 3D model shows everywhere
        .geoModel('eu_examples:first_grave_blade')
        .bladeFx('eu_examples:first_grave_energy')
        .tier('netherite')
        .attackDamageBaseline(5)                 // a little heavier than the Bone Blade, a little slower
        .speedBaseline(-2.6)
        .maxDamage(1500)                         // the energy pool
        .deity('eu_examples:apostle_of_the_soul_deity')
        .rechargePerTick(5).drainPerTick(2).hitEnergy(12)
        .elementalRatio(10)
        .divineDamage('eu_examples:necrotic')
        .awakenedDamage(devotion => 3 + devotion / 10)
        .awakenedSpeed(devotion => 0.2)
        .dialogue('The first grave was mine.', 'Every soul remembers its grave.')
        .flavor('Forged beside the first four, before the Apostle had bones to spare.')
        .awakenedTooltip('Awakened, a sword of soul light rises from the channel')
        .textColor(0x6FF5D8)
})

// Mobs wield hexblades too (Wave C): a mob holding a blade in its main hand awakens it when it has a target and the blade is
// fully charged (it must follow the blade's god: a wither skeleton does, or /eu patron set), and puts it to sleep without one.
// The blade's devotion is the thrall owner's reputation, else this profile's .devotion (default 0). A profile with only a
// devotion needs no chants: set it on a mob with EidolonUnchained.caster(mob).setProfile('eu_examples:blade_wielder').
EidolonUnchained.caster('eu_examples:blade_wielder').devotion(60)

// A second hexblade that leaves the defaults alone and switches the other options: no .divineDamage (awakened hits deal
// the Apostle's own divine damage, necrotic), elementalRatio(0) (no elemental power), noInvulnerabilityFrames(false), talkOnAwaken(false), a text colour,
// flavour and Shift tooltip lines, no geoModel (the flat item model), and the default energy (recharge 5, drain 2, hit 10).
StartupEvents.registry('item', event => {
    event.create('eu_examples:hollow_blade', 'eidolonunchained:hexblade')
        .displayName('Hollow Blade')
        .texture('eu_examples:item/bone_blade')
        .tier('iron')
        .deity('eu_examples:apostle_of_the_soul_deity')
        .elementalRatio(0)
        .noInvulnerabilityFrames(false)
        .talkOnAwaken(false)
        .dialogue('Hollow things do not speak.')
        .flavor('Light as a ribcage.')
        .awakenedTooltip('Awakened, it hits no harder than its edge')
        .textColor(0x112233)
})
