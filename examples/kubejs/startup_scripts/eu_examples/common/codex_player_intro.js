// Player Intro: a codex tab that walks a player through the mod in play order (startup scripts, D31).
// The first chapters are open; the others show as blank locked slots in the index until the player does something, through the
// chapter locks .requiresDiscovery(id) / .requiresFact(id) (also .requiresResearch, .requiresSign, .requiresReputation).
// The discoveries and facts that open them are in server_scripts/eu_examples/common/guide_progress.js.
// Items open chapters from their tooltip (codex in the hotbar, hold the Open Codex key): a chapter's icon and title-page
// items link by themselves, .linkItems(...) adds more.
// Text is in assets/eu_examples/lang/en_us.json under eu_examples.codex.guide.*; titlePage('k') shows 'k.title' above 'k'.
EidolonUnchained.codex.category('eu_examples:player_intro')
    .icon('eidolon:codex')
    .color(214, 190, 120)
    .before('eu_examples:dev_tutorial')             // the tab's place: right before the dev tab (.after(id) and .order(n) also work)

// Open from the start
EidolonUnchained.codex.chapter('eu_examples:guide_start')
    .category('eu_examples:player_intro')
    .icon('eidolon:codex')
    .titlePage('eu_examples.codex.guide.start.intro')
    .textPage('eu_examples.codex.guide.start.keys')
    .textPage('eu_examples.codex.guide.start.links')
    .textPage('eu_examples.codex.guide.start.next')

EidolonUnchained.codex.chapter('eu_examples:guide_gods')
    .category('eu_examples:player_intro')
    .icon('minecraft:nether_star')
    .titlePage('eu_examples.codex.guide.gods.intro')
    .textPage('eu_examples.codex.guide.gods.rules')
    .textPage('eu_examples.codex.guide.gods.pledge')
    .ritualPage('eu_examples:vow_of_light')
    .ritualPage('eu_examples:vow_of_night')
    .ritualPage('eu_examples:pact_of_the_grave')
    .ritualPage('eu_examples:renunciation')
    .textPage('eu_examples.codex.guide.gods.next')

EidolonUnchained.codex.chapter('eu_examples:guide_callings')
    .category('eu_examples:player_intro')
    .icon('minecraft:bell')
    .titlePage('eu_examples.codex.guide.callings.intro')
    .textPage('eu_examples.codex.guide.callings.answer')
    .textPage('eu_examples.codex.guide.callings.when')
    .textPage('eu_examples.codex.guide.callings.next')

// Opens when the player pledges to a god (fact granted on patronChanged)
EidolonUnchained.codex.chapter('eu_examples:guide_reputation')
    .category('eu_examples:player_intro')
    .icon('eidolon:soul_shard')
    .requiresFact('eu_examples:guide_pledged')
    .titlePage('eu_examples.codex.guide.reputation.intro')
    .textPage('eu_examples.codex.guide.reputation.stages')
    .textPage('eu_examples.codex.guide.reputation.mana')
    .textPage('eu_examples.codex.guide.reputation.next')

// Open from the start
EidolonUnchained.codex.chapter('eu_examples:guide_chanting')
    .category('eu_examples:player_intro')
    .icon('minecraft:lightning_rod')
    .titlePage('eu_examples.codex.guide.chanting.intro')
    .textPage('eu_examples.codex.guide.chanting.slots')
    .textPage('eu_examples.codex.guide.chanting.cost')
    .textPage('eu_examples.codex.guide.chanting.next')

// Open from the start, next to Chanting: one Storm chapter with the sign, its chant and its ritual together
EidolonUnchained.codex.chapter('eu_examples:storm_lore')
    .category('eu_examples:player_intro')
    .icon('minecraft:lightning_rod')
    .titlePage('eu_examples.codex.storm.intro')                            // heading: '.intro.title'
    .textPage('eu_examples.codex.storm.body')
    .signPage('eu_examples:storm')
    .chantPage('eu_examples.codex.storm.chant', 'eu_examples:call_storm')   // Call of the Storm
    .ritualPage('eu_examples:storm_rite')                                  // Storm Rite

// Opens after the first chant cast (discovery eu_examples:guide_first_chant)
EidolonUnchained.codex.chapter('eu_examples:guide_imbuing')
    .category('eu_examples:player_intro')
    .icon('minecraft:golden_sword')
    .requiresDiscovery('eu_examples:guide_first_chant')
    .titlePage('eu_examples.codex.guide.imbuing.intro')
    .textPage('eu_examples.codex.guide.imbuing.how')
    .textPage('eu_examples.codex.guide.imbuing.protect')
    .textPage('eu_examples.codex.guide.imbuing.next')

// Opens after casting from an imbued weapon or holding a hexblade (fact eu_examples:guide_weapons)
EidolonUnchained.codex.chapter('eu_examples:guide_hexblades')
    .category('eu_examples:player_intro')
    .icon('eu_examples:bone_blade')
    .requiresFact('eu_examples:guide_weapons')
    .titlePage('eu_examples.codex.guide.hexblades.intro')
    .textPage('eu_examples.codex.guide.hexblades.awaken')
    .textPage('eu_examples.codex.guide.hexblades.divine')
    .textPage('eu_examples.codex.guide.hexblades.next')

// Opens with the pledge, like Reputation and Mana
EidolonUnchained.codex.chapter('eu_examples:guide_damage')
    .category('eu_examples:player_intro')
    .icon('minecraft:wither_skeleton_skull')
    .requiresFact('eu_examples:guide_pledged')
    .titlePage('eu_examples.codex.guide.damage.intro')
    .textPage('eu_examples.codex.guide.damage.rules')
    .textPage('eu_examples.codex.guide.damage.followers')
    .textPage('eu_examples.codex.guide.damage.next')

// Opens when the player holds a brazier (discovery eu_examples:guide_brazier)
EidolonUnchained.codex.chapter('eu_examples:guide_rituals')
    .category('eu_examples:player_intro')
    .icon('eidolon:brazier')
    .requiresDiscovery('eu_examples:guide_brazier')
    .titlePage('eu_examples.codex.guide.rituals.intro')
    .textPage('eu_examples.codex.guide.rituals.parts')
    .textPage('eu_examples.codex.guide.rituals.next')

// Opens after the first completed ritual (discovery eu_examples:guide_first_ritual)
EidolonUnchained.codex.chapter('eu_examples:guide_altar')
    .category('eu_examples:player_intro')
    .icon('eidolon:censer')
    .requiresDiscovery('eu_examples:guide_first_ritual')
    .linkItems('eu_examples:grave_incense', 'minecraft:soul_lantern', 'minecraft:bone_block')   // more items that open it (the icon links by itself)
    .titlePage('eu_examples.codex.guide.altar.intro')
    .textPage('eu_examples.codex.guide.altar.pack')
    .textPage('eu_examples.codex.guide.altar.incense')
    .textPage('eu_examples.codex.guide.altar.next')

// Opens when the player holds note-taking tools (discovery eu_examples:guide_notes)
EidolonUnchained.codex.chapter('eu_examples:guide_research')
    .category('eu_examples:player_intro')
    .icon('eidolon:notetaking_tools')
    .requiresDiscovery('eu_examples:guide_notes')
    .titlePage('eu_examples.codex.guide.research.intro')
    .textPage('eu_examples.codex.guide.research.discoveries')
    .textPage('eu_examples.codex.guide.research.end')
