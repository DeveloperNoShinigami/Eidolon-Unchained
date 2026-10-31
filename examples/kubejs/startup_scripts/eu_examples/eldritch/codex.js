// Phase 6 example: the Eldritch Deity's lore, an entry beside the Apostle of Myrkul's in the necromancy category
// (apostle_of_myrkul/codex.js lists it).
EidolonUnchained.codex.chapter('eu_examples:eldritch_deity_lore')
    .icon('minecraft:sculk_shrieker')
    .titlePage('eu_examples.codex.eldritch_deity.intro')     // shows '.intro.title' above '.intro'
    .textPage('eu_examples.codex.eldritch_deity.body')
    .textPage('eu_examples.codex.eldritch_deity.body2')
    .textPage('eu_examples.codex.eldritch_deity.warden')
    .entityPage('eu_examples:eldritch_avatar', { text: 'eu_examples.codex.eldritch_deity.avatar', rotate: -20 })
