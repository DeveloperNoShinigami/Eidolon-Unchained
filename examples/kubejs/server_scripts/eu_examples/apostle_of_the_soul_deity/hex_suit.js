// D61 example (server): what a player's Soul hex suit is doing. The suit itself is declared in
// startup_scripts/eu_examples/apostle_of_the_soul_deity/hex_suit.js. EidolonUnchained.hexSuit(player) reads it:
//   suit()        the id of the suit whose four pieces are worn, or null
//   crestLit()    the full set is worn (the crest gem glows)
//   bonusActive() the full set is worn and its focus is held in a hand or worn as a charm (effects and attributes apply)
//   spiritForm()  the full set is worn and an awakened hexblade of the suit's god is in a hand (or the focus's .awakenWhen holds)
PlayerEvents.loggedIn(event => {
    const suit = EidolonUnchained.hexSuit(event.player)
    if (suit.suit() != 'eu_examples:soul_hex_armor') return    // every god's file listens; each reports only its own suit
    console.info(`[EU example] ${event.player.username} wears the Soul hex suit: crest=${suit.crestLit()} bonus=${suit.bonusActive()} spirit=${suit.spiritForm()}`)
})
