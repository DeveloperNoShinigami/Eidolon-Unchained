// Altar pieces and incense (startup scripts). Both go into Eidolon's own maps once every mod has set up.

// A soul lantern on an altar counts as a light piece: power 2, capacity 1 (Eidolon's lantern is power 1, capacity 1).
// Blocks only: Eidolon looks altar pieces up by block, so '#tags' are refused.
EidolonUnchained.altarEntry('minecraft:soul_lantern').light().power(2).capacity(1)

// A bone block counts as a skull piece.
EidolonUnchained.altarEntry('minecraft:bone_block').skull().capacity(1)

// The incense item is an ordinary KubeJS item; put it in Eidolon's censer and light it with flint and steel.
StartupEvents.registry('item', event => {
    event.create('eu_examples:grave_incense').texture('eidolon:item/gloom_incense')
})

// Every living thing within 8 blocks gets Slowness II and Night Vision once a second while it burns (30 s),
// and the censer sends up soul flames.
EidolonUnchained.incense('eu_examples:grave_incense')
    .item('eu_examples:grave_incense')
    .duration(20 * 30)
    .color(90, 200, 220)
    .range(8)
    .effect('minecraft:slowness', 1)
    .effect('minecraft:night_vision', 0, 20 * 15)
    .onTick((level, pos, age) => {
        if (age % 40 == 0) level.spawnParticles('minecraft:soul_fire_flame', true, pos.x + 0.5, pos.y + 1, pos.z + 0.5, 0.3, 0.3, 0.3, 6, 0.01)
    })
