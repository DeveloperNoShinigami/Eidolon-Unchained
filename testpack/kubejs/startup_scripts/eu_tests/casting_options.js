// Casting options example (startup scripts): declares one thing for every builder option the other examples do not use, so the
// game tests in CastingGameTests can prove each option's effect. The chant sign sequences are in
// server_scripts/eu_tests/casting_options.js. Nothing here is meant as a model of good design.

// ---- signs: .color(packed), .color(r, g, b), .hidden() (the sprite is shared with eu_examples:storm) ----
EidolonUnchained.sign('eu_examples:opt_a').sprite('eu_examples:particle/storm_sign').color(0x10AA20)
EidolonUnchained.sign('eu_examples:opt_b').sprite('eu_examples:particle/storm_sign').color(200, 100, 50)
EidolonUnchained.sign('eu_examples:opt_c').sprite('eu_examples:particle/storm_sign').color(1, 2, 3).hidden()   // hidden: off the fallback codex page

// ---- runes: no .sprite (defaults to eu_examples:rune/opt_rune) and no .effect (always passes); an effect that reads the sequence ----
EidolonUnchained.rune('eu_examples:opt_rune')
EidolonUnchained.rune('eu_examples:opt_rune_len').sprite('eu_examples:rune/tempest')
    .effect(seq => seq.toArray().length == 1 ? 'pass' : 'fail')

// ---- chants ----
// Player gates: deity + minReputation, a canCast and a .requires that a test flips through the player's NBT, clamped shard costs.
EidolonUnchained.chant('eu_examples:opt_gate').testOnly()
    .cost(7).delay(3)
    .deity('eu_examples:apostle_of_the_soul_deity').minReputation(3)
    .imbueCost(9)          // clamped to 4
    .protectionCost(0)     // clamped to 1
    .canCast((level, pos, player) => !player.persistentData.contains('eu_opt_deny'))
    .requires(ctx => !(ctx.player && ctx.player.persistentData.contains('eu_opt_unmet')))
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'gate'))

// Mob path: mobCast (not targetCast), mobCanCast, a .requires on the target, kept off imbued weapons.
EidolonUnchained.chant('eu_examples:opt_mob').testOnly()
    .cost(4).delay(0)
    .notImbuable().imbueCost(1).protectionCost(3)
    .requires(ctx => !(ctx.entity && ctx.entity.persistentData.contains('eu_opt_unmet')))
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'mob'))
    .mobCast((level, pos, caster, target) => caster.persistentData.putString('eu_opt_mob', 'mobCast:' + (target ? 'T' : 'N')))
    .mobCanCast((level, pos, caster, target) => !caster.persistentData.contains('eu_opt_mob_block'))

// A second mob chant (rotation, per-chant cooldown).
EidolonUnchained.chant('eu_examples:opt_mob2').testOnly()
    .cost(2).delay(0)
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'mob2'))
    .mobCast((level, pos, caster, target) => caster.persistentData.putString('eu_opt_mob', 'mob2'))

// No mob path (neither mobCast nor targetCast): a mob skips it. No .delay: Eidolon's default (10).
EidolonUnchained.chant('eu_examples:opt_nomob').testOnly()
    .cost(1)
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'nomob'))

// A mob path but no chant recipe: a mob cannot chant what has no signs.
EidolonUnchained.chant('eu_examples:opt_norecipe').testOnly()
    .cost(1)
    .cast((level, pos, player) => {})
    .mobCast((level, pos, caster, target) => caster.persistentData.putString('eu_opt_mob', 'norecipe'))

// Every script body throws: the game logs it and carries on (canCast / mobCanCast read as false).
EidolonUnchained.chant('eu_examples:opt_throws').testOnly()
    .cost(3)
    .canCast((level, pos, player) => { throw 'canCast boom' })
    .cast((level, pos, player) => { throw 'cast boom' })
    .mobCast((level, pos, caster, target) => { throw 'mobCast boom' })
    .mobCanCast((level, pos, caster, target) => { throw 'mobCanCast boom' })

// .requires(condition object) from the condition library: only holds in the Nether.
EidolonUnchained.chant('eu_examples:opt_nether').testOnly()
    .requires(EidolonUnchained.conditions.dimension('minecraft:the_nether'))
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'nether'))
    .mobCast((level, pos, caster, target) => caster.persistentData.putString('eu_opt_mob', 'nether'))

// .goblet(): needs a filled goblet within 4 blocks and empties it, for players and mobs.
EidolonUnchained.chant('eu_examples:opt_goblet').testOnly()
    .goblet()
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'goblet'))
    .mobCast((level, pos, caster, target) => caster.persistentData.putString('eu_opt_mob', 'goblet'))

// A chant that is the start of a longer one (commit window): opt_c, opt_c and opt_c, opt_c, opt_a.
EidolonUnchained.chant('eu_examples:opt_short').testOnly().cost(2).delay(2)
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'short'))
EidolonUnchained.chant('eu_examples:opt_long').testOnly().cost(2).delay(2)
    .cast((level, pos, player) => player.persistentData.putString('eu_opt_cast', 'long'))

// ---- mob caster profiles ----
// Every field the dark_caster example leaves out: a rotation with a per-chant cooldown, no regeneration, no line of sight,
// no melee suppression, the nearest-player policy (any case), a deity (its mobs follow that god).
EidolonUnchained.caster('eu_examples:opt_caster')
    .chants('eu_examples:opt_mob', 'eu_examples:opt_mob2', 'eu_examples:opt_nomob')
    .deity('eu_examples:apostle_of_the_soul_deity')
    .mana(80, 0)
    .castInterval(5)
    .signDelay(1)
    .range(1, 30)
    .requireLineOfSight(false)
    .cooldown('eu_examples:opt_mob', 200)
    .targetPolicy('NEAREST_PLAYER')
    .suppressMeleeWhileCasting(false)

// Out-of-range values are clamped: mana >= 0, castInterval >= 0, signDelay >= 1, max range >= min range.
EidolonUnchained.caster('eu_examples:opt_caster_clamped')
    .chants('eu_examples:opt_mob')
    .mana(-5, -1).castInterval(-3).signDelay(0).range(10, 4)

// The third target policy.
EidolonUnchained.caster('eu_examples:opt_caster_allies')
    .chants('eu_examples:opt_mob')
    .targetPolicy('allies')
