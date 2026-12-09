# Primi passi

## Installare Sonora

Scarica l'ultima versione dalla pagina [Releases](https://github.com/Spippolo-82/Sonora/releases/latest).

- **Android** (7.0 o successivo): l'APK `arm64-v8a` va bene per quasi tutti i telefoni. Dopo la prima installazione
  gli aggiornamenti arrivano dall'app.
- **Linux**: l'AppImage (rendila eseguibile con `chmod +x`) oppure il pacchetto `.deb`.
- **Windows**: l'installer `Sonora-Setup-….exe` oppure lo zip portabile.

## Le sorgenti

Sonora riunisce in una sola app la musica che hai in posti diversi. Ogni posto è una **sorgente**:

- un **server musicale** tuo: Navidrome, Subsonic/OpenSubsonic, Jellyfin/Emby o Plex, anche più di uno;
- la musica **su questo dispositivo**;
- i **podcast** che segui;
- **YouTube** e YouTube Music.

<img src="img/menu.png" alt="Il menu con le fonti" width="270">

Apri il menu (il pulsante ☰ in alto a sinistra sul telefono, la barra laterale su tablet e computer): sotto **Fonti**
trovi tutte le sorgenti. Il segno di spunta accende o spegne una sorgente; toccando il nome la apri da sola.

### Aggiungere un server musicale

1. Nel menu, sotto **Fonti**, tocca **Aggiungi un server musicale**.
2. Scegli il **tipo di server** e inserisci l'indirizzo, il nome utente e la password.
3. Se vuoi, dagli un nome tuo: è quello che vedrai nel menu.

Per Plex accedi con il tuo account Plex (email o nome utente). Se hai la verifica in due passaggi, scrivi il codice
subito dopo la password. L'indirizzo è quello del tuo server, per esempio `http://192.168.1.10:32400`.

### YouTube

YouTube funziona anche senza accedere. Con l'accesso trovi la tua libreria, le tue playlist e i consigli per te.

## Home, Libreria e la ricerca

La barra in basso (sul telefono) ha tre pulsanti: **Home**, **Libreria** e un terzo che scegli tu, all'inizio
**Riascolta**. In alto, in ogni pagina, c'è la barra **Cerca ovunque**.

- **Home**: in alto una vetrina che pesca da tutte le sorgenti accese, poi i mix rapidi e i ripiani di ogni sorgente.
  I chip in alto mostrano una sorgente alla volta; **Tutte** le rimette insieme. All'apertura vedi subito quello che
  c'era l'ultima volta, poi la Home si aggiorna. Se non riesce, te lo dice e tiene i contenuti salvati.
- **Libreria**: playlist (anche le [playlist miste](04-home-e-libreria.md#le-playlist-miste)), album, artisti, brani e
  podcast di tutte le sorgenti, con filtri e ordinamento.
- **Cerca ovunque**: una sola ricerca su tutte le sorgenti, con i risultati divisi per tipo e i filtri per tipo e
  sorgente.

Tutto il resto (Riascolta, Panoramica ascolti, Dispositivi, Gestione download, Impostazioni, Segnala un problema) è
nel menu; ognuna di queste pagine può diventare il terzo pulsante della barra in basso, da **Impostazioni →
Personalizzazione → Menu → Terzo pulsante della barra in basso**. Ogni pagina ha il suo capitolo:
[Home e Libreria](04-home-e-libreria.md), [Cerca](05-cerca.md).

## Su un brano

- **Tocco**: lo ascolti.
- **⋮**: il menu del brano, con riproduci dopo, aggiungi alla coda, aggiungi a playlist, download, radio, aggiungi
  a playlist mista e condividi. In **Impostazioni → Personalizzazione → Menu** scegli quali azioni mostrare e in che
  ordine; i video di YouTube hanno un menu a parte.
- **Swipe** a destra o a sinistra: un'azione a tua scelta, da **Personalizzazione → Menu → Swipe su un brano**.
