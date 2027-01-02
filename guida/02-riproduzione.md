# La pagina di riproduzione

<img src="img/player.png" alt="La pagina di riproduzione" width="270">

Tocca il mini player in basso per aprire la pagina di riproduzione.

## Titolo, artista e album

- Il **cuore** accanto al titolo aggiunge il brano ai preferiti; per un video di YouTube mette "Mi piace". La
  **stella** accanto dà un voto al brano. Cuore e voto si salvano sul dispositivo per ogni brano e vanno anche alla
  fonte, per quello che accetta: un server Navidrome o Subsonic li riceve entrambi, Jellyfin e YouTube solo il cuore,
  Plex solo le stelle. Se la fonte non
  risponde, partono più tardi da soli. Per togliere un voto tocca la stella e poi **Togli voto**. Li trovi anche nella
  pagina in orizzontale e, sul computer, nella barra in basso e nel riquadro vicino all'orologio. Gli episodi dei
  podcast non hanno cuore e stelle.
- Anche la notifica ha il cuore, pure con il brano in pausa.
- Sotto l'artista una pillola dice da dove arriva il brano e com'è fatto lo stream: formato, frequenza, bit, 5.1/7.1
  e Audio spaziale quando ci sono.
- Toccando l'**artista** o l'**album** si apre un foglio con i suoi brani e album, senza lasciare la riproduzione.
  Ogni riga ha il suo menu ⋮, che si apre anche con una pressione lunga.
  Per un video di YouTube, **Vai a** porta alla pagina del canale.

## I comandi

Sotto la barra di avanzamento ci sono indietro veloce, brano precedente, play/pausa, brano successivo e avanti veloce.

## La fila di pulsanti in fondo

In fondo alla pagina c'è una fila di pulsanti. A sinistra c'è sempre **Dispositivi**, che sceglie dove suona la musica
e si colora mentre trasmetti; poi i pulsanti che scegli tu, quindi **⋯** (Altro) e la **coda**. Quelli disponibili
sono:

| Pulsante | Cosa fa |
|---|---|
| Timer di spegnimento | Ferma la musica dopo un certo tempo o alla fine del brano; mentre è attivo mostra il tempo che resta. |
| Condividi | Condivide il brano o il video. |
| Testo | Apre il testo del brano. |
| Qualità | La qualità del video, o solo audio. |
| Aggiungi a playlist | Aggiunge il brano a una playlist; con una pressione lunga lo aggiunge all'ultima usata. |
| Scarica | Scarica il brano per l'ascolto offline, anche dal server. |
| Avvia radio | Avvia una radio di brani simili. |
| Vai all'artista | Apre l'artista, o il canale per un video. |
| Dettagli e commenti | Dettagli e commenti di un video. |
| Velocità e intonazione | Velocità e intonazione. |
| Equalizzatore | L'equalizzatore. |

La fila mostra i primi pulsanti che ci stanno e che valgono per quello che suona: con un brano musicale, per esempio,
Qualità non c'è ed entra quello dopo. Gli altri finiscono nel menu **⋯**.

Per scegliere i pulsanti: **Impostazioni → Personalizzazione → In riproduzione → Pulsanti azione** (vedi
[Impostazioni e personalizzazione](09-impostazioni.md#personalizzazione)). Accendi o spegni ogni pulsante, trascinalo
per spostarlo e scegli se sta **Nella fila** o **Nel menu ⋯**; **Ripristina** torna all'ordine iniziale.

## Il menu ⋯

<img src="img/player-altro.png" alt="Il menu ⋯" width="270"> <img src="img/salva-coda.png" alt="Salva la coda come playlist" width="270">

Il pulsante **⋯** apre un foglio con:

- in cima il brano, il suo voto e il cuore;
- poi, come tessere, le azioni rapide: i pulsanti che non stanno nella fila e le azioni sulla coda, come **Salva la
  coda come playlist** (una nuova [playlist Sonora](04-home-e-libreria.md#le-playlist) con tutta la coda), **Salva
  la coda come playlist di YouTube** e **Ricarica il player**; ognuna compare solo quando vale per quello che suona;
- le impostazioni di riproduzione: velocità e intonazione, equalizzatore, qualità, traccia audio, Auto DJ e
  SponsorBlock per i video. Qualità e traccia audio si scelgono dentro il foglio stesso.

## L'equalizzatore

L'equalizzatore si apre dal pulsante **Equalizzatore** o dal menu **⋯**: preimpostazioni, dieci bande, bassi e
virtualizzatore.

Con il **motore Sonora** (Android, vedi [Impostazioni](09-impostazioni.md)) in cima compaiono due cose in più:

- **A bande / Parametrico**. In **Parametrico** le bande le decidi tu: ognuna ha il suo tipo (**Campana**, **Bassi**,
  **Alti**), la frequenza, il guadagno e la larghezza (Q). La curva mostra il risultato; ogni banda è un punto
  numerato che puoi trascinare. Tocca una banda nell'elenco per aprirne i cursori o toglierla; **Aggiungi banda** ne
  crea una nuova (fino a 12) e **Preamp** abbassa il volume del profilo perché le bande alzate non distorcano.
- **Cerca le tue cuffie**. Scrivi il modello, scegli, e le bande si riempiono con la correzione misurata per quelle
  cuffie. Le misure vengono da [AutoEq](https://github.com/jaakkopasanen/AutoEq), un progetto libero: Sonora scarica
  da GitHub l'elenco dei modelli e poi il file della cuffia scelta, pochi kB. Dopo puoi ritoccare la curva a mano.

La tessera in cima dice di chi è il profilo e apre **Profili per uscita**. Con **Un profilo per ogni uscita** acceso,
cuffie Bluetooth, cuffie con filo, altoparlante del telefono e auto tengono ognuno il suo equalizzatore, e Sonora
passa da sola a quello giusto quando colleghi l'uscita. La prima uscita prende l'equalizzatore che avevi, una nuova
parte piatta; il cestino accanto a un'uscita la dimentica. Spento, un solo equalizzatore vale per tutto.

**Crossfeed**, sotto la scelta tra bande e parametrico, è pensato per le cuffie: ogni orecchio sente anche un po'
dell'altro canale, come succede con le casse, e l'ascolto lungo stanca meno. Scegli tra Leggero, Medio e Forte; con
un equalizzatore per ogni uscita resta acceso solo sull'uscita dove l'hai messo.

Con il motore YMusic l'equalizzatore resta quello a dieci bande, senza crossfeed.

Se leggi **Equalizzatore in pausa, attivo Risparmio energetico**, le tue regolazioni sono salvate ma non si sentono. Per
riattivarlo vai in **Impostazioni**, **Riproduzione** e disattiva **Risparmio energetico** (vedi
[Impostazioni](09-impostazioni.md)).

## La coda

Il pulsante della coda, l'ultimo della fila, apre la coda in un foglio con **Cancella** (svuota la coda) e **Salva**. La coda può
mescolare brani di fonti diverse. Trascina un brano dalla maniglia per spostarlo. Se togli un brano,
svuoti la coda o la sostituisci, puoi **annullare** dal messaggio che compare in basso.

## Aspetto

In **Personalizzazione → In riproduzione** scegli anche lo sfondo (tema, colore della copertina o copertina sfocata,
con l'intensità della sfocatura), lo stile della barra di avanzamento (ondulata, piatta o a barre), la riga del testo
corrente sotto il titolo e le barre animate.

Con lo stile **A barre** la barra mostra i livelli veri del brano: si vede dove la musica è piena e dove cala.
I brani sul dispositivo si misurano da soli, alla prima riproduzione. Per quelli in streaming serve accendere
**Livelli veri anche per i brani in streaming**, che compare sotto lo stile: il brano viene scaricato una volta in più
per misurarlo, quindi consuma più dati. **Misura lo streaming solo con il Wi-Fi** lo evita sulla rete mobile.
Finché un brano non è misurato, e per i video, le barre restano disegnate.
