# Pagine comuni per ogni fonte

Stato: approvato e realizzato. I PNG sono le schermate; gli HTML si modificano e si ridisegnano. "La mia nuvola" è una fonte di esempio.

Una fonte nuova compare da sola nel menu, in Libreria e con le sue pagine, senza schermate scritte per lei.

- Le pagine sono quelle dei server (`DetailHero`, `MediaRow`, `MediaCard`), lette dal contratto di `:core-spi` (`LibraryBrowsableCapability`, `PlaylistReadCapability`).
- Nome e icona li dichiara la fonte.
- Schede, pulsanti e voci dei menu mostrano solo ciò che la fonte dichiara; cuore e stelle ci sono sempre.
- I server passano alle pagine comuni in un secondo tempo, senza cambiare aspetto.
