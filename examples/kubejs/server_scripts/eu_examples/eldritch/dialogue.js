// Wave C example: the Eldritch Deity's dialogue (server scripts). A higher god: he barely speaks. One kind, a high gate,
// a long wait, and silence when he will not answer.
var C = EidolonUnchained.conditions

EidolonUnchainedEvents.dialogue(event => {
    event.god('eu_examples:eldritch_deity')
        .listen('...')
        .prayer('guidance').minReputation(30).cooldown(24000)
        .answer('Below. Deeper.')
        .refuse()                                 // silence
})
