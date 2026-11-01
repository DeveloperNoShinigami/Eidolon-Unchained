// What opens the Player Intro's hidden chapters (server scripts). The chapters are in
// startup_scripts/eu_examples/common/codex_player_intro.js; each is locked with .requiresDiscovery(id) or .requiresFact(id).
// Discoveries are synced to the client, so a chapter can wait on a discovery directly; where no discovery trigger
// exists (pledging, imbued casts) a fact is granted from the matching event instead.
// /eu discoveries reset forgets the discoveries again (testing); facts stay.
EidolonUnchainedEvents.discoveries(event => {
    // Imbuing: the first chant the player casts, any chant
    event.discover('eu_examples:guide_first_chant').on('chant')

    // Rituals: holding a brazier
    event.discover('eu_examples:guide_brazier').on('equip', 'eidolon:brazier')

    // Altar and Incense: the first ritual the player completes, any ritual
    event.discover('eu_examples:guide_first_ritual').on('ritual')

    // Crafting: holding a crucible
    event.discover('eu_examples:guide_crucible').on('equip', 'eidolon:crucible')
    // Research: holding note-taking tools
    event.discover('eu_examples:guide_notes').on('equip', 'eidolon:notetaking_tools')

    // Hexblades (one of two ways): holding any hexblade
    event.discover('eu_examples:guide_hexblade')
        .on('equip')
        .when(ctx => ctx.item != null && EidolonUnchained.hexblade(ctx.item).isHexblade())
        .grantFact('eu_examples:guide_weapons')
})

// Reputation and Mana, and Divine Damage: pledging to any god (by rite, calling or command)
EidolonUnchainedEvents.patronChanged(e => {
    if (e.granted) guideFact(e.player, 'eu_examples:guide_pledged')
})

// Hexblades (the other way): casting a chant from an imbued weapon
EidolonUnchainedEvents.imbueCast(e => {
    if (e.entity.player) guideFact(e.entity, 'eu_examples:guide_weapons')
})

function guideFact(player, fact) {
    const helper = EidolonUnchained.player(player)
    if (!helper.knowsFact(fact)) helper.grantFact(fact)
}
