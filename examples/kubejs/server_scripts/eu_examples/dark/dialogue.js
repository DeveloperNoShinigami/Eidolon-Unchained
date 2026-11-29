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

    dark.prayer('talk').opensTalk().cooldown(60).answer('Whisper, then.')
    dark.topic('light', 'sun').answer('Light makes shadows. Remember that.')
})
