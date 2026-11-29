// A ready-made play space for the example content (server scripts): /eu_sandbox builds it around you and sets you up.
// The platform runs south of where you stand: the goblet altar and a pen of mobs on the left (Blood Bond), a Grave Mender
// thrall mending a wounded cow in the middle, and a brazier with the Storm Rite's copper already on its stone hands on the right
// (put the lightning rod in, then light it with the flint and steel).
// You become the Apostle of Myrkul's follower (reputation 40, his book), know soul/storm/death/blood/wicked with
// G = soul, H = storm, J = death, K = blood, and get 200 mana. It rains, so Call of the Storm answers. Run it again to rebuild.
const EU_SANDBOX_HELP = [
    '§b[EU sandbox] §7G soul, H storm, J death, K blood. Press X to stop a chant.',
    '§7 Call of the Storm: §fG H G§7 (look at a mob while it rains)',
    '§7 Blood Bond: §fJ K J§7 near the goblets, looking at a mob in the pen (empties a goblet)',
    '§7 Bone Volley: §fG J G§7   Grave Curse: §fJ wicked J§7 (slot it from the codex)',
    '§7 Grave Mend: §fG G J§7 heals you; the Grave Mender husk mends its hurt allies by itself',
    '§7 Storm Rite: put the lightning rod in the brazier, then light it with flint and steel. Your book: Scripture of the Apostle.',
]

function euBuildSandbox(player) {
    const server = player.server, level = player.level
    const x = player.blockX, y = player.blockY, z = player.blockZ
    const run = cmd => server.runCommandSilent(cmd)
    const at = (dx, dy, dz) => `${x + dx} ${y + dy} ${z + dz}`
    const fill = (a, b, block) => run(`fill ${at(a[0], a[1], a[2])} ${at(b[0], b[1], b[2])} ${block}`)
    const set = (dx, dy, dz, block) => run(`setblock ${at(dx, dy, dz)} ${block}`)

    // Eidolon's altars and stone hands come waterlogged from /setblock unless told otherwise
    // ground and air, with lanterns set into the floor so it reads in the rain
    run(`kill @e[type=!player,x=${x - 9},y=${y - 1},z=${z - 3},dx=18,dy=8,dz=20]`)
    fill([-9, 0, -3], [9, 7, 17], 'minecraft:air')
    fill([-9, -1, -3], [9, -1, 17], 'minecraft:polished_deepslate')
    for (let dx = -8; dx <= 8; dx += 4) for (let dz = -2; dz <= 16; dz += 6) set(dx, -1, dz, 'minecraft:sea_lantern')

    // left: the goblet altar (two goblets of pig blood) and the pen
    set(-5, 0, 3, 'eidolon:stone_altar[waterlogged=false]'); set(-4, 0, 3, 'eidolon:stone_altar[waterlogged=false]')
    set(-5, 1, 3, 'eidolon:goblet{type:"minecraft:pig"}'); set(-4, 1, 3, 'eidolon:goblet{type:"minecraft:pig"}')
    fill([-8, 0, 8], [-2, 0, 13], 'minecraft:dark_oak_fence'); fill([-7, 0, 9], [-3, 0, 12], 'minecraft:air')

    // right: the brazier with the Storm Rite's four copper ingots on stone hands
    set(5, 0, 6, 'eidolon:brazier')
    for (const [dx, dz] of [[3, 6], [7, 6], [5, 4], [5, 8]]) set(dx, 0, dz, 'eidolon:stone_hand[waterlogged=false]{stack:{id:"minecraft:copper_ingot",Count:1b}}')

    // the mobs
    const spawn = (type, dx, dz, nbt) => {
        const e = level.createEntity(type)
        e.setPosition(x + dx + 0.5, y, z + dz + 0.5)
        e.mergeNbt(Object.assign({ PersistenceRequired: true }, nbt || {}))
        e.spawn()
        return e
    }
    spawn('minecraft:husk', -6, 10); spawn('minecraft:pig', -4, 11); spawn('minecraft:cow', -5, 12); spawn('minecraft:sheep', -3, 9)
    const mender = spawn('minecraft:husk', 0, 11, { CustomName: '{"text":"Grave Mender"}',
        ForgeData: { eidolonunchained: { caster: { profile: 'eu_examples:grave_mender' } } } })
    const patient = spawn('minecraft:cow', 1, 12, { CustomName: '{"text":"Wounded Thrall"}' })
    EidolonUnchained.enthrall(player, mender); EidolonUnchained.enthrall(player, patient)
    patient.setHealth(3)

    // the player
    const eu = player.data.eidolon
    run(`eu patron set ${player.username} eu_examples:apostle_of_myrkul`)   // gives his book (codex_books.js)
    eu.grantResearch('eu_examples:necromantic_rites')
    eu.setReputation('eu_examples:apostle_of_myrkul', 40)
    for (const s of ['eidolon:soul', 'eu_examples:storm', 'eidolon:death', 'eidolon:blood', 'eidolon:wicked']) eu.grantSign(s)
    ;['eidolon:soul', 'eu_examples:storm', 'eidolon:death', 'eidolon:blood'].forEach((s, i) => eu.chant.assign(i, s))
    eu.soul().setMaxMana(200); eu.soul().setMana(200)
    if (!player.inventory.contains(Item.of('minecraft:lightning_rod'))) player.give('minecraft:lightning_rod')
    if (!player.inventory.contains(Item.of('minecraft:flint_and_steel'))) player.give('minecraft:flint_and_steel')
    if (!player.inventory.contains(Item.of('eu_examples:scripture_of_the_apostle'))) player.give('eu_examples:scripture_of_the_apostle')
    run('weather rain 24000'); run('time set day')
    run(`tp ${player.username} ${x + 0.5} ${y} ${z + 0.5} 0 10`)   // yaw 0 faces south, over the platform
    // Wave C: thrall gear, raising a guard and the bone guard rite
    for (const gear of ['minecraft:iron_helmet', 'minecraft:iron_chestplate', 'minecraft:shield', 'minecraft:iron_sword'])
        if (!player.inventory.contains(Item.of(gear))) player.give(gear)
    EU_SANDBOX_HELP.forEach(l => player.tell(l))
    player.tell('§b[EU sandbox] §7Raise Guard: §fK G K§7 (30 reputation with the Apostle) summons a skeleton thrall; the Bone Guard rite (skeleton skull, 4 bones) summons two')
    player.tell('§b[EU sandbox] §7Thrall gear: right-click your Grave Mender with armour, the shield or the sword (it is returned if replaced); sneak + empty hand takes it back, armour first')
}

ServerEvents.commandRegistry(event => {
    const { commands: Commands } = event
    event.register(Commands.literal('eu_sandbox').requires(s => s.hasPermission(2))
        .executes(c => { euBuildSandbox(c.source.playerOrException); return 1 }))
})
