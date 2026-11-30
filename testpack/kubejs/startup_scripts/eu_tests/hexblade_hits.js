// Test-only hexblade whose .onHit counts its calls on the target (persistent data 'eu_hexblade_hits'), so WeaponsGameTests can
// prove a hit fires .onHit exactly once for a mob wielder and for a player, and that a mob keeps the target's invulnerability frames.
StartupEvents.registry('item', event => {
    event.create('eu_examples:counting_blade', 'eidolonunchained:hexblade')
        .texture('eu_examples:item/bone_blade')
        .tier('iron')
        .deity('eu_examples:apostle_of_the_soul_deity')
        .onHit((stack, target, attacker, awakened) => {
            target.persistentData.putInt('eu_hexblade_hits', target.persistentData.getInt('eu_hexblade_hits') + 1)
            target.persistentData.putBoolean('eu_hexblade_awakened', awakened)
        })
})
