// Eidolon's own recipe types from server scripts (no datapack): crucible, worktable, the three other brazier rituals,
// dye and athame foraging. Field names are exactly what Eidolon's serializers read.
ServerEvents.recipes(event => {
    // Crucible: result, then the steps in order. Each step: the items thrown in, then how many stirs (default 0).
    event.recipes.eidolon.crucible('2x eidolon:death_essence', [
        { items: ['minecraft:rotten_flesh', 'minecraft:bone_meal'] },
        { items: ['eidolon:soul_shard'], stirs: 2 }
    ])

    // Worktable: result, 3x3 pattern, the 4 reagent slots (one character each, space = empty), and the key for both.
    event.recipes.eidolon.worktable('eidolon:unholy_symbol', [' s ', 'sbs', ' s '], 'd  d', {
        s: 'minecraft:stick',
        b: 'minecraft:bone',
        d: 'eidolon:death_essence'
    })

    // Summoning ritual: entity, reagent, pedestal items, focus items. Recipe id: minecraft:summon_skeleton.
    event.recipes.eidolon.ritual_brazier_summoning('minecraft:skeleton', 'minecraft:charcoal',
        ['minecraft:bone', 'minecraft:bone', 'minecraft:arrow', 'eidolon:soul_shard'], [])
        .count(2)
        .healthRequirement(4)

    // Command ritual: commands (one or a list), colour (int), reagent, pedestal items, focus items. Needs an .id().
    event.recipes.eidolon.ritual_brazier_command(['weather clear', 'time set day'], 0xFFD040, 'minecraft:sunflower',
        ['minecraft:glowstone_dust', 'minecraft:glowstone_dust', 'eidolon:soul_shard'], [])
        .symbol('eidolon:particle/harmony_sign')
        .id('eu_examples:clear_skies_rite')

    // Location ritual: a structure tag (no '#'), reagent, pedestal items, focus items. Recipe id: minecraft:locate_village.
    event.recipes.eidolon.ritual_brazier_location('minecraft:village', 'minecraft:map',
        ['minecraft:compass', 'minecraft:emerald', 'minecraft:bread'], [])

    // Dye: result, ingredients (the dyed item keeps its NBT and takes the dye's colour).
    event.recipes.eidolon.dye('eidolon:warlock_boots', ['#forge:dyes', 'eidolon:warlock_boots'])

    // Athame foraging: right-clicking a plant (bush, flower, leaves, crop, vine) with an athame sometimes cuts it and
    // drops the output. Only plants: Eidolon's athame ignores other blocks. About 1 click in 15 pays out (Looting helps).
    event.recipes.eidolon.athame_foraging('eidolon:avennian_sprig', 'minecraft:fern')
})
