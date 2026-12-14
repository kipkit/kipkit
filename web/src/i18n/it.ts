import type { Content } from '../content.ts';

export const it: Content = {
  code: 'it',
  locale: 'it_IT',
  name: 'Italiano',
  home: {
    path: '/it/',
    title: 'Kipkit: crea app semplici con l’IA e condividile con un codice',
    description:
      'Descrivi alla tua IA l’app che ti serve, pubblicala con un comando e aprila con un codice di sei caratteri. Le app Kipkit funzionano offline, possono ricordarti le cose e non hanno bisogno né di store né di server.',
  },
  privacy: {
    path: '/it/privacy/',
    title: 'Informativa sulla privacy | Kipkit',
    description:
      'Cosa fanno dei tuoi dati il sito di Kipkit e l’app Kipkit per Android: nessun account, nessun tracciamento, nulla inviato ai nostri server.',
  },
  notFound: {
    title: 'Pagina non trovata | Kipkit',
    text: 'Questa pagina non esiste. L’indirizzo potrebbe essere sbagliato, oppure la pagina è stata spostata.',
    back: 'Vai alla home',
  },
  skip: 'Vai al contenuto',
  nav: { label: 'Principale', download: 'Scarica', build: 'Per sviluppatori', language: 'Lingua' },
  hero: {
    title: 'Descrivi un’app alla tua IA. Usala in pochi minuti.',
    lead: 'Kipkit è il nuovo modo di fare app semplici: la tua IA crea l’app, un comando la pubblica e chiunque la apre con un codice, un link o un QR. Niente store, niente code di revisione, nessun server da gestire. Le app funzionano offline e possono ricordarti le cose.',
    download: 'Ottieni Kipkit',
    build: 'Crea un’app',
    codeLabel: 'Codice di installazione',
    exampleNote: 'Codice di esempio',
    gridLabel: 'App installate in Kipkit',
    apps: ['Note', 'Meteo', 'Abitudini'],
    newApp: 'Spese',
    platforms: 'Oggi Kipkit funziona su Android. Poi arriverà Windows.',
  },
  steps: {
    title: 'Dall’idea all’app',
    items: [
      {
        title: 'Chiedi un’app alla tua IA',
        text: 'Claude, ChatGPT o qualsiasi assistente la crea con la skill o il server MCP di Kipkit. HTML, CSS e JavaScript semplici, oppure React, Vue, Svelte: tutto ciò che produce file statici.',
      },
      {
        title: 'Pubblicala',
        text: 'Un comando firma il pacchetto con la tua chiave e lo mette in un registry: una cartella sul tuo PC o qualsiasi hosting statico. Ricevi un codice di sei caratteri.',
        code: 'kipkit publish',
      },
      {
        title: 'Aprila con il codice',
        text: 'Digita il codice in Kipkit o invialo a chi vuoi che abbia l’app. Kipkit mostra cosa può fare l’app prima di installarla, e gli aggiornamenti arrivano da soli, solo dallo stesso autore.',
      },
    ],
  },
  comparison: {
    title: 'Quello che una pagina web non può fare',
    lead: 'Un’app Kipkit è una normale app web. Kipkit aggiunge quello che il browser non permette.',
    caption: 'Un’app web nel browser a confronto con la stessa app in Kipkit',
    web: 'App web nel browser',
    kipkit: 'La stessa app in Kipkit',
    rows: [
      {
        topic: 'Installazione',
        web: 'Da un sito ospitato, dal menu del browser',
        kipkit: 'Un codice, un link o un QR da qualsiasi hosting statico, anche dal tuo PC',
      },
      {
        topic: 'Offline',
        web: 'Solo ciò che il service worker ha salvato, e il browser può cancellarlo',
        kipkit: 'L’intero pacchetto firmato è sul telefono e non viene mai cancellato da solo',
      },
      {
        topic: 'Promemoria programmati',
        web: 'Non disponibili',
        kipkit: 'Sì, anche ad app chiusa',
      },
      {
        topic: 'Attività in background',
        web: 'Solo Chromium, a ore di distanza',
        kipkit: 'In programma',
      },
      {
        topic: 'Integrità del codice',
        web: 'Il server può cambiare il codice in qualsiasi momento',
        kipkit: 'Firmato; aggiornamenti solo con la stessa chiave dell’autore',
      },
      {
        topic: 'Rete',
        web: 'Qualsiasi sito per impostazione predefinita',
        kipkit: 'Bloccata per impostazione predefinita; solo i domini che l’app dichiara',
      },
      {
        topic: 'Dove funziona',
        web: 'Ogni browser, iPhone compreso',
        kipkit: 'Android oggi; Windows più avanti',
      },
    ],
  },
  safety: {
    title: 'Sicuro per impostazione predefinita',
    facts: [
      {
        term: 'Ogni app per conto suo',
        text: 'Ogni app gira nella propria origine. Non può leggere i dati di un’altra app né uscire dalle proprie pagine.',
      },
      {
        term: 'Niente rete senza dichiararla',
        text: 'Un’app può raggiungere solo i domini che elenca, e vedi quell’elenco prima di installarla.',
      },
      {
        term: 'Pacchetti firmati',
        text: 'La prima installazione fissa la chiave dell’autore. Un aggiornamento firmato con un’altra chiave viene rifiutato.',
      },
      {
        term: 'A noi non arriva nulla',
        text: 'Kipkit non ha account e non invia dati ai nostri server.',
      },
    ],
  },
  build: {
    title: 'Per sviluppatori',
    lead: 'Sviluppa con il web che conosci già. Lo stesso pacchetto funziona in qualsiasi browser, e dentro Kipkit ottiene promemoria, notifiche e uno spazio di archiviazione che resta.',
    points: [
      'Qualsiasi framework che produca HTML, CSS, JavaScript e WebAssembly statici.',
      'Un SDK piccolo: verifichi una funzione con host.has() e l’app continua a funzionare dove manca.',
      'Una CLI, un server MCP e una skill, così un’IA crea, valida e pubblica app al primo colpo.',
    ],
    snippetLabel: 'Programmare un promemoria giornaliero',
    copy: 'Copia il codice',
    copied: 'Copiato',
    copyFailed: 'Copia non riuscita',
  },
  download: {
    title: 'Ottieni Kipkit',
    requirements: 'Richiede Android 8.0 o successivo. Poi arriverà Windows.',
    soonText: 'L’alpha è quasi pronta. Scrivici e te la mandiamo appena esce.',
    soonAction: 'Richiedi l’alpha',
    soonSubject: 'Alpha di Kipkit',
    soonNote: 'Useremo il tuo indirizzo email solo per inviarti l’alpha.',
    button: (version, size) => `Scarica Kipkit ${version} (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'Copia l’impronta SHA-256',
    sideload:
      'La prima volta il telefono ti chiederà di consentire l’installazione di app dal browser.',
  },
  footer: {
    license: 'Kipkit è open source con licenza Apache 2.0.',
    contact: 'Contatti',
    privacy: 'Privacy',
    source: 'Codice sorgente',
    issues: 'Segnala un problema',
    languages: 'Lingue',
  },
  privacyPage: {
    updated: 'Ultimo aggiornamento: 14 dicembre 2026',
    sections: [
      {
        title: 'Chi è il titolare',
        paragraphs: [
          'Il titolare del trattamento dei tuoi dati è {controller}, in Spagna. Per qualsiasi domanda su questa informativa, scrivi a contact@kipkit.dev.',
          'Non vendiamo dati, non creiamo profili e non prendiamo decisioni automatizzate che ti riguardano.',
        ],
      },
      {
        title: 'Questo sito',
        paragraphs: [
          'kipkit.dev non usa cookie, non ha strumenti di analisi, tracciamento o pubblicità e non carica nulla da altri siti: font e immagini arrivano da kipkit.dev stesso.',
          'Il nostro hosting, Cloudflare, tratta dati tecnici di ogni visita, come il tuo indirizzo IP, il browser e la pagina richiesta, per distribuire il sito e proteggerlo dagli attacchi. La base giuridica è il nostro legittimo interesse a gestire un sito sicuro (art. 6, par. 1, lett. f) del GDPR). Cloudflare agisce per nostro conto in base a un accordo sul trattamento dei dati e conserva questi dati solo per il tempo necessario a tale scopo; noi non li conserviamo e non li usiamo per identificarti.',
          'Se Cloudflare deve verificare che una visita non sia un attacco automatizzato, può impostare un cookie di sicurezza (cf_clearance). È strettamente necessario per quella verifica, non richiede consenso e non serve a tracciarti.',
        ],
      },
      {
        title: 'Quando ci scrivi',
        paragraphs: [
          'Se scrivi a contact@kipkit.dev, ad esempio per chiedere l’alpha, riceviamo il tuo indirizzo email e il tuo messaggio. Li usiamo solo per risponderti e, se hai chiesto l’alpha, per inviartela.',
          'La base giuridica è il nostro legittimo interesse a rispondere ai messaggi ricevuti (art. 6, par. 1, lett. f) del GDPR) e, per l’alpha, il tuo consenso (art. 6, par. 1, lett. a) del GDPR), che puoi revocare in qualsiasi momento scrivendoci.',
          'Le email ci arrivano tramite Cloudflare Email Routing e sono conservate nella nostra casella Gmail (Google). Le cancelliamo quando non servono più per risponderti e al più tardi 12 mesi dopo il tuo ultimo messaggio. Le richieste dell’alpha vengono cancellate dopo l’invio, o prima se ce lo chiedi.',
        ],
      },
      {
        title: 'L’app Kipkit',
        paragraphs: [
          'Kipkit non ha account e non ci invia dati. Le tue app e i loro dati restano sul tuo telefono e noi non possiamo vederli.',
          'Kipkit si collega solo a: i registry che aggiungi, per scaricare app e cercarne gli aggiornamenti; GitHub (GitHub, Inc.), al massimo ogni 6 ore, per cercare e scaricare le nuove versioni di Kipkit; e i domini che ogni app dichiara, che vedi prima di installarla. Come qualsiasi sito, questi servizi vedono il tuo indirizzo IP; Kipkit non invia loro alcun identificativo tuo o del tuo telefono. Il controllo degli aggiornamenti di Kipkit si basa sul nostro legittimo interesse a mantenere l’app sicura e aggiornata (art. 6, par. 1, lett. f) del GDPR).',
          'La fotocamera serve solo a leggere i codici QR, e le notifiche solo a mostrare i promemoria che programmano le tue app. Puoi revocare entrambi i permessi nelle impostazioni di Android.',
        ],
      },
      {
        title: 'Le app che installi',
        paragraphs: [
          'Ogni app è creata e pubblicata dal suo autore, non da noi. Un’app può inviare dati solo ai domini che ha dichiarato. Se un’app tratta dati personali, ne è responsabile il suo autore: consulta la sua informativa. Lo stesso vale per i registry gestiti da altre persone: chi li gestisce risponde di ciò che registrano.',
        ],
      },
      {
        title: 'Trasferimenti fuori dall’UE',
        paragraphs: [
          'Cloudflare, Google e GitHub hanno sede negli Stati Uniti. I trasferimenti verso queste società si basano sul Data Privacy Framework UE-USA, a cui aderiscono, e sulle clausole contrattuali tipo della Commissione europea.',
        ],
      },
      {
        title: 'I tuoi diritti',
        paragraphs: [
          'Puoi chiederci di accedere ai tuoi dati, rettificarli o cancellarli, limitarne il trattamento od opporti, e riceverli in un formato portabile. Scrivi a contact@kipkit.dev; rispondiamo entro un mese. Poiché conserviamo pochissimi dati, potremmo chiederti qualche dettaglio per trovare quelli che ti riguardano, come l’indirizzo da cui ci hai scritto.',
          'Se ritieni che i tuoi dati non siano stati trattati correttamente, puoi presentare reclamo all’Agenzia spagnola per la protezione dei dati (AEPD, www.aepd.es) o all’autorità di protezione dei dati del tuo paese, come il Garante in Italia.',
        ],
      },
      {
        title: 'Modifiche',
        paragraphs: ['Se questa informativa cambia, cambia anche la data qui sopra.'],
      },
    ],
  },
};
