// Wave D example: the Seer (server scripts). He visits villages (config seer.visitChance) or appears through a
// discovery's .summonSeer(chance). Right-click him for a prophecy (answer yes or no in chat); sneak + right-click to trade.
// Yes gives a sealed letter: its tooltip shows the clue and progress; when every objective is met it unseals, and
// opening it writes its letter (default: his message) on the page, the words flash, it burns and becomes research notes.
// Lines are plain text here (lang keys work too).
var C = EidolonUnchained.conditions
var T = EidolonUnchained.tasks

EidolonUnchainedEvents.seer(event => {
    event.trade('8x minecraft:emerald', 'eidolon:parchment', 4)
    event.trade('16x minecraft:emerald', 'minecraft:bone', 'eidolon:soul_shard', 2)

    // offered only when a mineshaft is within seer.detectRadius (64) of him
    event.prophecy('eu_examples:bones_beneath')
        .near('structure', '#minecraft:mineshaft')
        .offer('There are tunnels beneath us, %s, and the dead walk them.', 'Will you go down?')
        .clue('Below, where the miners left their dead.')
        .objective(T.structure('#minecraft:mineshaft'))
        .objective(T.kill('minecraft:zombie', 3))
        .message('You walked among them and came back.', 'Read what I wrote for you: it is the start of a craft.')
        .letter('I saw you before you came, %s: a lamp going down into the dark.',   // written on the page; the message is then said once it burns
            'The dead keep what the living bury. Bones remember the shape of the soul that wore them.',
            'Learn their rites and they will answer to your name.',
            'Carry it, %s.')
        .research('eu_examples:necromantic_rites')

    // Getting started: a god's scripture for those who know its sign. The Light's book waits for the Sacred sign,
    // the Dark's for Wicked. Both hand out the example pack's only scripture for now; swap in each god's own book.
    event.prophecy('eu_examples:scripture_of_light')
        .offeredIf(C.player().knowsSign('eidolon:sacred'))
        .offer('You know the Sacred sign, %s. Its god has words for you.', 'Will you earn them?')
        .clue('Give rest to the restless dead under the night sky.')
        .objective(T.on('kill').when(C.entity().undead()).when(C.night()).count(5))
        .letter('%s,',
            'You gave the restless dead their rest beneath the stars, and the Light saw it done.',
            'Its words are not kept in temples. They are kept in those who act on them.',
            'Read its scripture by daylight, and keep the sign close.')
        .message('The Light keeps its promises. Take its scripture.')
        .onComplete(ctx => ctx.player.give('eu_examples:scripture_of_the_deep'))

    event.prophecy('eu_examples:scripture_of_dark')
        .offeredIf(C.player().knowsSign('eidolon:wicked'))
        .offer('The Wicked sign sits on your tongue, %s.', 'Will you learn what it is for?')
        .clue('Take the lives the Dark asks for.')
        .objective(T.kill('minecraft:villager', 1))
        .objective(T.kill('#minecraft:raiders', 3))
        .letter('%s,',
            'Blood was asked and blood was given. The Dark does not forget a willing hand.',
            'Its scripture will whisper the names of those you have taken. Do not answer them aloud.',
            'I will be watching, as I always am.')
        .message('The Dark remembers who serves it. Take its scripture.')
        .onComplete(ctx => ctx.player.give('eu_examples:scripture_of_the_deep'))
})

EidolonUnchainedEvents.prophecyCompleted('eu_examples:bones_beneath', e => e.player.giveExperiencePoints(50))

// a discovery made within seer.detectRadius of him reaches him; repeatable discoveries (a kill) fire often, so he
// remarks at most once a minute per player
const seerSensedAt = {}
EidolonUnchainedEvents.seerSensed(e => {
    const key = String(e.player.uuid), now = e.server.tickCount
    if (seerSensedAt[key] !== undefined && now - seerSensedAt[key] < 1200) return
    seerSensedAt[key] = now
    e.say('I felt that, %s.')
})
