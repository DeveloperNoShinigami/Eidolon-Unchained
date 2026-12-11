// Phase 2 example: script-authored codex content shared by several gods (startup scripts, decision D31): the pantheon
// chapter (Light and Dark). The Storm chapter is in codex_player_intro.js and its sign tile in codex_signs.js, the Apostle's
// category and chapter in apostle_of_the_soul_deity/codex.js, and the Dev Tutorial tab in codex_dev_tutorial.js.
// The pantheon: Eidolon's own deities as EntityJS avatars, each on a bestiary spread (name and text facing the model).
// Each steps out of its gate when the page is reached: arrivalScale shrinks it while the gate is up (the gate is larger
// than the deity), then it eases back to full size for the idle; hideBehind (blocks behind the avatar, just past the back
// of each gate) hides it until it comes through.
EidolonUnchained.codex.chapter('eu_examples:pantheon')
    .category('eidolon:theurgy')
    .icon('minecraft:nether_star')
    .entityPage('eu_examples:light_avatar', { text: 'eu_examples.codex.pantheon.light',
        animation: 'manifest', then: 'idle', arrivalScale: 0.6, hideBehind: 2.25 })
    .entityPage('eu_examples:dark_avatar', { text: 'eu_examples.codex.pantheon.dark',
        animation: 'manifest', then: 'idle', arrivalScale: 0.55, hideBehind: 2.15 })
    .ritualPage('eu_examples:vow_of_light')           // Phase 5: pledges to the Light
    .ritualPage('eu_examples:vow_of_night')           // Phase 5: pledges to the Dark
    .ritualPage('eu_examples:renunciation')           // Phase 5: ends every pledge

// Winter Wave: a chant of no god, so its chapter sits in the standard codex (Eidolon's Spells tab). The fx page plays
// the cast as the game does, from the spell's own data: the reader's figure in its chant and cast animations, the signs
// building the ring, the ball, release, dip and the effect. Every .chantPage of a chant with a castFx gets one right
// after it (.fxPage places one only for a spell the chapter has no chant page for).
EidolonUnchained.codex.chapter('eu_examples:winter_wave')
    .category('eidolon:spells')
    .icon('minecraft:packed_ice')
    .titlePage('eu_examples.codex.winter_wave.intro')
    .chantPage('eu_examples.codex.winter_wave.chant', 'eu_examples:winter_wave')