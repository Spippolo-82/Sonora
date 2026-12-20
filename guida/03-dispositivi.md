# Dispositivi

Il pulsante **Dispositivi** nella pagina di riproduzione sceglie dove suona la musica. La voce **Dispositivi** nel
menu apre la pagina dei tuoi dispositivi Sonora.

## Chromecast e TV

Dal pulsante **Dispositivi**, sotto **Chromecast e TV** trovi i Chromecast, le Google TV e i dispositivi DLNA/UPnP
della tua rete; gli speaker Sonos hanno la loro sezione, descritta più sotto. Toccane uno per trasmettere; tocca **Questo dispositivo** per smettere: la musica riprende sul
telefono dallo stesso punto.

- Si possono trasmettere anche i brani di un server musicale e quelli di una cartella WebDAV. Passano dal telefono
  al Chromecast, così la password o il token del tuo account non lasciano mai il telefono. Per questo il telefono
  deve restare acceso e sulla stessa rete mentre trasmetti.
- Sui dispositivi DLNA che lo permettono i brani si susseguono senza pause: Sonora consegna in anticipo il brano
  successivo. Con la riproduzione casuale accesa e sugli altri dispositivi i brani arrivano uno alla volta.
- Se un'altra app o un telecomando cambia la musica su un dispositivo DLNA, Sonora smette di trasmettere e lo lascia
  suonare. Si spegne da **Impostazioni**, **Riproduzione**.
- Su Android la trasmissione continua anche a schermo spento o con l'app in secondo piano. Una notifica silenziosa
  dice su quale dispositivo stai trasmettendo e ha **Interrompi trasmissione**.

## Sonos

<img src="img/dispositivi-sonos.png" alt="Le stanze Sonos mentre trasmetti" width="270">

Gli speaker Sonos della tua rete compaiono sotto **Sonos**, sopra **Chromecast e TV**, con le stanze e i gruppi che
vedi nell'app Sonos: un gruppo è una voce sola, con le sue stanze nel nome. Toccane uno per trasmettere.

Mentre trasmetti:

- il cursore del volume in alto muove tutto il gruppo;
- sotto **Stanze**, l'interruttore di una stanza la fa entrare nel gruppo o uscire, e il suo cursore regola solo
  quella stanza. L'ultima stanza rimasta non si può togliere: usa **Interrompi trasmissione**.

I brani senza pause e lo stop quando cambi musica dall'app Sonos funzionano come per i DLNA. I video YouTube non
vanno su Sonos. In **Impostazioni**, **Riproduzione**, **Allinea il volume quando una stanza entra in un gruppo** dà
alla stanza che aggiungi il volume del gruppo.

## I tuoi dispositivi Sonora

<img src="img/dispositivi-primo.png" alt="La pagina Dispositivi al primo uso" width="270"> <img src="img/dispositivi.png" alt="La pagina Dispositivi con due dispositivi collegati" width="270">

Puoi collegare tra loro i telefoni, i tablet e i computer su cui usi Sonora, poi spostare la musica dall'uno
all'altro o controllarla a distanza. La pagina **Dispositivi** mostra, dall'alto:

- **Questo dispositivo**, con il nome che vedono gli altri: la matita lo cambia;
- **Dispositivi collegati**: per ognuno lo stato (*Su questa rete*, *Tramite internet*, *Non raggiungibile*), cosa
  suona e i pulsanti **Ascolta lì** e **Ascolta qui**;
- **Su questa rete Wi-Fi**: i dispositivi Sonora vicini non ancora collegati, con **Collega**;
- **Ascolta insieme** e, se hai un server musicale, **Coda sul server musicale**;
- **Come ti trovano**: le impostazioni del collegamento.

Ogni dispositivo ha l'icona di quello che è: telefono, tablet, computer o TV. I dispositivi con una versione di
Sonora precedente alla 4.2.2 mostrano un'icona generica.

### Collegare un dispositivo

La prima volta la pagina si apre con **Collega i tuoi dispositivi** e due modi per farlo.

**Sulla stessa rete Wi-Fi**

1. Su entrambi i dispositivi tocca **Cerca su questa rete Wi-Fi** (oppure accendi **Su questa rete Wi-Fi** in
   **Come ti trovano**).
2. Sotto **Su questa rete Wi-Fi** tocca **Collega** accanto all'altro dispositivo.
3. Controlla che i due dispositivi mostrino gli stessi simboli e tocca **Coincidono** su entrambi.

**Con un codice**, quando i dispositivi sono su reti diverse:

1. Tocca **Collega con un codice**. Se **Tramite internet** è spento, Sonora lo accende.
2. Su un dispositivo mostra il codice, sull'altro inseriscilo.

Un computer mostra anche un **codice QR** da inquadrare con il telefono: vale cinque minuti, poi lo schermo ne mostra
uno nuovo.

Per collegare un nuovo dispositivo serve Sonora 4.2.1 o successiva su entrambi. I dispositivi collegati prima
continuano a funzionare.

- Un dispositivo vicino con una versione più vecchia mostra **Da aggiornare** al posto di **Collega**: aggiorna
  Sonora su quel dispositivo e riprova.
- Se un dispositivo con una versione vecchia prova a collegarsi a questo, un messaggio in basso lo dice, con il suo
  nome, in qualunque pagina tu sia.

I messaggi tra i dispositivi passano da un server ntfy e sono cifrati end-to-end: il server non li può leggere. Puoi
usare il server pubblico ntfy.sh oppure il tuo, da **Server di inoltro**. Sulla rete di casa, un dispositivo
collegato si riconosce dalla sua firma: un altro dispositivo non può spacciarsi per lui.

### Ascolta lì e Ascolta qui

Sotto ogni dispositivo collegato ci sono due pulsanti:

- **Ascolta lì**: la musica che stai ascoltando passa all'altro dispositivo, e qui va in pausa;
- **Ascolta qui**: prendi su questo dispositivo quello che suona sull'altro.

Sopra i pulsanti vedi cosa suona sull'altro dispositivo e lo comandi da qui (precedente, play/pausa, successivo). Dal
menu ⋮ di un dispositivo, **Scollega** lo toglie dai dispositivi collegati.

### Come ti trovano

| Impostazione | Cosa fa |
|---|---|
| Su questa rete Wi-Fi | Cerca gli altri dispositivi con Sonora aperta sulla stessa rete. |
| Tramite internet | Raggiunge i dispositivi collegati anche quando sono su un'altra rete. |
| Server di inoltro | Il server ntfy da usare, ntfy.sh o il tuo. |
| Resta raggiungibile | Su Android tiene il telefono visibile ai tuoi dispositivi anche a schermo spento. Mostra una notifica e usa un po' più di batteria. |
| Condividi gli ascolti | Ascolti e Riascolta uguali su tutti i tuoi dispositivi collegati. |

## Ascolta insieme

**Apri una stanza** fa entrare chi vuoi ad ascoltare con te; **Entra in una stanza** ti fa entrare in quella di
qualcun altro, con il suo codice. Tutti sentono quello che suona chi ospita, sincronizzati. I brani di un server
musicale suonano per gli ospiti collegati allo stesso server; gli altri li ricevono da YouTube.
