// Chant recipes for the chants in startup_scripts/eu_tests/casting_options.js (casting option tests).
// They only use the opt_* signs declared there, so they cannot clash with Eidolon's or the other examples' sequences.
// opt_nether, opt_throws and opt_norecipe have no recipe on purpose.
ServerEvents.recipes(event => {
    event.recipes.eidolon.chant('eu_examples:opt_gate', ['eu_examples:opt_a', 'eu_examples:opt_b', 'eu_examples:opt_a'])
    event.recipes.eidolon.chant('eu_examples:opt_mob', ['eu_examples:opt_b', 'eu_examples:opt_b', 'eu_examples:opt_a'])
    event.recipes.eidolon.chant('eu_examples:opt_mob2', ['eu_examples:opt_b', 'eu_examples:opt_a', 'eu_examples:opt_b'])
    event.recipes.eidolon.chant('eu_examples:opt_nomob', ['eu_examples:opt_a', 'eu_examples:opt_a', 'eu_examples:opt_b'])
    event.recipes.eidolon.chant('eu_examples:opt_short', ['eu_examples:opt_c', 'eu_examples:opt_c'])
    event.recipes.eidolon.chant('eu_examples:opt_long', ['eu_examples:opt_c', 'eu_examples:opt_c', 'eu_examples:opt_a'])
})
