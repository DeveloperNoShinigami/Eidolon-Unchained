// Phase 6 example: the Eldritch Deity's avatar as an EntityJS GeckoLib entity, with his wisps (scripted, no EU Java of his
// own: delete this folder and nothing of him loads). The model comes from the studio's kit build
// (knowledge/deity-models/eldritch-deity/); its locators name where the effects come from.
// Assets live in kubejs/assets/eu_examples/{geo,animations,textures/entity}. The other avatars: light/, dark/, apostle_of_the_soul_deity/.

StartupEvents.registry('entity_type', event => {
    // The gods stand twice a player (3.6 blocks): his head top is 7.3 blocks at scale 1, so the render scale is 0.5.
    event.create('eu_examples:eldritch_avatar', 'entityjs:mob')
        .sized(1.6, 3.6)
        .mobCategory('misc')
        .modelResource(e => `eu_examples:geo/eldritch_deity.geo.json`)
        .textureResource(e => `eu_examples:textures/entity/eldritch_deity.png`)
        .animationResource(e => `eu_examples:animations/eldritch_deity.animation.json`)
        .newGlowingGeoLayer(layer => layer.textureResource(e => `eu_examples:textures/entity/eldritch_deity_glowmask.png`))
        .modelSize(0.5, 0.5)
        .isPushable(false)
        .setSummonable(true)
        .noEggItem()
        .addAnimationController('idle', 5, ev => { ev.thenLoop(`animation.eldritch_deity.idle`); return true })
    // EU plays 'manifest' when he spawns and 'speak' when his god speaks near him (the deity's .model is this entity type); depart, walk and bless are not wired.
})

// His wisps: soul-teal flames rising inside the four lanterns, motes off the halo's eye and ring, glints at the antler and
// horn tips. They follow the animated model (the lanterns swing, the halo bobs).
var SOUL = [73, 198, 217], SOUL_PALE = [196, 246, 251]
EidolonUnchained.avatarParticles('eu_examples:eldritch_avatar')
    .emit('censer_outer_left_wisp', { particle: 'wisp', color: SOUL_PALE, color2: SOUL, rate: 0.35, scale: 0.18, life: 26, alpha: 0.7, spread: 0.03, velocity: [0, 0.012, 0] })
    .emit('censer_outer_right_wisp', { particle: 'wisp', color: SOUL_PALE, color2: SOUL, rate: 0.35, scale: 0.18, life: 26, alpha: 0.7, spread: 0.03, velocity: [0, 0.012, 0] })
    .emit('censer_inner_left_wisp', { particle: 'wisp', color: SOUL_PALE, color2: SOUL, rate: 0.3, scale: 0.16, life: 24, alpha: 0.7, spread: 0.03, velocity: [0, 0.012, 0] })
    .emit('censer_inner_right_wisp', { particle: 'wisp', color: SOUL_PALE, color2: SOUL, rate: 0.3, scale: 0.16, life: 24, alpha: 0.7, spread: 0.03, velocity: [0, 0.012, 0] })
    .emit('halo_eye_fx', { particle: 'wisp', color: SOUL_PALE, color2: SOUL, rate: 0.25, scale: 0.22, life: 30, alpha: 0.5, spread: 0.08, velocity: [0, 0.006, 0] })
    .emit('halo_ring_fx_left', { particle: 'wisp', color: SOUL, rate: 0.15, scale: 0.15, life: 30, alpha: 0.45, spread: 0.1, velocity: [0, 0.008, 0] })
    .emit('halo_ring_fx_right', { particle: 'wisp', color: SOUL, rate: 0.15, scale: 0.15, life: 30, alpha: 0.45, spread: 0.1, velocity: [0, 0.008, 0] })
    .emit('halo_top_fx', { particle: 'sparkle', color: SOUL_PALE, rate: 0.1, scale: 0.12, life: 14, alpha: 0.8, spread: 0.05 })
    .emit('antler_tip_fx_left', { particle: 'sparkle', color: SOUL_PALE, color2: SOUL, rate: 0.08, scale: 0.1, life: 14, alpha: 0.8, spread: 0.04 })
    .emit('antler_tip_fx_right', { particle: 'sparkle', color: SOUL_PALE, color2: SOUL, rate: 0.08, scale: 0.1, life: 14, alpha: 0.8, spread: 0.04 })
    .emit('horn_tip_left', { particle: 'sparkle', color: SOUL_PALE, color2: SOUL, rate: 0.06, scale: 0.09, life: 12, alpha: 0.8, spread: 0.03 })
    .emit('horn_tip_right', { particle: 'sparkle', color: SOUL_PALE, color2: SOUL, rate: 0.06, scale: 0.09, life: 12, alpha: 0.8, spread: 0.03 })
