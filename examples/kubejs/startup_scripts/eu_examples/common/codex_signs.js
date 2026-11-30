// Additional Signs: a codex tab made only for signs, laid out as Eidolon's own Signs tab is (startup scripts, D31).
// The tab has no chapters of its own: it opens straight onto sign-index pages (six tiles per page), and the tiles are
// what make the signs chantable. Each tile's "i" button opens the sign's info: lang 'eu_examples.codex.sign.storm'
// (+ '.title') and the sign itself. A god's signs go in that god's book: Storm is the Apostle of the Soul Deity's (his first stage
// requires it), so this tab and the Storm chapter (apostle_of_the_soul_deity/codex.js) are in his Scripture. Signs of no god stay in
// the standard codex. A scripted sign that no script places on a sign-index page lands on a fallback page in Eidolon's Signs tab.
EidolonUnchained.codex.category('eu_examples:signs')
    .book('eu_examples:scripture_of_the_apostle')
    .icon('minecraft:lightning_rod')
    .color(111, 199, 255)

// The chantable tiles: pages appended straight to the tab's index (up to six signs per page; add more pages for more).
EidolonUnchained.codex.chapter('eu_examples:additional_sign_tiles')
    .appendTo('eu_examples:signs')
    .signIndexPage('eu_examples:storm')
