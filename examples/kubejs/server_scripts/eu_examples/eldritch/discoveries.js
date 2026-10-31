// Phase 6 example: how the Eldritch Deity calls a player (server scripts). A higher god: he calls only those who have
// walked the deep dark unheard and then stand in an ancient city.
var C = EidolonUnchained.conditions

EidolonUnchainedEvents.discoveries(event => {
    event.discover('eu_examples:eldritch_deity_calls')
        .on('structure', 'minecraft:ancient_city')
        .when(C.player().advancement('minecraft:adventure/avoid_vibration'))
        .offersPatronage('eu_examples:eldritch_deity')   // once: he asks a single time
})
