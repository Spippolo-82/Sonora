# Impostazioni e personalizzazione

<img src="img/impostazioni.png" alt="Impostazioni" width="270">

Le impostazioni si aprono dal menu e sono divise in pagine.

| Pagina | Cosa contiene |
|---|---|
| Fonti e account | Le fonti da accendere o spegnere, i server musicali, l'accesso a YouTube (vedi [Primi passi](01-primi-passi.md#le-fonti)). |
| Aspetto | Tema, colori e lingua. |
| Personalizzazione | Home, copertine, In riproduzione, menu, swipe e Android Auto. |
| Riproduzione | Audio, video, volume, transizioni e coda. |
| Streaming e download | La qualità dello streaming dal server e i [download](06-download.md). |
| Auto DJ | Continua la musica con brani simili. |
| Contenuti YouTube | La regione da cui arrivano i suggerimenti di YouTube. |
| Spazio occupato | La [cache dei brani](#cache-dei-brani), quanto occupa Sonora sul dispositivo, e svuotare le cache. |
| Estensioni | Le funzioni aggiuntive da accendere o spegnere. |
| Info e aggiornamenti | Versione, aggiornamenti, guida rapida, log dell'app, codice sorgente e licenze. |

Alcune pagine compaiono solo quando servono: **Streaming e download**, per esempio, con un server musicale o dove
si può scaricare.

## Cercare nelle impostazioni

Nelle Impostazioni (e in **Fonti e account**) la lente in alto cerca tra le impostazioni invece che nella musica.
Scrivi una parola, per esempio `wifi` o `dissolvenza`: compaiono le voci che la contengono, con il percorso sopra il
titolo (**Riproduzione › Transizioni**). Le voci delle fonti, compresi i campi di ogni server (indirizzo, rete di
casa, certificato), stanno sotto **Nelle fonti**.

- Un interruttore si accende o si spegne direttamente dal risultato.
- Toccando un'altra voce si apre la sua pagina, o il modulo del server, e la voce si illumina per un attimo.
- Se non trova nulla, **Cerca … nella musica** fa la stessa ricerca tra i brani.

<img src="img/impostazioni-cerca.png" alt="La ricerca nelle impostazioni" width="270">

## Estensioni

**Estensioni** accende o spegne le funzioni che non tutti usano: **Connect** (i tuoi
[dispositivi](03-dispositivi.md)), **Scrobbling**, **Podcast**, **SponsorBlock** e altre. Una funzione spenta sparisce
dall'app e smette di lavorare in sottofondo; le sue impostazioni restano per quando la riaccendi.

## Riproduzione

- **Auto DJ**: quando la coda sta per finire aggiunge brani simili all'ultimo. Scegli quando (quanti brani devono
  restare) e quanti aggiungerne ogni volta. Vale anche per i video YouTube rimasti senza seguito: prende la loro
  radio.
- **ReplayGain**: porta i brani a un volume simile, per brano o per album. Per i brani sul dispositivo Sonora usa il
  valore scritto nei tag; se manca lo misura da sola, una volta per brano, poco prima di suonarlo. Il primo brano mai
  misurato parte quindi al suo volume e si allinea dall'ascolto dopo. I file oltre i 20 minuti senza tag non si misurano,
  e un brano misurato si allinea da solo anche se scegli per album.
- **Dissolvenza incrociata**: i brani sfumano l'uno nell'altro. **Dissolvenza dentro un album** decide se vale anche
  tra brani dello stesso album, che di solito si susseguono senza pause.
- **Motore di riproduzione** (solo Android): sceglie chi suona i brani del dispositivo e dei server. **YMusic (stabile)**
  è il motore di sempre; **Sonora (beta)** è il nostro, dove arrivano le funzioni nuove, ed è quello scelto all'inizio. YouTube non cambia. La scelta
  vale dal prossimo avvio dell'app; se qualcosa non va, torna a YMusic.
- **Risparmio energetico** (solo con il motore Sonora, sui telefoni che lo permettono): a schermo spento i brani li
  decodifica il chip audio del telefono, che consuma meno del processore. Vale per MP3, AAC e Opus dal dispositivo, dai
  server e dai podcast; non per FLAC e YouTube.
  - Finché è acceso, equalizzatore, effetti e dissolvenze sono in pausa, anche a schermo acceso e per i FLAC. Le tue
    regolazioni restano salvate e tornano quando lo spegni. Su YouTube l'equalizzatore continua a funzionare.
  - Il passaggio al chip avviene al brano successivo, o riprendendo dopo una pausa: un podcast lungo avviato a schermo
    acceso resta al processore fino alla fine.
  - **ReplayGain** abbassa ancora i brani troppo forti, ma non alza quelli troppo deboli.
  - Una velocità diversa da 1×, il timer di spegnimento e «Resta raggiungibile» di Connect tengono sveglio il
    processore: funzionano, ma riducono o annullano il risparmio.
- **Dissolvenze intelligenti** (solo con il motore Sonora): la dissolvenza parte dove il suono del brano finisce davvero
  e salta il silenzio all'inizio del brano dopo. Serve la dissolvenza incrociata accesa; per i brani in streaming serve
  anche la misura dei livelli veri (vedi la barra «A barre»).
- **Salta il silenzio tra i brani** (solo con il motore Sonora): senza dissolvenza, un brano finisce dove finisce il
  suono e il successivo parte dal primo suono. Vale anche dentro un album, quindi lascialo spento se ascolti dischi
  con pause volute tra le tracce.
- **Interrompi la trasmissione se un'altra app prende il controllo**: se un'altra app o un telecomando cambia la
  musica su un dispositivo DLNA, Sonora smette di trasmettere e lo lascia suonare. Spento, Sonora continua con la
  sua coda.
- **Allinea il volume quando una stanza entra in un gruppo**: una stanza Sonos aggiunta al gruppo su cui trasmetti
  prende il volume del gruppo.

## Scrobbling

Con l'estensione **Scrobbling** accesa, collega **Last.fm**, **Libre.fm** o **ListenBrainz** con **Collega** per registrare i brani che ascolti. Puoi inviare
anche i video di YouTube; i podcast non vengono mai inviati.

## Personalizzazione

<img src="img/personalizzazione.png" alt="Personalizzazione" width="270"> <img src="img/pulsanti-azione.png" alt="Pulsanti azione" width="270">

**Aspetto → Visualizzazione** sceglie come sono fatte Home e Libreria:

- **Classica**: quelle di sempre.
- **Nuova (beta)**, quella scelta all'inizio: in cima a Home e Libreria compare la riga **Musica · Video · Podcast** e la pagina mostra un
  tipo di contenuto alla volta. *Video* è YouTube: nella Home le novità dei canali che segui (se hai fatto l'accesso)
  e i consigli con anteprime grandi; nella Libreria cronologia, video che ti piacciono e iscrizioni. Con la fonte YouTube spenta *Video* non c'è; YouTube
  Music sta sotto *Musica*. La riga compare solo se hai più di un tipo di contenuto, e con questa vista Home e Libreria sono le stesse anche con una fonte
  sola. È in prova: puoi tornare a *Classica* quando vuoi.

**Impostazioni → Personalizzazione** raccoglie in schede tutto quello che cambia l'aspetto dell'app:

- **Home**: le file della Home, come in [Personalizza Home](04-home-e-libreria.md#personalizzare-la-home);
- **Copertine**: il cuore e le stelle mostrati sulle copertine;
- **In riproduzione**: sfondo, barra di avanzamento (con lo stile A barre, i livelli veri del brano), riga del testo, barre animate e **Pulsanti azione**, la fila di
  pulsanti in fondo alla pagina di riproduzione;
- **Menu**: il terzo pulsante della barra in basso, le azioni del menu ⋮ di un brano, l'azione dello swipe e
  l'ordine del menu laterale;
- **Android Auto**: vedi il [capitolo sull'auto](08-auto.md).

## Cache dei brani

I brani già ascoltati dal server o da YouTube restano sul dispositivo e ripartono da lì, senza riscaricarli. In
**Spazio occupato → Cache dei brani** scegli quanto spazio possono usare, separatamente per i server e per YouTube:
2 GB all'inizio, fino a 10 GB, oppure **Nessuna cache**. Quando lo spazio finisce, escono i brani che non ascolti da
più tempo. Il cestino più in basso svuota una cache subito.

La cache dei server funziona su Android con il motore Sonora. Non sostituisce i [download](06-download.md): per avere
un brano sempre con te, scaricalo.

## Aggiornamenti

Sonora si aggiorna da sola: **Info e aggiornamenti → Controlla aggiornamenti** cerca subito una nuova
versione, e **Scarica aggiornamenti automaticamente** la scarica appena esce. Android chiede il tuo permesso la prima
volta che Sonora installa un aggiornamento.

Sul computer, quando la nuova versione è pronta, **Installa ora** la installa e riavvia Sonora. Windows chiede la
conferma dell'amministratore, il pacchetto `.deb` la password; l'AppImage si sostituisce senza chiedere nulla. Lo zip
portabile non può aggiornarsi: Sonora apre la pagina da cui scaricare il nuovo.

## Log dell'app

**Info e aggiornamenti → Log dell'app** mostra cosa ha fatto l'app, con i filtri **Tutto**, **Errori**, **Avvisi** e
**Questo avvio** e una ricerca. Lo trovi anche in **Segnala un problema**, che ti invita a condividerlo e ad
allegarlo alla segnalazione: aiuta a capire cosa è successo subito prima del problema. Il log non contiene password.

Il log non si cancella a scadenza: tiene circa le ultime 5000 righe e, quando si riempie, toglie da solo le più vecchie.
Resta anche se chiudi l'app o la aggiorni.

In cima, **Livello dei log** sceglie cosa l'app registra da quel momento in poi: **Completo** (anche i dettagli tecnici
della rete), **Normale** (quello di partenza) o **Solo avvisi ed errori**. Meno righe scrive, più il log va indietro nel
tempo. Se stai segnalando un problema, lascia almeno **Normale**.
