// Wave C example: the Light's dialogue (server scripts). Pray Eidolon's Light prayer at an effigy, then type a kind:
// blessing, gift, guidance or talk. Lines are plain text here (lang keys work too); %s = you, %deed:name% = a deed count.
var C = EidolonUnchained.conditions   // var: KubeJS files share one scope, so each file may repeat it

EidolonUnchainedEvents.dialogue(event => {
    const light = event.god('eidolon:light')
        .listen('Speak, %s. The Light listens.')
        .fallback('The Light is silent on that.')
        .goodbye(['goodbye', 'farewell', 'amen'], 'Walk in my light.')

    // the god judges the deeds since your last prayer (light/discoveries.js records them)
    light.prayer('blessing').minReputation(5).cooldown(1200)
        .answer('%deed_since:undead_slain% restless dead have found rest by your hand. Be whole.')
            .when(C.player().deedSincePrayer('eidolon:light', 'undead_slain', 3))
            .run(ctx => ctx.player.potionEffects.add('minecraft:regeneration', 400, 1))   // rewards come only from scripts
        .answer('Give rest to the restless dead, then ask again.')
        .refuse('Not yet.')

    // an offering: what you hold when you pray
    light.prayer('gift').minReputation(20).cooldown(2400)
        .answer('Gold for gold.')
            .when(C.player().holding(C.item('minecraft:gold_ingot')))
            .run(ctx => { ctx.player.mainHandItem.shrink(1); ctx.player.give('minecraft:golden_apple') })
        .refuse('A gift asks a gift. Hold gold when you pray.')

    // Wave D: a fate, the god's task. Guidance hands it out; its objectives count like a prophecy's
    event.fate('eu_examples:light_rest_the_dead').god('eidolon:light')
        .text('Put five of the restless dead to rest.')
        .objective(EidolonUnchained.tasks.on('kill').when(C.entity().undead()).count(5))
        .fulfilled('They rest. So may you, %s.')
        .onComplete(ctx => ctx.player.give('minecraft:golden_apple'))
        .then('eu_examples:light_carry_the_light')
    event.fate('eu_examples:light_carry_the_light').god('eidolon:light')
        .text('Carry my light into the Nether and return.')
        .objective(EidolonUnchained.tasks.dimension('minecraft:the_nether'))
        .fulfilled('Even there my light reached.')
        .onComplete(ctx => EidolonUnchained.player(ctx.player).addReputation('eidolon:light', 10))

    light.prayer('guidance').cooldown(600)
        .answer('I have a task for you, %s.')
            .when(ctx => !EidolonUnchained.pursues(ctx.player, 'eu_examples:light_rest_the_dead') && EidolonUnchained.fulfilled(ctx.player, 'eu_examples:light_rest_the_dead') == 0)
            .run(ctx => EidolonUnchained.giveFate(ctx.player, 'eu_examples:light_rest_the_dead'))
        .answer('The dead gather where no light reaches. Carry a torch below.')

    light.prayer('talk').opensTalk().cooldown(60)
        .answer('Speak, then.')

    // typed talk: any of these words in what you type
    light.topic('undead', 'zombie', 'skeleton', 'the dead').answer('They are souls that forgot the way. Put them to rest.')
    light.topic('apostle', 'myrkul').answer('He keeps what should be let go. You have stopped %deed:apostle_followers_slain% of his.')
})
