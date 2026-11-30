// Wave C example: the Apostle of the Soul Deity's dialogue (server scripts). A lesser god: easy to talk to, quick to speak.
// Pray his prayer (soul, wicked, soul) at an effigy, then type a kind.
var C = EidolonUnchained.conditions

EidolonUnchainedEvents.dialogue(event => {
    const apostle = event.god('eu_examples:apostle_of_the_soul_deity')
        .listen('Ah, %s. Ask, and be quick about it.')
        .fallback('I have nothing to say about that.')
        .speechCooldown(300)                  // he may seek you out every 5 minutes at most

    apostle.prayer('blessing').minReputation(10).cooldown(1200)
        .answer('Bones remember strength. Take some of mine.')
            .run(ctx => ctx.player.potionEffects.add('minecraft:resistance', 600, 0))
        .refuse('You have not earned my bones.')
            .run(ctx => ctx.player.potionEffects.add('minecraft:weakness', 200, 0))   // a cost for asking too soon or too early

    // a demand: he names his price first, and the gift waits until a filled goblet stands before his effigy (2 minutes)
    apostle.prayer('gift').minReputation(5).cooldown(1200)
        .answer('The cup is full. Take this, and remember who gave it.')
            .demand('Blood first, %s. Fill a goblet before my effigy.')
            .until(C.goblet(true), 120)
            .run(ctx => ctx.player.give('minecraft:bone_block'))
        .refuse('No blood, no gift.')                 // also said when the two minutes run out

    apostle.prayer('talk').opensTalk().cooldown(60).answer('Sit. Speak.')
    apostle.topic('death', 'dying', 'die').answer('Death is a door. I keep the key.')
    apostle.topic('villager', 'villagers').answer('%deed:villagers_slain% of them, so far. I keep count.')
})

EidolonUnchainedEvents.discoveries(event => {
    // Deed memory: the Apostle counts every villager you kill...
    event.discover('eu_examples:apostle_counts_villagers').on('kill').when(C.entity('minecraft:villager')).repeatable()
        .deed('eu_examples:apostle_of_the_soul_deity', 'villagers_slain')

    // ...and when the time is right he seeks you out, once: five or more, at night, and not mid-fight. If he can't speak
    // yet (his speech limit, or you are talking to another god) it waits for the next check, every 5 seconds.
    event.discover('eu_examples:apostle_seeks_the_killer').on('time')
        .when(C.player().deed('eu_examples:apostle_of_the_soul_deity', 'villagers_slain', 5))
        .when(C.night())
        .when(C.player().inCombat().not())
        .speaks('eu_examples:apostle_of_the_soul_deity', '%deed:villagers_slain% living souls, %s. You harvest well.',
            'Come to my effigy. I have work for such hands.')
        .run(ctx => {
            // Wave D: offer a fate here, e.g. EidolonUnchained.fate('eu_examples:the_harvest').offer(ctx.player)
        })
})
