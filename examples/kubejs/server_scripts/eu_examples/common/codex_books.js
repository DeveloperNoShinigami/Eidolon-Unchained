// Codex books (server scripts): the books are declared in startup_scripts/eu_examples/<god>/codex.js (a KubeJS item plus
// tabs with .book(id)). Here: right click opens the book, and a god gives its book to a new follower.
const EU_BOOKS = {
    'eu_examples:apostle_of_myrkul': 'eu_examples:scripture_of_the_apostle',
    'eu_examples:eldritch_deity': 'eu_examples:scripture_of_the_deep',
}

Object.values(EU_BOOKS).forEach(book => {
    ItemEvents.rightClicked(book, e => EidolonUnchained.codex.openBook(e.player, book))
})

EidolonUnchainedEvents.patronChanged(e => {
    const book = EU_BOOKS[e.deity]
    if (e.granted && book && !e.player.inventory.contains(Item.of(book))) e.player.give(book)
})
