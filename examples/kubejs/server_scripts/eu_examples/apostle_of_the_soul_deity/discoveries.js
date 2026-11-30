// Phase 4/5 example: discoveries that reward the Apostle's path (server scripts). How discoveries work: common/discoveries.js.
var C = EidolonUnchained.conditions   // Phase 4 condition library (var: KubeJS files share one scope, so each file may repeat it)

EidolonUnchainedEvents.discoveries(event => {
    // Killing a zombie named "The Forgotten" teaches Necromantic Rites, if the Apostle of the Soul Deity regards you at all.
    event.discover('eu_examples:forgotten_lore')
        .on('kill')
        .when(C.entity('minecraft:zombie').named('The Forgotten'))
        .when(C.player().reputation('eu_examples:apostle_of_the_soul_deity', 0))
        .grantResearch('eu_examples:necromantic_rites')
        .message('eu_examples.discovery.forgotten')

    // Enthralling any undead with Eidolon's enthrall chant (also hands over notes on Necromantic Rites).
    event.discover('eu_examples:thrall_master')
        .on('enthrall')
        .when(C.entity().undead())
        .grantFact('eu_examples:thrall_master')
        .grantNotes('eu_examples:necromantic_rites')   // research notes to finish at a research table
        .message('eu_examples.discovery.thrall')

    // Reaching a fortress while the Apostle of the Soul Deity regards you. (Not the Dark: Eidolon caps Dark reputation at 3 until the player
    // knows its "Sacrifice Mob" research, so a Dark >= 10 condition can't pass early in a playthrough.)
    event.discover('eu_examples:fortress_omen')
        .on('structure', 'minecraft:fortress')
        .when(C.player().reputation('eu_examples:apostle_of_the_soul_deity', 10))
        .reputation('eu_examples:apostle_of_the_soul_deity', 3)
        .run(ctx => ctx.player.tell('§5The fortress walls hum; the Apostle of the Soul Deity has walked these halls.'))

    // Phase 5: callings. A god calls the player; they answer in chat (deity(...).calling sets the words).
    event.discover('eu_examples:apostle_of_the_soul_deity_calls')
        .on('kill')
        .when(C.entity('minecraft:zombie').named('The Forgotten'))
        .offersPatronage('eu_examples:apostle_of_the_soul_deity')   // once (the default): the Apostle of the Soul Deity asks a single time
})
