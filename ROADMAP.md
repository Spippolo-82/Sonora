# Sonora roadmap

La 1.5.5 chiude la serie 1.x: revisione grafica completa, funzioni complete e provate, UX rivista per desktop, telefono e Android Auto.

La 2.1.0 porta le funzioni nuove qui sotto; la 2.1.6 rivede i pulsanti della riproduzione e dei dispositivi. Il consolidamento 2.0 resta aperto dove non è spuntato.

Spunta una voce (`[x]`) quando arriva in un rilascio.

## 2.0: consolidamento

Nessuna funzione nuova: la 2.0 rende solido quello che c'è, in quest'ordine.

### 1. Rifinitura UX
Ottimizzazione della UX e dell'usabilità.

- [x] Una settimana d'uso quotidiano su telefono, desktop e auto, annotando ogni attrito
- [x] Navigazione con più sorgenti: menu, Home, Libreria e Cerca chiari per chi non l'ha progettata
- [x] Testi, etichette e stati vuoti coerenti in tutte le schermate, in italiano e in inglese
- [x] Impostazioni riordinate: ogni opzione dove la si cerca
- [x] Stati di caricamento ed errore uniformi, con messaggi comprensibili

### 2. Architettura e prestazioni
- [x] Misure su un telefono di fascia media: avvio, memoria, scorrimento di liste lunghe, batteria
- [x] Interventi sui punti lenti trovati dalle misure
- [x] Desktop: avvio e memoria della versione JVM
- [x] Pulizia del codice ereditato che Sonora non usa
- [x] Unione delle correzioni YouTube da upstream

### 3. Bugfixing
- [x] Raccolta e correzione dei problemi segnalati e trovati nei test
- [x] Test automatici sulle schermate e sui flussi principali: 53 su 53 passano, riscritti per Home, Libreria e Cerca di Sonora, con le playlist miste
- [x] "Segnala un problema" con log allegati, solo se l'utente lo sceglie

## 2.1 e oltre: nuove funzioni

### Dispositivi e ascolto condiviso
- [x] "Ascolta insieme" sincronizzato tra più stanze
- [x] "Riascolta" sincronizzato tra i dispositivi
- [x] Panoramica d'ascolto sincronizzata tra i dispositivi: i minuti e le classifiche di tutti i dispositivi insieme

### Piattaforme
- [x] Layout per tablet e pieghevoli: due pannelli, player sempre visibile
- [x] Android Automotive (auto con Android integrato)
- [x] Wear OS come telecomando, o un widget più ricco (fatto il widget più ricco)

### Libreria e ascolto
- [x] "Il tuo anno in musica", dalla panoramica d'ascolto
- [x] Testi sincronizzati anche per i brani sul telefono, con scelta della fonte
- [x] Download intelligenti: preferiti e playlist scelte offline in automatico, con un limite di spazio
- [x] Coda condivisa tra le fonti, con cronologia e annulla

### Riproduzione e dispositivi (2.1.6)
- [x] Una sola fila di pulsanti in fondo alla riproduzione, scelti e ordinati in Personalizzazione
- [x] Un pulsante che non vale per ciò che suona lascia il posto al successivo (es. la qualità video con la musica)
- [x] Il pulsante Dispositivi tra quelli configurabili, spostabile o nascondibile
- [x] "Ascolta lì" e "Ascolta qui" come schede che mostrano dove va la musica, sotto il nome del dispositivo

### Fonti
- [x] Cartelle WebDAV come fonte: brani letti in rete, con copertine e tag, senza scaricarli prima
- [x] Testi per i brani WebDAV: dal file .lrc accanto al brano o dai tag
- [ ] Archivi cloud come fonte: Google Drive, OneDrive, Dropbox, Box, pCloud (ognuno chiede la registrazione dell'app presso il servizio per l'accesso) · *rimandato*
- [x] "Aggiungi fonte" come un unico elenco di tutti i tipi, ognuno con la sua icona
- [x] Regola per ogni fonte nuova: è finita solo quando funziona con tutte le funzioni di Sonora (Libreria e Cerca, playlist smart e miste, radio, Mix rapidi, Riascolta, Home, scrobbling e panoramica ascolti, testi, cuore e voto, download, Ascolta insieme, Android Auto, widget) · *elenco e passi in [`core-spi/README.md`](core-spi/README.md)*, nella 4.2.20
- [x] Indice comune per le cartelle di file (WebDAV, archivi cloud): tag letti una volta e tenuti aggiornati
- [x] Radio calcolata in Sonora per i brani del dispositivo: brani simili per artista, genere ed epoca, più gli artisti simili di Last.fm o ListenBrainz presenti nella libreria
- [x] La stessa radio per le cartelle di file (WebDAV, archivi cloud)
- [x] Modifica dei tag anche per WebDAV: permesso controllato all'apertura e al salvataggio, nessuna sovrascrittura se il file è cambiato nel frattempo, salvataggio sicuro con nome temporaneo
- [ ] Modifica dei tag anche per gli archivi cloud · *rimandato*
- [x] YouTube nelle playlist smart, accanto a dispositivo e server
- [x] Importare le playlist da Spotify, Apple Music e altri servizi, cercando ogni brano tra le fonti, nella 4.2.18; da provare con esportazioni vere (`mockups/playlist-import`)
- [ ] Apple Music come fonte: una prova con il kit Android ufficiale

### Icone dei servizi
- [x] Il logo di Navidrome, Jellyfin, Plex, YouTube e YouTube Music dove compare il loro nome: menu delle fonti, Fonti e account, chip di Cerca, Libreria e playlist smart, accanto ai brani
- [x] Il logo di Last.fm e ListenBrainz nello scrobbling
- [x] Stile Material 3 Expressive: logo a colori dentro una forma espressiva su contenitore tonale dove si sceglie o si gestisce la fonte, monocromatico tinto col colore del tema nelle liste e nei chip
- [x] Il logo di ListenBrainz sui suoi ripiani della Home e in Personalizza Home, quello della fonte nei filtri di Riascolta, le icone monocromatiche nelle schede di Android Auto
- [x] Il simbolo di Libre.fm nello scrobbling
- Subsonic e WebDAV restano con un'icona generica

### Documentazione
- [x] Pagina del progetto su GitHub aggiornata con tutte le funzioni
- [x] Guida d'uso in [`guida`](guida/README.md), con immagini, anche in PDF ([`Guida-Sonora.pdf`](guida/Guida-Sonora.pdf))
- [x] Micro guida al primo avvio: poche schermate che presentano le funzioni principali (sorgenti, Home, Libreria e Cerca, pulsanti della riproduzione, dispositivi), da saltare o rivedere dalle impostazioni

## 3.0: struttura modulare

- [x] Ogni fonte in un modulo suo (`:source-local`, `:source-server`, `:source-youtube`) dietro il contratto comune di `:core-spi`: libreria, ricerca, riproduzione, playlist, testi, condivisione, con le capacità che ogni fonte dichiara
- [x] Ogni funzione facoltativa in un modulo suo (`:feature-*`): testi, tag, equalizzatore, forma d'onda, scrobbling, Connect, podcast, playlist, condivisione, SponsorBlock
- [x] Nel contratto comune anche preferiti e voto, download e modifica dei tag, così che una fonte nuova funzioni con tutte le funzioni di Sonora senza toccarle una per una, nella 4.2.20
- [x] Le funzioni rimaste sui tipi di fonte (playlist smart, radio, Riascolta, Android Auto) passano al contratto comune, nella 4.2.20
- [x] L'interfaccia mostra ovunque solo le azioni che la fonte dichiara, nella 4.2.20
- [x] Una fonte nuova compare da sola nel menu delle fonti, in Libreria e con le sue pagine di album, artista e playlist, senza schermate scritte per lei, nella prossima versione
- [x] Le pagine dei server passano a quelle comuni, nella prossima versione
- [x] Importazione delle playlist e titolo in riproduzione arrivano anche alle fonti nuove, nella prossima versione
- La migrazione va per passi, con l'app sempre funzionante tra un passo e l'altro

## 4.x: un'interfaccia sola, più sicura

- [x] Ogni pagina e ogni foglio fatti con i pezzi di Sonora: niente più parti della vecchia interfaccia (4.0)
- [x] Una Libreria sola per tutte le sorgenti, con le sorgenti in alto, i menu di album, artisti e playlist e le
  colonne su computer (4.1)
- [x] Playlist Sonora (brani di ogni fonte) e una sola "Aggiungi a playlist" per tutti i brani (4.0.3)
- [x] Sicurezza: password e chiavi cifrate sul telefono, certificati dei server verificati per server, avvisi per http
  e password in chiaro, abbinamento Connect a prova di intrusi e annunci firmati, Cast senza dare il token al
  Chromecast (4.2.0–4.2.1)
- [x] Download che riprendono e riprovano da soli, anche solo con il Wi-Fi (4.2.1–4.2.2)
- [x] Pagina Dispositivi rifatta, con il tipo di ogni dispositivo e l'avviso per chi ha una versione vecchia (4.2.2)
- [x] Log dell'app consultabile nell'app (4.2.1)
- [x] Guida aggiornata alla 4.2.2, con le immagini nuove
- [ ] Aggiornamenti firmati con una chiave separata da quella dell'APK (pronto nel codice, manca la chiave)
