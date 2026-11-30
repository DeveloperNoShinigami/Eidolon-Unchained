// Phase 6 example: the Eldritch Deity's lore, in his own codex book (see apostle_of_the_soul_deity/codex.js for how books work).
StartupEvents.registry('item', event => {
    event.create('eu_examples:scripture_of_the_deep', 'eidolonunchained:codex_book').geoModel('eu_examples:scripture_of_the_deep')
})

EidolonUnchained.codex.category('eu_examples:deep_dark')
    .book('eu_examples:scripture_of_the_deep')
    .icon('minecraft:sculk_shrieker')
    .color(41, 223, 235)
    .entry('eu_examples:eldritch_deity_lore')

EidolonUnchained.codex.chapter('eu_examples:eldritch_deity_lore')
    .icon('minecraft:sculk_shrieker')
    .titlePage('eu_examples.codex.eldritch_deity.intro')     // shows '.intro.title' above '.intro'
    .textPage('eu_examples.codex.eldritch_deity.body')
    .textPage('eu_examples.codex.eldritch_deity.body2')
    .textPage('eu_examples.codex.eldritch_deity.warden')
    .entityPage('eu_examples:eldritch_avatar', { text: 'eu_examples.codex.eldritch_deity.avatar', rotate: -20 })
