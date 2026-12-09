// Phase 2 example: scripted chants not bound to a god (startup scripts). Their sign sequences are chant recipes in
// server_scripts/eu_examples/common/chants.js.

// A plain chant: a lightning strike where the caster aims (on the first creature, or at the first wall, within 8 blocks, else 8 blocks
// ahead). It is the effect eu_examples:call_storm (common/fx.js), not a vanilla bolt: a vanilla bolt sets fire and
// burns whoever stands in it, the caster too when nothing is in range. fxHits deals the strike's damage (6, plus
// 4 s of burning) to what stands in it, never to the caster.
// .imbueCost(2): two soul shards (two reagent slots) imbue it into a weapon at the worktable (D35).
EidolonUnchained.chant('eu_examples:call_storm')
    .requires(ctx => String(ctx.level.dimension) != 'minecraft:the_nether')   // Phase 4: a plain function works wherever a condition does
    .imbueCost(2)
    .cost(30)
    .delay(8)
    .castFx('eu_examples:call_storm')
    .canCast((level, pos, player) => level.isRaining() || player.isCreative())
    .cast((level, pos, player) => {
        const at = EidolonUnchained.fxAim(player, 8)
        EidolonUnchained.playFx(level, 'eu_examples:call_storm', at, player.yaw, 0, {})
        // the burning is damage.json's "fire": 4 (fxHits sets it, and the codex page burns its target the same)
        EidolonUnchained.fxHits(level, 'eu_examples:call_storm', player, at, player.yaw, {}, target => target.attack(level.damageSources().lightningBolt(), 6))
        try { level.playSound(null, at.x(), at.y(), at.z(), 'minecraft:entity.lightning_bolt.thunder', 'weather', 2, 1) } catch (e) { }
    })

// .notImbuable(): this chant can never be imbued into a weapon (the worktable and EidolonUnchained.imbued(stack).imbue refuse it).
EidolonUnchained.chant('eu_examples:hollow_whisper')
    .notImbuable()
    .cost(5)
    .cast((level, pos, player) => player.tell('A hollow whisper.'))

// Winter Wave (Winter, Wind, Magic, Winter; recipe in server_scripts/eu_examples/common/chants.js): a row of ice spikes
// runs along the ground the way the caster faces and stops on the first creature or wall within 7 blocks. Each spike
// freezes what stands in it once per cast (4 freezing damage, Slowness II for 3 s), timed by the effect's damage.json.
// One chain (effect-logic 3.13): while chanting, the caster holds the right arm straight out and an ice ball grows in
// front of the hand with each sign (.castFx: the effect's ball.json). On the cast the signs collapse into it, the hand
// sweeps it away, it leaves on the cast animation's release event and dips into the ground a block ahead, where the ice
// row starts. castDelay holds the effect and its damage back until the ball lands (release + flight - the dip frame).
// The poses are a Blockbench animation file (assets/eu_examples/player_animation/winter_wave.json, Player Animator);
// without Player Animator the body stays still and the ball, effect and damage play the same.
EidolonUnchained.chant('eu_examples:winter_wave')
    .cost(20)
    .delay(8)
    .chantAnimation('eu_examples:winter_wave_chant')
    .castAnimation('eu_examples:winter_wave_cast')
    .castFx('eu_examples:winter_wave')
    .cast((level, pos, player) => {
        const at = player.position()
        const length = EidolonUnchained.fxRay(player, 7)
        const opts = { length: length, delay: EidolonUnchained.castDelay('eu_examples:winter_wave') }
        EidolonUnchained.playFx(level, 'eu_examples:winter_wave', at, player.yaw, 0, opts)
        EidolonUnchained.fxHits(level, 'eu_examples:winter_wave', player, at, player.yaw, opts, target => {
            target.attack(level.damageSources().freeze(), 4)
            target.potionEffects.add('minecraft:slowness', 60, 1)
        })
    })