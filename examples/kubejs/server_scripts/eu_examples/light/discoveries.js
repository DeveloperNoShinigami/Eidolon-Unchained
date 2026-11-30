// Phase 5 example: discoveries for the Light (server scripts): its calling, and favour for slaying the Apostle's followers.
// How discoveries work: common/discoveries.js.
var C = EidolonUnchained.conditions   // Phase 4 condition library (var: KubeJS files share one scope, so each file may repeat it)

EidolonUnchainedEvents.discoveries(event => {
    // Phase 5: callings. A god calls the player; they answer in chat (deity(...).calling sets the words).
    // Repeatable: every n-th match tries again; the calling itself skips followers and waits out its cooldown.
    event.discover('eu_examples:light_calls')
        .on('kill')
        .when(C.entity().undead())
        .count(10)                                   // every tenth undead you put to rest
        .offersPatronage('eidolon:light')
        .repeatable()

    // Phase 5: followers. Each of the Apostle's followers you kill (skeletons, the wither, or anyone pledged to him) pleases
    // the Light, ten times at most.
    event.discover('eu_examples:bane_of_the_grave')
        .on('kill')
        .when(C.entity().patron('eu_examples:apostle_of_the_soul_deity'))
        .reputation('eidolon:light', 1)
        .repeatable(10)

    // Wave C: deed memory. The Light remembers every undead you put to rest and every follower of the Apostle you stop
    // (its prayers judge them, and %deed:name% lines quote them).
    event.discover('eu_examples:light_remembers_undead').on('kill').when(C.entity().undead()).repeatable()
        .deed('eidolon:light', 'undead_slain')
    event.discover('eu_examples:light_remembers_apostle_followers').on('kill')
        .when(C.entity().patron('eu_examples:apostle_of_the_soul_deity')).repeatable()
        .deed('eidolon:light', 'apostle_followers_slain')

    // Wave C: speech triggers. The Light speaks when you gain one of its stages (at most once per its speech limit).
    event.discover('eu_examples:light_stage_speech').on('stage').when(C.deity('eidolon:light'))
        .when(C.player().pledged('eidolon:light')).repeatable()
        .speaks('eidolon:light', 'You rise in my light, %s.')
})
