// Wave C example: the Dark's dialogue (server scripts). Pray Eidolon's Dark prayer at an effigy, then type a kind.
var C = EidolonUnchained.conditions

EidolonUnchainedEvents.dialogue(event => {
    const dark = event.god('eidolon:dark')
        .listen('You call in the dark, %s. I am here.')
        .goodbye(['goodbye', 'leave me'], 'The night keeps your secrets.')

    // the place matters: only at night, and only with a filled goblet near the effigy
    dark.prayer('blessing').minReputation(5).cooldown(1200)
        .answer('Blood at night. Good. See as I see.')
            .when(C.night()).when(C.goblet(true))
            .run(ctx => ctx.player.potionEffects.add('minecraft:night_vision', 2400, 0))
        .answer('Come back when the sun is gone, with blood in the cup.')
        .refuse()                                 // no lines: silence

    // a demanded kill: another player slain within 8 blocks of the effigy, within 5 minutes (any trigger kind works)
    dark.prayer('hunt').minReputation(20).cooldown(2400)
        .answer('A life given in my sight. Take its strength.')
            .demand('Spill a mortal\'s blood before my effigy.')
            .until('kill', C.entity('minecraft:player'), 300)
            .run(ctx => ctx.player.potionEffects.add('minecraft:strength', 2400, 1))
        .refuse('Then you are not ready.')
            .run(ctx => ctx.player.potionEffects.add('minecraft:blindness', 200, 0))   // the cost (also when the time runs out)

    dark.prayer('talk').opensTalk().cooldown(60).answer('Whisper, then.')
    dark.topic('light', 'sun').answer('Light makes shadows. Remember that.')
})
