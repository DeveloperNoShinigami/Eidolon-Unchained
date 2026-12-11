// Three-layer effects (minecraft-art skill: GeckoLib model + fx.json, 2D quads, particles, light) played from scripts.
// Declare the files here; play it with EidolonUnchained.playFx(level, id, pos, yaw, pitch, {scale, seed, anchors})
// from any script, or in game with /eu fx play eu_examples:ice_cast_test [scale].
// The ice cast is the engine's test effect: the skill's example cast (ice slash + crystal eruption), not a chant.
EidolonUnchained.fx('eu_examples:ice_cast_test')
  .geo('eu_examples:geo/fx/ice_cast_test.geo.json')
  .animation('eu_examples:animations/fx/ice_cast_test.animation.json')
  .alpha('eu_examples:fx/ice_cast_test/ice_cast_test.fx.json')
  .texture('eu_examples:textures/fx/ice_cast_test/fx_ice_cast.png')
  .glowmask('eu_examples:textures/fx/ice_cast_test/fx_ice_cast_glowmask.png')
  .sequence('eu_examples:fx/ice_cast_test/cast.sequence.json')
  .anchors('eu_examples:fx/ice_cast_test/anchors.json')
  .presets('eu_examples:fx/ice_cast_test/particles.preset.json')
  .textures('eu_examples:textures/fx/ice_cast_test/')
  .sprites('eu_examples:fx/ice_cast_test/')

// The Winter Wave chant's effect (startup common/chants.js casts it): a forward ripple of ice spikes along the aim
// (+Z), stopped on the first hit with opts.length (EidolonUnchained.fxRay). damage.json times the spikes' damage
// for EidolonUnchained.fxHits. ball.json is the chant ball that carries the cast; the row starts at its dip burst.
EidolonUnchained.fx('eu_examples:winter_wave')
  .geo('eu_examples:geo/fx/winter_wave.geo.json')
  .animation('eu_examples:animations/fx/winter_wave.animation.json')
  .alpha('eu_examples:fx/winter_wave/winter_wave.fx.json')
  .texture('eu_examples:textures/fx/winter_wave/fx_winter_wave.png')
  .glowmask('eu_examples:textures/fx/winter_wave/fx_winter_wave_glowmask.png')
  .sequence('eu_examples:fx/winter_wave/winter_wave.sequence.json')
  .presets('eu_examples:fx/winter_wave/winter_wave.preset.json')
  .damage('eu_examples:fx/winter_wave/damage.json')
  .ball('eu_examples:fx/winter_wave/ball.json')
  .textures('eu_examples:textures/fx/winter_wave/')
  .sprites('eu_examples:fx/winter_wave/')
  .range(7)                                              // a row from the feet, 7 blocks or to the first creature (the codex page's target stops it)

// Call of the Storm's strike (no geo: billboards, decals, particles and a cold light). Played at the aimed point
// (EidolonUnchained.fxAim), so the bolt never lands on the caster; damage.json times the hit for fxHits.
EidolonUnchained.fx('eu_examples:call_storm')
  .sequence('eu_examples:fx/call_storm/call_storm.sequence.json')
  .presets('eu_examples:fx/call_storm/call_storm.preset.json')
  .damage('eu_examples:fx/call_storm/damage.json')
  .textures('eu_examples:textures/fx/call_storm/')
  .sprites('eu_examples:fx/call_storm/')
  .aim(8)                                                // on the first creature within 8 blocks (the codex page's target), else 8 ahead

// The Apostle's soul mark: an upright sigil, a glow and rising soul flames on whatever the chant touches.
EidolonUnchained.fx('eu_examples:soul_mark')
  .sequence('eu_examples:fx/soul_mark/soul_mark.sequence.json')
  .presets('eu_examples:fx/soul_mark/soul_mark.preset.json')
  .textures('eu_examples:textures/fx/soul_mark/')
  .sprites('eu_examples:fx/soul_mark/')
  .aim(8)                                                // = Blood Bond's rayTrace(8)
// The same mark as Grave Curse's strike: curse_damage.json hits the cursed creature through fxHits (the codex page shows
// the same hurt flash). aim(12) = the chant's rayTrace(12).
EidolonUnchained.fx('eu_examples:soul_curse')
  .sequence('eu_examples:fx/soul_mark/soul_mark.sequence.json')
  .presets('eu_examples:fx/soul_mark/soul_mark.preset.json')
  .damage('eu_examples:fx/soul_mark/curse_damage.json')
  .textures('eu_examples:textures/fx/soul_mark/')
  .sprites('eu_examples:fx/soul_mark/')
  .aim(12)
// The same mark on the caster himself (grave_mend heals at the feet).
EidolonUnchained.fx('eu_examples:soul_mend')
  .sequence('eu_examples:fx/soul_mark/soul_mark.sequence.json')
  .presets('eu_examples:fx/soul_mark/soul_mark.preset.json')
  .textures('eu_examples:textures/fx/soul_mark/')
  .sprites('eu_examples:fx/soul_mark/')

// The same mark on the guard raise_guard summons two blocks ahead (the codex page shows it there).
EidolonUnchained.fx('eu_examples:soul_raise')
  .sequence('eu_examples:fx/soul_mark/soul_mark.sequence.json')
  .presets('eu_examples:fx/soul_mark/soul_mark.preset.json')
  .textures('eu_examples:textures/fx/soul_mark/')
  .sprites('eu_examples:fx/soul_mark/')
  .aim(2)

// The Dark's umbral mark (dark_rebuke): a violet ring and smoke on the struck creature.
EidolonUnchained.fx('eu_examples:shadow_mark')
  .sequence('eu_examples:fx/shadow_mark/shadow_mark.sequence.json')
  .presets('eu_examples:fx/shadow_mark/shadow_mark.preset.json')
  .textures('eu_examples:textures/fx/shadow_mark/')
  .sprites('eu_examples:fx/shadow_mark/')
  .damage('eu_examples:fx/shadow_mark/rebuke_damage.json')   // Dark Rebuke's strike through fxHits (the codex page shows the same hit)
  .aim(12)                                               // = Dark Rebuke's rayTrace(12)

// The Eclipse Blade's awaken (its clip keys "eu_examples:dark_eye" at cube_core): the Dark's sign, Eidolon's own
// wicked_sign eye, opens over the energy cube (no smoke: smoke near the blade hides the blade behind it).
EidolonUnchained.fx('eu_examples:dark_eye')
  .sequence('eu_examples:fx/dark_eye/dark_eye.sequence.json')
  .textures('eu_examples:textures/fx/dark_eye/')
// Then the cube gives itself to the blade (keyed at cube_core): a soft violet glow as it shrinks.
EidolonUnchained.fx('eu_examples:eclipse_melt')
  .sequence('eu_examples:fx/eclipse_melt/eclipse_melt.sequence.json')
  .textures('eu_examples:textures/fx/dark_eye/')
// The awakened blade itself (hexblade .bladeFx): a body model drawn in the blade's energy bone (a black core in a
// violet rim, its texture flowing toward the tip), violet streaks locked along its edges, motes drifting off them and a
// bright front while it grows out of the cube.
EidolonUnchained.fx('eu_examples:eclipse_blade_energy')
  .geo('eu_examples:geo/fx/eclipse_blade_energy.geo.json')
  .texture('eu_examples:textures/fx/eclipse_blade/energy.png')
  .glowmask('eu_examples:textures/fx/eclipse_blade/energy_glow.png')
  .presets('eu_examples:fx/eclipse_blade/eclipse_blade.preset.json')
  .sprites('eu_examples:fx/eclipse_blade/')
// The Bone Blade's awakened energy (hexblade .bladeFx, no body model: the bone spine is the blade): soul energy running
// up the spine and its serrated edges, locked to the blade as it spreads, in its god's energy colour (white sprites, "tint").
EidolonUnchained.fx('eu_examples:bone_blade_energy')
  .presets('eu_examples:fx/bone_blade/bone_blade.preset.json')
  .sprites('eu_examples:fx/blade_white/')
// The Sun Blade's awakened blade (hexblade .bladeFx): a tapered body of gold light drawn in its energy bone (its texture
// flowing toward the tip), gold streaks locked along its edges, a faint amber halo, motes and a bright front while it
// rises from the break. The particles are white sprites tinted by the Light's energy colour.
// The Sculkbrand's awakened channel (hexblade .bladeFx, no body model): Eidolon's wisp sprite filling the channel in its
// god's colour, locked to the blade every frame (no trail when the hand turns), bright wisps along both edge lines.
EidolonUnchained.fx('eu_examples:sculkbrand_energy')
  .presets('eu_examples:fx/sculkbrand/sculkbrand.preset.json')
  .sprites('eu_examples:fx/blade_white/')
// The Blade of the First Grave's awakened sword (hexblade .bladeFx): its soul channel bursts and the energy settles into a
// sword of soul light around and past the bone blade (a body drawn in its energy bone: a bright rim, a faint fill the blade
// shows through), edge streaks, soul flames and motes, and a spray of soul flames and sparks while it bursts out.
EidolonUnchained.fx('eu_examples:first_grave_energy')
  .geo('eu_examples:geo/fx/first_grave_energy.geo.json')
  .texture('eu_examples:textures/fx/first_grave/energy.png')
  .glowmask('eu_examples:textures/fx/first_grave/energy_glow.png')
  .presets('eu_examples:fx/first_grave/first_grave.preset.json')
  .sprites('eu_examples:fx/blade_white/')
EidolonUnchained.fx('eu_examples:sun_blade_energy')
  .geo('eu_examples:geo/fx/sun_blade_energy.geo.json')
  .texture('eu_examples:textures/fx/sun_blade/energy.png')
  .glowmask('eu_examples:textures/fx/sun_blade/energy_glow.png')
  .presets('eu_examples:fx/sun_blade/sun_blade.preset.json')
  .sprites('eu_examples:fx/blade_white/')