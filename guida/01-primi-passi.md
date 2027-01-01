# Primi passi

## Installare Sonora

Scarica l'ultima versione dalla pagina [Releases](https://github.com/Spippolo-82/Sonora/releases/latest).

- **Android** (7.0 o successivo): l'APK `arm64-v8a` va bene per quasi tutti i telefoni. Dopo la prima installazione
  gli aggiornamenti arrivano dall'app, che scarica solo i file pubblicati da Sonora e ne controlla l'integrità.
- **Linux**: l'AppImage (rendila eseguibile con `chmod +x`) oppure il pacchetto `.deb`.
- **Windows**: l'installer `Sonora-…-windows-x64.exe` oppure lo zip portabile.

Anche sul computer gli aggiornamenti successivi arrivano dall'app. Fa eccezione lo zip portabile: Sonora ti avvisa e
apre la pagina da cui scaricare il nuovo.

## La guida rapida

Al primo avvio Sonora mostra cinque pagine che presentano le fonti, la Home, la Libreria e la ricerca, il lettore
e i dispositivi. Scorrile col dito o con **Avanti**; **Salta** la chiude e **Inizia** porta alla Home. Puoi rivederla
quando vuoi da **Impostazioni → Info e aggiornamenti → Guida rapida**.

<img src="img/guida-rapida.png" alt="La prima pagina della guida rapida" width="270">

## Le fonti

Sonora riunisce in una sola app la musica che hai in posti diversi. Ogni posto è una **fonte**:

- un **server musicale** tuo: Navidrome, Subsonic/OpenSubsonic, Jellyfin/Emby o Plex, anche più di uno;
- la musica **su questo dispositivo**;
- i **podcast** che segui;
- **YouTube**, per i video;
- **YouTube Music**, per la musica.

<img src="img/menu.png" alt="Il menu con le fonti" width="270">

Apri il menu (il pulsante ☰ in alto a sinistra sul telefono, la barra laterale su tablet e computer): sotto **Fonti**
trovi tutte le fonti. L'interruttore accende o spegne una fonte; toccando il nome la Libreria mostra solo quella.

### Aggiungere un server musicale

1. Nel menu tocca **Gestisci fonti e account** e aggiungi una fonte (oppure, la prima volta, **Aggiungi un server**
   nella Home).
2. Scegli il **tipo di server** e inserisci l'indirizzo, il nome utente e la password.
3. Se vuoi, dagli un nome tuo: è quello che vedrai nel menu.

Per Plex accedi con il tuo account Plex (email o nome utente). Se hai la verifica in due passaggi, scrivi il codice
subito dopo la password. L'indirizzo è quello del tuo server, per esempio `http://192.168.1.10:32400`.

Su Android le password dei server, le sessioni di scrobbling e le chiavi dei dispositivi collegati sono cifrate con
una chiave che non lascia mai il telefono. Se ripristini un backup su un altro telefono, Sonora te le richiede.

**Backup.** In **Fonti e account** puoi salvare in un file protetto da password gli account, le impostazioni e **Cuori
e stelle**. Quando lo riapri su un altro telefono, i brani del dispositivo ritrovano il loro voto se il file è lo stesso.

**Reti di casa.** Un server può avere due indirizzi: uno per quando sei a casa e uno per fuori. In **Reti di casa**
scrivi i nomi del tuo Wi-Fi o le sottoreti (per esempio `192.168.1.0/24`): **Wi-Fi attuale** e **Sottorete attuale**
le riempiono per te. La sottorete non richiede permessi e funziona anche via cavo; per leggere il nome del Wi-Fi,
Android chiede il permesso di posizione.

### La sicurezza del server

Sonora ti avvisa prima di fare qualcosa di rischioso:

- **Connessione non cifrata**: un server su un indirizzo pubblico con `http://` chiede conferma prima di collegarsi,
  e propone **Prova con https**. Senza https la password e quello che ascolti viaggiano leggibili.
- **Certificato non riconosciuto o autofirmato**: Sonora mostra l'**Impronta SHA-256** del certificato. Confrontala
  con quella che mostra il server e tocca **Fidati**: la fiducia vale solo per quel server.
- **Il certificato è cambiato**: la pagina del server lo dice e mostra l'impronta di prima e quella di adesso. Succede
  quando lo rinnovi; se non l'hai fatto tu, non fidarti.
- **Il server chiede la password**: un server che non accetta l'accesso con codice (per esempio con gli account
  LDAP) chiede conferma prima che Sonora gli mandi la password a ogni richiesta. La password parte solo su https o
  nella rete di casa.

Modificando un server, il gruppo **Sicurezza** mostra il certificato e chi l'ha emesso, **Accetta solo questo
certificato** e **Invia la password al server**.

### YouTube

YouTube funziona anche senza accedere. Con l'accesso trovi la tua libreria, le tue playlist e i consigli per te.

**YouTube** e **YouTube Music** sono due fonti, ognuna con il suo interruttore e la sua pagina: la prima ha i video, la
seconda solo musica, con le schede *Per te*, *Esplora*, *Nuove uscite*, *Classifiche*, *Musica di tendenza*,
*Consigliati* e *I più ascoltati*. L'accesso è uno solo e vale per entrambe. Se ti interessa solo la musica, spegni
YouTube e lascia accesa YouTube Music.

## Home, Libreria e la ricerca

La barra in basso (sul telefono) ha tre pulsanti: **Home**, **Libreria** e un terzo che scegli tu, all'inizio
**Riascolta**. In alto, in ogni pagina, c'è la barra **Cerca ovunque**.

- **Home**: in alto una vetrina che pesca da tutte le fonti accese, poi i mix rapidi e i ripiani di ogni fonte.
  I chip in alto mostrano una fonte alla volta; **Tutte** le rimette insieme. All'apertura vedi subito quello che
  c'era l'ultima volta, poi la Home si aggiorna. Se non riesce, te lo dice e tiene i contenuti salvati.
- **Libreria**: playlist (anche le [playlist Sonora](04-home-e-libreria.md#le-playlist)), album, artisti, brani,
  generi e podcast di tutte le fonti, con il pulsante delle fonti per vederne una sola.
- **Cerca ovunque**: una sola ricerca su tutte le fonti, con i risultati divisi per tipo e i filtri per tipo e
  fonte.

Tutto il resto (Dispositivi, Riascolta, Panoramica ascolti, Gestione download, Impostazioni, Segnala un problema) è
nel menu; ognuna di queste pagine può diventare il terzo pulsante della barra in basso, da **Impostazioni →
Personalizzazione → Menu → Terzo pulsante della barra in basso**. Ogni pagina ha il suo capitolo:
[Home e Libreria](04-home-e-libreria.md), [Cerca](05-cerca.md).

## Su un brano

- **Tocco**: lo ascolti.
- **⋮**: il menu del brano, con riproduci dopo, aggiungi in fondo alla coda, aggiungi a playlist, scarica, radio,
  vai all'album o all'artista, modifica tag e condividi. Vale per i brani di ogni fonte, server e podcast compresi. In **Impostazioni → Personalizzazione → Menu** scegli quali azioni mostrare e in che
  ordine; i video di YouTube hanno un menu a parte.
- **Swipe** a destra o a sinistra: un'azione a tua scelta, da **Personalizzazione → Menu → Swipe su un brano**.
  Vale negli elenchi di brani e video che scorrono in verticale: Libreria, **Cerca**, playlist, **Download** e YouTube
  compresi. Con *Aggiungi ai preferiti* lo stesso gesto mette il cuore e lo toglie; la scritta ti dice quale dei due.

## Scorciatoie dall'icona

Tieni premuta l'icona di Sonora nella schermata Home del telefono: compaiono quattro scorciatoie.

- **Riprendi**: riparte da dove eri rimasto, musica o podcast.
- **Mescola libreria**: fa partire tutte le tue canzoni, del server e del telefono insieme, in ordine casuale.
- **Preferiti**: apre i brani con il cuore, di tutte le fonti accese.
- **Cerca**: apre subito la ricerca.

Puoi anche trascinare una scorciatoia sulla schermata Home per averla come icona a sé.
