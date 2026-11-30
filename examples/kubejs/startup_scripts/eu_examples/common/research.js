// Research (startup scripts). Necromantic Rites gates the Apostle's stages (apostle_of_the_soul_deity/deity.js).
var C = EidolonUnchained.conditions   // var: KubeJS files share one scope, so each file may repeat it
var T = EidolonUnchained.tasks

EidolonUnchained.research('eu_examples:necromantic_rites')
    .stars(2)
    // where the notes come from (with Notetaking Tools)
    .foundOn('minecraft:soul_sand')                                       // right-click the block (Eidolon's own way)
    .foundOn('minecraft:wither_skeleton')                                 // right-click the mob
    .foundBy('kill', C.entity('minecraft:skeleton'), C.night())           // any trigger + conditions: uses up one tool
    .foundBy('structure', C.structure('minecraft:fortress'))
    .maxFound(2)                                                          // each .foundBy gives notes at most twice per player

    .random(false)                                                        // only our sets (true: beside 2 of Eidolon's random tasks)

    // step 1: every task here must be done before the card can be submitted
    .task(1, T.kill('minecraft:zombie', 3))
    .task(1, T.items('minecraft:bone', 8))

    // step 2
    .task(2, T.on('kill').when(C.entity().undead()).when(C.night()).count(5)
        .text('Put five undead to rest by night')
        .icon('minecraft:wither_skeleton_skull')
        .onComplete(ctx => ctx.player.tell('The night remembers your work.')))
    .task(2, T.xp(3))

    .onResearchComplete(ctx => {
        ctx.player.give('eidolon:soul_shard')
        ctx.player.runCommandSilent('title @s actionbar {"text":" The Apostle of the Soul Deity marks your name","color":"dark_aqua"}')
    })
