// Phase 2/3 example: the Apostle's chants and his effigy prayer (startup scripts). Their sign sequences are chant recipes in
// server_scripts/eu_examples/apostle_of_the_soul_deity/recipes.js.

// A deity-bound chant: only for those the Apostle of the Soul Deity acknowledges.
EidolonUnchained.chant('eu_examples:bone_shield')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .minReputation(10)
    .cost(20)
    .cast((level, pos, player) => player.potionEffects.add('minecraft:resistance', 200, 1))

// A deity-bound chant with a targeted path: this is what Deity's Protection casts at whatever hurt the wearer (D35),
// and what an imbued weapon or a mob casts at its target. .protectionCost(1): one soul shard binds it to the enchanted piece.
EidolonUnchained.chant('eu_examples:grave_curse')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .minReputation(0)
    .cost(12)
    .delay(5)
    .protectionCost(1)
    .cast((level, pos, player) => {                       // chanted by hand: curse what the player looks at
        const hit = player.rayTrace(12)
        if (hit.entity) {
            hit.entity.attack(EidolonUnchained.damageSource('eu_examples:necrotic', player), 4)   // Phase 5: the Apostle's necrotic damage
            hit.entity.potionEffects.add('minecraft:wither', 100, 1); hit.entity.potionEffects.add('minecraft:slowness', 100, 1)
        }
    })
    .targetCast((level, caster, target) => {              // retaliation / imbued / mob path
        target.attack(EidolonUnchained.damageSource('eu_examples:necrotic', caster), 4)
        target.potionEffects.add('minecraft:wither', 100, 1)
        target.potionEffects.add('minecraft:slowness', 100, 1)
        level.spawnParticles('minecraft:soul', true, target.x, target.y + 1, target.z, 0.3, 0.5, 0.3, 12, 0.02)
    })

// An effigy prayer for the Apostle of the Soul Deity (Eidolon's PrayerSpell: signs are fixed here, no recipe needed).
EidolonUnchained.prayer('eu_examples:apostle_of_the_soul_deity_prayer')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .reputation(2)
    .power(1.0)
    .signs('eidolon:soul', 'eidolon:wicked', 'eidolon:soul')

// Wave B: a goblet chant. .goblet() needs a goblet of blood within 4 blocks and empties it; the blood binds the creature you
// look at to you (any mob, not only the undead Eidolon's Enthrall takes): it follows you and fights what hurts you.
EidolonUnchained.chant('eu_examples:blood_bond')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .cost(20)
    .delay(8)
    .goblet()
    .notImbuable()
    .canCast((level, pos, player) => {
        const hit = player.rayTrace(8)
        return !!(hit.entity && hit.entity.living && !hit.entity.player)
    })
    .cast((level, pos, player) => {
        const hit = player.rayTrace(8)
        if (hit.entity && EidolonUnchained.enthrall(player, hit.entity))
            level.spawnParticles('minecraft:soul', true, hit.entity.x, hit.entity.y + 1, hit.entity.z, 0.3, 0.5, 0.3, 16, 0.02)
    })

// Wave C: EidolonUnchained.summon(owner, entityType, pos) conjures a mob finalized as summoned and enthralled to the caster (bosses
// too: try 'minecraft:wither'). A skeleton is the Apostle's follower, so this needs the 30 reputation his .enthrallAt asks (deity.js);
// below it nothing spawns and the caster is told. Gear can then be given to the guard: right-click it with armour, a shield or a weapon.
EidolonUnchained.chant('eu_examples:raise_guard')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .cost(30)
    .delay(8)
    .notImbuable()
    .cast((level, pos, player) => {
        const guard = EidolonUnchained.summon(player, 'minecraft:skeleton', pos.relative(player.facing, 2))
        if (guard) level.spawnParticles('minecraft:soul', true, guard.x, guard.y + 1, guard.z, 0.3, 0.5, 0.3, 16, 0.02)
    })

// Wave B: a support chant for mobs with the 'allies' target policy. The caster profile picks its most hurt ally in range (its
// owner and fellow thralls if it is a thrall, its own thralls, and the Apostle's other followers) and mends it.
EidolonUnchained.chant('eu_examples:grave_mend')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .cost(10)
    .delay(4)
    .cast((level, pos, player) => player.heal(4))
    .mobCanCast((level, pos, caster, target) => target && target.health < target.maxHealth)
    .targetCast((level, caster, target) => {
        target.heal(4)
        level.spawnParticles('minecraft:soul', true, target.x, target.y + 1, target.z, 0.3, 0.5, 0.3, 8, 0.02)
    })

EidolonUnchained.caster('eu_examples:grave_mender')
    .chants('eu_examples:grave_mend')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .mana(40, 2)
    .castInterval(60)
    .signDelay(8)
    .range(0, 12)
    .targetPolicy('allies')

// An Apostle of the Soul Deity chant that throws the spear (players: where you look; mobs / imbued / Deity's Protection: at the target).
// The spear (eu_examples:bone_spear) is registered in apostle_of_the_soul_deity/avatar.js.
EidolonUnchained.chant('eu_examples:bone_volley')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .cost(15)
    .delay(6)
    .imbueCost(3)
    .cast((level, pos, player) => EidolonUnchained.projectile(player).entity('eu_examples:bone_spear').speed(1.8).shoot())
    .targetCast((level, caster, target) => EidolonUnchained.projectile(caster).at(target).entity('eu_examples:bone_spear').speed(1.8).shoot())
