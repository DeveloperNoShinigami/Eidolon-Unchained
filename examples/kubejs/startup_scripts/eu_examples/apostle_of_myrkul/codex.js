// Phase 2 example: the Apostle's codex content (startup scripts, decision D31), in his own codex book.
// The pantheon chapter (Light and Dark, in the standard codex) is in common/codex.js; the Storm chapter in common/codex_player_intro.js.
// A codex book: a tab declared .book(id) leaves the standard codex and shows only in that book. The book item is a plain
// KubeJS item; server_scripts/eu_examples/common/codex_books.js opens it on right click and gives it on pledging.
StartupEvents.registry('item', event => {
    event.create('eu_examples:scripture_of_the_apostle').texture('minecraft:item/written_book').maxStackSize(1)
})

EidolonUnchained.codex.category('eu_examples:necromancy')
    .book('eu_examples:scripture_of_the_apostle')            // the book id; here the same as its item's id
    .icon('minecraft:wither_skeleton_skull')
    .color(111, 245, 216)
    .entry('eu_examples:apostle_of_myrkul_lore')

EidolonUnchained.codex.chapter('eu_examples:apostle_of_myrkul_lore')
    .icon('minecraft:wither_skeleton_skull')
    .titlePage('eu_examples.codex.apostle_of_myrkul.intro', 'minecraft:wither_skeleton_skull')
    .textPage('eu_examples.codex.apostle_of_myrkul.body')
    .entityPage('eu_examples:apostle_of_myrkul_avatar', { text: 'eu_examples.codex.apostle_of_myrkul.avatar', rotate: -20,
        animation: 'manifest', then: 'idle', arrivalScale: 0.9, hideBelowGround: true })   // rises out of his rift, then idles at full size
    .ritualPage('eu_examples:storm_rite')            // the ritual's id: its brazier recipe carries the same id
    .ritualPage('eu_examples:pact_of_the_grave')     // Phase 5: pledges the performer to the Apostle of Myrkul
