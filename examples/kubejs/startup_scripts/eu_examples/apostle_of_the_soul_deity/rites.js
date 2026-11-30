// Phase 5 example: the Apostle's patron rite (startup scripts). Its brazier recipe is in server_scripts/eu_examples/apostle_of_the_soul_deity/recipes.js.
// Patron rites: completing one pledges the performer (the nearest player) to the god (the rite that ends a pledge is
// common/rites.js). A major god won't share its follower: if the performer already follows another major god, the brazier
// refuses at once, the pedestals keep their items and the reagent comes back.
EidolonUnchained.ritual('eu_examples:pact_of_the_grave')
    .symbol('eidolon:particle/summon_ritual')
    .color(111, 245, 216)
    .grantsPatron('eu_examples:apostle_of_the_soul_deity')

// Wave C: a summoning rite. .summons(entity, count) conjures them when the rite starts, enthralled to whoever stands at the brazier
// (the nearest player). Skeletons are the Apostle's followers, so the rite is refused, with the reagent given back, below his
// .enthrallAt reputation (deity.js). Its brazier recipe is in server_scripts/eu_examples/apostle_of_the_soul_deity/recipes.js.
EidolonUnchained.ritual('eu_examples:bone_guard')
    .symbol('eidolon:particle/summon_ritual')
    .color(111, 245, 216)
    .summons('minecraft:skeleton', 2)
