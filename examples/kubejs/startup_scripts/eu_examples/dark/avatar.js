// Phase 3 showcase: the Dark's avatar as an EntityJS GeckoLib entity (user, 2026-09-30: "since we have EntityJS we can use
// it instead of our own entity model builder, at least for now"). The deity avatar comes from the studio's Blockbench file
// (geo/animation converted by knowledge/deity-models/tools/bb2gecko.py).
// Assets live in kubejs/assets/eu_examples/{geo,animations,textures/entity}. The other avatars: apostle_of_the_soul_deity/avatar.js, light/avatar.js.

StartupEvents.registry('entity_type', event => {
    // ---- deity avatar: idle loop; its other clips (manifest, speak, bless, depart, walk) are in the animation file ----
    // Sizes (user, 2026-09-30): the gods stand twice a player (3.6 blocks), the Apostle of the Soul Deity ten times (18 blocks). The `modelSize`
    // value is GeckoLib's render scale; the vanilla entity scale does not reach GeckoLib's renderer. `sized` is the hitbox
    // (width, height).
    // figure height at scale 1 (gate excluded): Dark 6.2 blocks
    event.create('eu_examples:dark_avatar', 'entityjs:mob')
        .sized(1.2, 3.6)
        .mobCategory('misc')
        .modelResource(e => `eu_examples:geo/dark_deity.geo.json`)
        .textureResource(e => `eu_examples:textures/entity/dark_deity.png`)
        .animationResource(e => `eu_examples:animations/dark_deity.animation.json`)
        .newGlowingGeoLayer(layer => layer.textureResource(e => `eu_examples:textures/entity/dark_deity_glowmask.png`))
        .modelSize(0.57, 0.57)          // GeckoLib's own render scale (a poseStack.scale in scaleModelForRender doubled up on the glow layer's re-render)
        .isPushable(false)
        .setSummonable(true)
        .noEggItem()
        .addAnimationController('idle', 5, ev => { ev.thenLoop(`animation.dark_deity.idle`); return true })   // predicate: return true to keep playing
    // The Dark deity has no .model, so EU sends this avatar no clip cues. (Were its .model('eu_examples:dark_avatar') set, EU would play 'manifest'
    // when it spawns and 'talk' or 'speak' when the god speaks near it, on a controller of its own.)
})

// The whole halo glows (user, 2026-10-08): dense short-lived wisps trace the main ring (radius 19.5 px) and the
// spinning inner ring (11.2 px), with a softer glow on the sigil. They follow the animated halo.
EidolonUnchained.avatarParticles('eu_examples:dark_avatar')
    .emit('halo_ring', { particle: 'wisp', color: [210, 170, 255], color2: [154, 77, 255], rate: 4, ring: 19.5, scale: 0.12, life: 12, alpha: 0.8, spread: 0.01, velocity: [0, 0, 0], drift: 0.002 })
    .emit('halo_inner', { particle: 'wisp', color: [210, 170, 255], color2: [154, 77, 255], rate: 2, ring: 11.2, scale: 0.1, life: 10, alpha: 0.75, spread: 0.01, velocity: [0, 0, 0], drift: 0.002 })
    .emit('halo_sigil', { particle: 'wisp', color: [210, 170, 255], color2: [154, 77, 255], rate: 0.6, scale: 0.2, life: 16, alpha: 0.6, spread: 0.08, velocity: [0, 0.004, 0] })
