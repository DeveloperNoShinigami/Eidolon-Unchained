// Phase 2 example: a custom deity, the Apostle of the Soul Deity (startup scripts). His research is in common/research.js.
var C = EidolonUnchained.conditions   // Phase 4 condition library (var: KubeJS files share one scope, so each file may repeat it)

// Phase 5: the Apostle of the Soul Deity keeps the default .patronRequired(true): he gives no reputation until the player pledges to him
// (/eu patron set <player> eu_examples:apostle_of_the_soul_deity), one major patron at a time. .maxMana(n) on a stage is the max mana
// his followers hold while they have that stage (a floor under Eidolon's prayer value; reaching it fills the gap once).
EidolonUnchained.deity('eu_examples:apostle_of_the_soul_deity')
    .followers('#minecraft:skeletons', 'minecraft:wither')   // Phase 5: these mobs follow the Apostle of the Soul Deity and may use his power
    .enthrallAt(30)   // Wave C: his followers above can be enthralled (Eidolon's chant, Blood Bond, summons, rites) only by someone with 30+ reputation with him
    // Phase 5: how the Apostle of the Soul Deity calls a player (a discovery's .offersPatronage starts it); lines are lang keys or plain text
    .calling({
        greeting: 'eu_examples.calling.apostle_of_the_soul_deity.greeting', question: 'eu_examples.calling.apostle_of_the_soul_deity.question',
        accept: 'eu_examples.calling.apostle_of_the_soul_deity.accept', decline: 'eu_examples.calling.apostle_of_the_soul_deity.decline',
        silence: 'eu_examples.calling.apostle_of_the_soul_deity.silence',
        yes: ['yes', 'i will', 'i accept', 'i serve'], no: ['no', 'never', 'begone'], wait: 60, callAgainAfter: 'never'
    })
    .color(111, 245, 216)
    .energyColor(0x6ff5d8, 0x1a7366)   // the colour of his hexblades' energy (the wisps the awakened blade is made of): bright core, darker edge
    .model('eu_examples:apostle_of_the_soul_deity_avatar')
    .stage('eu_examples:acolyte', 10, true).maxMana(60)
        .requireResearch('eu_examples:necromantic_rites')
        .requireSign('eu_examples:storm')
    .stage('eu_examples:reaper', 40, true).maxMana(150)
        .require(C.player().knowsResearch('eu_examples:necromantic_rites'))   // Phase 4: a condition as a stage requirement
    .maxReputation(100)
    .devotion([[0, 1.0], [25, 1.15], [100, 2.0]])   // Phase 5: his divine damage grows with your reputation (linear between points)
    .onStageUnlocked((player, stage) => player.tell(`§b The Apostle of the Soul Deity acknowledges you: ${stage}`))
    .onReputationChanged((player, oldRep, newRep) => console.info(`[EU example] The Apostle of the Soul Deity rep ${oldRep} -> ${newRep} for ${player.username}`))
