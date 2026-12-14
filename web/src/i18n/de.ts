import type { Content } from '../content.ts';

export const de: Content = {
  code: 'de',
  locale: 'de_DE',
  name: 'Deutsch',
  home: {
    path: '/de/',
    title: 'Kipkit: einfache Apps mit KI bauen und per Code teilen',
    description:
      'Beschreib deiner KI die App, die du brauchst, veröffentliche sie mit einem Befehl und öffne sie mit einem sechsstelligen Code. Kipkit-Apps funktionieren offline, können dich an Dinge erinnern und brauchen weder App-Store noch Server.',
  },
  privacy: {
    path: '/de/datenschutz/',
    title: 'Datenschutzerklärung | Kipkit',
    description:
      'Was die Kipkit-Website und die Kipkit-App für Android mit deinen Daten machen: keine Konten, kein Tracking, nichts wird an unsere Server gesendet.',
  },
  notFound: {
    title: 'Seite nicht gefunden | Kipkit',
    text: 'Diese Seite gibt es nicht. Vielleicht ist die Adresse falsch geschrieben, oder die Seite wurde verschoben.',
    back: 'Zur Startseite',
  },
  skip: 'Zum Inhalt springen',
  nav: { label: 'Hauptmenü', download: 'Download', build: 'Für Entwickler', language: 'Sprache' },
  hero: {
    title: 'Beschreib deiner KI eine App. Nutze sie in Minuten.',
    lead: 'Kipkit ist der neue Weg zu einfachen Apps: Deine KI baut die App, ein Befehl veröffentlicht sie, und jeder öffnet sie per Code, Link oder QR. Kein App-Store, keine Prüfschlange, kein Server, den du betreiben musst. Die Apps funktionieren offline und können dich an Dinge erinnern.',
    download: 'Kipkit holen',
    build: 'Eine App bauen',
    codeLabel: 'Installationscode',
    exampleNote: 'Beispielcode',
    gridLabel: 'In Kipkit installierte Apps',
    apps: ['Notizen', 'Wetter', 'Sport'],
    newApp: 'Ausgaben',
    platforms: 'Kipkit läuft heute auf Android. Windows folgt.',
  },
  steps: {
    title: 'Vom Prompt zur App',
    items: [
      {
        title: 'Bitte deine KI um eine App',
        text: 'Claude, ChatGPT oder ein anderer Assistent baut sie mit dem Kipkit-Skill oder dem MCP-Server. Einfaches HTML, CSS und JavaScript, oder React, Vue, Svelte: alles, was statische Dateien erzeugt.',
      },
      {
        title: 'Veröffentliche sie',
        text: 'Ein Befehl signiert das Paket mit deinem Schlüssel und legt es in eine Registry: einen Ordner auf deinem PC oder ein beliebiges statisches Hosting. Du bekommst einen sechsstelligen Code.',
        code: 'kipkit publish',
      },
      {
        title: 'Öffne sie mit dem Code',
        text: 'Gib den Code in Kipkit ein oder schick ihn allen, die die App haben sollen. Kipkit zeigt vor der Installation, was die App darf, und Updates kommen von selbst, nur vom selben Autor.',
      },
    ],
  },
  comparison: {
    title: 'Was eine Webseite nicht kann',
    lead: 'Eine Kipkit-App ist eine normale Web-App. Kipkit ergänzt, was der Browser nicht erlaubt.',
    caption: 'Eine Web-App im Browser im Vergleich zur selben App in Kipkit',
    web: 'Web-App im Browser',
    kipkit: 'Dieselbe App in Kipkit',
    rows: [
      {
        topic: 'Installation',
        web: 'Von einer gehosteten Website, über das Browsermenü',
        kipkit: 'Code, Link oder QR von jedem statischen Hosting, sogar von deinem PC',
      },
      {
        topic: 'Offline',
        web: 'Nur was der Service Worker zwischengespeichert hat, und der Browser kann es löschen',
        kipkit: 'Das ganze signierte Paket liegt auf dem Handy und wird nie automatisch gelöscht',
      },
      {
        topic: 'Geplante Erinnerungen',
        web: 'Nicht verfügbar',
        kipkit: 'Ja, auch bei geschlossener App',
      },
      { topic: 'Hintergrundaufgaben', web: 'Nur Chromium, mit Stunden Abstand', kipkit: 'Geplant' },
      {
        topic: 'Code-Integrität',
        web: 'Der Server kann den Code jederzeit ändern',
        kipkit: 'Signiert; Updates nur mit demselben Autorenschlüssel',
      },
      {
        topic: 'Netzwerk',
        web: 'Standardmäßig jede Website',
        kipkit: 'Standardmäßig gesperrt; nur die Domains, die die App angibt',
      },
      {
        topic: 'Wo es läuft',
        web: 'Jeder Browser, auch auf dem iPhone',
        kipkit: 'Heute Android; später Windows',
      },
    ],
  },
  safety: {
    title: 'Sicher ab Werk',
    facts: [
      {
        term: 'Jede App für sich',
        text: 'Jede App läuft in ihrem eigenen Origin. Sie kann weder die Daten anderer Apps lesen noch ihre eigenen Seiten verlassen.',
      },
      {
        term: 'Kein Netz ohne Angabe',
        text: 'Eine App erreicht nur die Domains, die sie auflistet, und du siehst diese Liste vor der Installation.',
      },
      {
        term: 'Signierte Pakete',
        text: 'Die erste Installation merkt sich den Schlüssel des Autors. Ein Update mit einem anderen Schlüssel wird abgelehnt.',
      },
      {
        term: 'Bei uns kommt nichts an',
        text: 'Kipkit hat keine Konten und sendet keine Daten an unsere Server.',
      },
    ],
  },
  build: {
    title: 'Für Entwickler',
    lead: 'Baue mit dem Web, das du schon kennst. Dasselbe Paket läuft in jedem Browser, und in Kipkit bekommt es Erinnerungen, Benachrichtigungen und Speicher, der bleibt.',
    points: [
      'Jedes Framework, das statisches HTML, CSS, JavaScript und WebAssembly erzeugt.',
      'Ein kleines SDK: Prüfe eine Fähigkeit mit host.has(), und die App läuft weiter, wo sie fehlt.',
      'Eine CLI, ein MCP-Server und ein Skill, damit eine KI Apps auf Anhieb erstellt, prüft und veröffentlicht.',
    ],
    snippetLabel: 'Eine tägliche Erinnerung planen',
    copy: 'Code kopieren',
    copied: 'Kopiert',
    copyFailed: 'Kopieren fehlgeschlagen',
  },
  download: {
    title: 'Kipkit holen',
    requirements: 'Benötigt Android 8.0 oder neuer. Windows folgt.',
    soonText:
      'Die Alpha ist fast fertig. Schreib uns, und wir schicken sie dir, sobald sie da ist.',
    soonAction: 'Alpha anfragen',
    soonSubject: 'Kipkit-Alpha',
    soonNote: 'Wir nutzen deine E-Mail-Adresse nur, um dir die Alpha zu schicken.',
    button: (version, size) => `Kipkit ${version} herunterladen (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'SHA-256-Prüfsumme kopieren',
    sideload: 'Beim ersten Mal fragt dein Handy, ob du Apps aus dem Browser installieren darfst.',
  },
  footer: {
    license: 'Kipkit ist Open Source unter der Apache-2.0-Lizenz.',
    contact: 'Kontakt',
    privacy: 'Datenschutz',
    source: 'Quellcode',
    issues: 'Fehler melden',
    languages: 'Sprachen',
  },
  privacyPage: {
    updated: 'Zuletzt aktualisiert: 14. Dezember 2026',
    sections: [
      {
        title: 'Verantwortlicher',
        paragraphs: [
          'Verantwortlich für deine Daten ist {controller}, Spanien. Bei Fragen zu dieser Erklärung schreib an contact@kipkit.dev.',
          'Wir verkaufen keine Daten, erstellen keine Profile und treffen keine automatisierten Entscheidungen über dich.',
        ],
      },
      {
        title: 'Diese Website',
        paragraphs: [
          'kipkit.dev setzt keine Cookies, nutzt keine Analyse-, Tracking- oder Werbedienste und lädt nichts von anderen Websites: Schriften und Bilder kommen von kipkit.dev selbst.',
          'Unser Hoster Cloudflare verarbeitet technische Daten jedes Besuchs, etwa deine IP-Adresse, deinen Browser und die aufgerufene Seite, um die Website auszuliefern und vor Angriffen zu schützen. Rechtsgrundlage ist unser berechtigtes Interesse an einer sicheren Website (Art. 6 Abs. 1 lit. f DSGVO). Cloudflare handelt in unserem Auftrag auf Grundlage eines Auftragsverarbeitungsvertrags und speichert diese Daten nur so lange, wie es für diesen Zweck nötig ist; wir speichern sie nicht und nutzen sie nicht, um dich zu identifizieren.',
          'Muss Cloudflare prüfen, dass ein Besuch kein automatisierter Angriff ist, kann es ein Sicherheits-Cookie (cf_clearance) setzen. Es ist für diese Prüfung unbedingt erforderlich, braucht keine Einwilligung und dient nicht dazu, dich zu verfolgen.',
        ],
      },
      {
        title: 'Wenn du uns schreibst',
        paragraphs: [
          'Schreibst du an contact@kipkit.dev, etwa um die Alpha anzufragen, erhalten wir deine E-Mail-Adresse und deine Nachricht. Wir nutzen sie nur, um dir zu antworten und, wenn du die Alpha angefragt hast, um sie dir zu schicken.',
          'Rechtsgrundlage ist unser berechtigtes Interesse, eingehende Nachrichten zu beantworten (Art. 6 Abs. 1 lit. f DSGVO), und für die Alpha deine Einwilligung (Art. 6 Abs. 1 lit. a DSGVO), die du jederzeit per E-Mail an uns widerrufen kannst.',
          'E-Mails erreichen uns über Cloudflare Email Routing und werden in unserem Gmail-Postfach (Google) gespeichert. Wir löschen sie, sobald wir sie für die Antwort nicht mehr brauchen, spätestens 12 Monate nach deiner letzten Nachricht. Alpha-Anfragen löschen wir, sobald wir dir die Alpha geschickt haben, oder früher, wenn du es möchtest.',
        ],
      },
      {
        title: 'Die Kipkit-App',
        paragraphs: [
          'Kipkit hat keine Konten und sendet uns keine Daten. Deine Apps und ihre Daten bleiben auf deinem Handy, und wir können sie nicht sehen.',
          'Kipkit verbindet sich nur mit: den Registries, die du hinzufügst, um Apps herunterzuladen und nach ihren Updates zu suchen; GitHub (GitHub, Inc.), höchstens alle 6 Stunden, um neue Kipkit-Versionen zu suchen und herunterzuladen; und den Domains, die jede App angibt und die du vor der Installation siehst. Wie jede Website sehen diese Dienste deine IP-Adresse; Kipkit sendet ihnen keine Kennung von dir oder deinem Handy. Die Update-Prüfung von Kipkit beruht auf unserem berechtigten Interesse, die App sicher und aktuell zu halten (Art. 6 Abs. 1 lit. f DSGVO).',
          'Die Kamera dient nur zum Scannen von QR-Codes, und Benachrichtigungen nur für die Erinnerungen, die deine Apps planen. Beides kannst du in den Android-Einstellungen widerrufen.',
        ],
      },
      {
        title: 'Apps, die du installierst',
        paragraphs: [
          'Jede App wird von ihrem Autor erstellt und veröffentlicht, nicht von uns. Eine App kann nur an die Domains Daten senden, die sie angegeben hat. Verarbeitet eine App personenbezogene Daten, ist ihr Autor dafür verantwortlich: Lies seine eigene Datenschutzerklärung. Dasselbe gilt für Registries anderer Leute: Wer sie betreibt, ist für das verantwortlich, was sie protokollieren.',
        ],
      },
      {
        title: 'Übermittlungen außerhalb der EU',
        paragraphs: [
          'Cloudflare, Google und GitHub haben ihren Sitz in den USA. Übermittlungen an sie stützen sich auf das EU-US Data Privacy Framework, an dem sie teilnehmen, und auf die Standardvertragsklauseln der Europäischen Kommission.',
        ],
      },
      {
        title: 'Deine Rechte',
        paragraphs: [
          'Du kannst Auskunft über deine Daten verlangen, ihre Berichtigung oder Löschung, die Einschränkung ihrer Verarbeitung, ihr widersprechen und sie in einem übertragbaren Format erhalten. Schreib an contact@kipkit.dev; wir antworten innerhalb eines Monats. Da wir sehr wenige Daten haben, fragen wir eventuell nach Angaben, um deine zu finden, etwa der Adresse, von der du geschrieben hast.',
          'Wenn du meinst, dass wir deine Daten nicht richtig behandelt haben, kannst du dich bei der spanischen Datenschutzbehörde (AEPD, www.aepd.es) oder bei der Datenschutzbehörde deines Landes beschweren.',
        ],
      },
      {
        title: 'Änderungen',
        paragraphs: ['Ändert sich diese Erklärung, ändert sich auch das Datum oben.'],
      },
    ],
  },
};
