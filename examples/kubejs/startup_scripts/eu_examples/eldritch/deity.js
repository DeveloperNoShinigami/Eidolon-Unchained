// Phase 6 example: the Eldritch Deity, Sovereign of the Deep Dark (decision D62), a higher god. Higher gods carry more
// restrictions and conditions than lesser ones (the Apostle of the Soul Deity is easily called): he answers only players he has
// called himself, one patron at a time, and each stage asks for proof of the deep dark. The Warden answers to him.
var C = EidolonUnchained.conditions   // var: KubeJS files share one scope, so each file may repeat it

EidolonUnchained.deity('eu_examples:eldritch_deity')
    .followers('minecraft:warden')
    .calling({
        greeting: 'eu_examples.calling.eldritch_deity.greeting', question: 'eu_examples.calling.eldritch_deity.question',
        accept: 'eu_examples.calling.eldritch_deity.accept', decline: 'eu_examples.calling.eldritch_deity.decline',
        silence: 'eu_examples.calling.eldritch_deity.silence',
        yes: ['yes', 'i will', 'i witness', 'i listen'], no: ['no', 'never', 'leave me'], wait: 60, callAgainAfter: 'never'
    })
    .requiresCalling(true)   // his pledge is open only to players he has called
    .color(73, 198, 217)
    .model('eu_examples:eldritch_avatar')
    .stage('eu_examples:witness', 15, true).maxMana(80)
        .require(C.player().advancement('minecraft:adventure/avoid_vibration'))            // walked the deep dark unheard
    .stage('eu_examples:outer_herald', 50, true).maxMana(180)
        .require(C.player().advancement('minecraft:adventure/kill_mob_near_sculk_catalyst')) // fed the sculk
    .maxReputation(100)
    .devotion([[0, 1.0], [50, 1.2], [100, 1.8]])
