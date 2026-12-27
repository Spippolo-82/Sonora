# Importare le playlist da altri servizi

Stato: schermate approvate e scritte (`io/sonora/ui/playlists/imports` in `:commonUi`, i lettori dei file in `:feature-playlists`), non ancora rilasciate. I PNG sono le schermate; gli HTML si modificano e si ridisegnano.

## Come funziona
- Si parte da un file, senza password: i dati scaricati da Spotify (ZIP) o un CSV, il file di Apple Music, un CSV, M3U o JSON di altri servizi, le playlist delle altre app sul telefono (questa parte c'è già in `PlaylistTransfer.kt`).
- Si scelgono le playlist e l'ordine delle fonti in cui cercare. La ricerca tra le fonti c'è già per ListenBrainz (`ListenBrainzShelf.kt`, `matchKey`): va resa condivisa.

## Se un brano non c'è
- Si cerca su YouTube Music, se attivo: la playlist può mescolare le fonti. Niente viene scaricato da solo.
- Una versione dubbia (dal vivo, durata diversa) va in "Da controllare".
- Scelto dall'utente: un brano non trovato resta al suo posto in grigio nella playlist; la riproduzione lo salta; toccandolo si cerca a mano o si toglie.
- "Riprova i brani mancanti" lo cerca di nuovo quando si apre la playlist, al massimo una volta l'ora.
- Se non si trova niente, lo si dice (`PageNotice`): cercare su YouTube Music se era spento, altrimenti un altro file; la playlist tutta in grigio si crea solo se l'utente lo chiede.
- Se un brano preso da YouTube Music arriva poi sul server, Sonora propone la copia propria senza cambiarla da sola.

## Da fare
- Verificare i formati su esportazioni vere di Spotify e Apple Music: i lettori sono scritti sui formati noti.
- Proporre la copia propria di un brano preso da YouTube Music quando arriva sul server (non disegnato).

## Servizi a pagamento (ricerca di dicembre 2026)
- Apple Music: kit Android ufficiale, serve l'iscrizione sviluppatori Apple. La prova da fare per prima.
- Spotify: Soloist, lettore ufficiale per Linux, Windows e Mac Apple Silicon, non Android; serve Premium e una chiave per utente. Le regole vietano di unirlo ad altri servizi: da rileggere, le stanno aggiornando.
- TIDAL, Deezer, SoundCloud: solo per vie non ufficiali, scartate. Qobuz: accesso su richiesta.
- `sonorahq/sonora` (GPL-3.0) ha lo stesso nome: da considerare prima di una pubblicazione.
