// Additional Signs: a codex tab made only for signs, as Eidolon's own Signs tab is (startup scripts, D31).
// The tab's index lists the Storm sign's chapter, then a sign-index page whose tiles are what make the signs chantable.
// Each tile opens the sign's info page: lang 'eu_examples.codex.sign.storm' (+ '.title') and the sign itself.
// A scripted sign that no script places on a sign-index page lands on a fallback page in Eidolon's Signs tab instead.
EidolonUnchained.codex.category('eu_examples:signs')
    .icon('minecraft:lightning_rod')
    .color(111, 199, 255)

// The chapter about the Storm sign, listed in the tab's index.
EidolonUnchained.codex.chapter('eu_examples:storm_lore')
    .category('eu_examples:signs')
    .icon('minecraft:lightning_rod')
    .titlePage('eu_examples.codex.storm.intro', 'minecraft:lightning_rod')
    .textPage('eu_examples.codex.storm.body')
    .signPage('eu_examples:storm')
    .chantPage('eu_examples.codex.storm.chant', 'eu_examples:call_storm')

// The chantable tiles: pages appended straight to the tab's index (up to six signs per page; add more pages for more).
EidolonUnchained.codex.chapter('eu_examples:additional_sign_tiles')
    .appendTo('eu_examples:signs')
    .signIndexPage('eu_examples:storm')
