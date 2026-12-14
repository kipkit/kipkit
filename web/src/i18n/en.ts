import type { Content } from '../content.ts';

export const en: Content = {
  code: 'en',
  locale: 'en_US',
  name: 'English',
  home: {
    path: '/',
    title: 'Kipkit: make simple apps with AI and share them with a code',
    description:
      'Describe the app you need to your AI, publish it with one command and open it with a six-character code. Kipkit apps work offline, can remind you of things and need no app store or server.',
  },
  privacy: {
    path: '/privacy/',
    title: 'Privacy policy | Kipkit',
    description:
      'What the Kipkit website and the Kipkit Android app do with your data: no accounts, no tracking, nothing sent to our servers.',
  },
  notFound: {
    title: 'Page not found | Kipkit',
    text: 'This page does not exist. The address may be mistyped, or the page has moved.',
    back: 'Go to the home page',
  },
  skip: 'Skip to content',
  nav: { label: 'Main', download: 'Download', build: 'For developers', language: 'Language' },
  hero: {
    title: 'Describe an app to your AI. Use it in minutes.',
    lead: 'Kipkit is the new way to make simple apps: your AI builds the app, one command publishes it, and anyone opens it with a code, a link or a QR. No app store, no review queue, no server to run. Apps work offline and can remind you of things.',
    download: 'Get Kipkit',
    build: 'Build an app',
    codeLabel: 'Install code',
    exampleNote: 'Example code',
    gridLabel: 'Apps installed in Kipkit',
    apps: ['Notes', 'Weather', 'Habits'],
    newApp: 'Expenses',
    platforms: 'Kipkit runs on Android today. Windows will follow.',
  },
  steps: {
    title: 'From prompt to app',
    items: [
      {
        title: 'Ask your AI for an app',
        text: 'Claude, ChatGPT or any assistant builds it with the Kipkit skill or MCP server. Plain HTML, CSS and JavaScript, or React, Vue, Svelte: anything that builds to static files.',
      },
      {
        title: 'Publish it',
        text: 'One command signs the package with your key and puts it in a registry: a folder on your PC or any static host. You get a six-character code.',
        code: 'kipkit publish',
      },
      {
        title: 'Open it with the code',
        text: 'Type the code in Kipkit, or send it to anyone you want to have the app. Kipkit shows what the app may do before installing it, and updates arrive on their own, only from the same author.',
      },
    ],
  },
  comparison: {
    title: 'What a web page cannot do',
    lead: 'A Kipkit app is a normal web app. Kipkit adds what the browser keeps out of reach.',
    caption: 'A web app in the browser compared with the same app in Kipkit',
    web: 'Web app in the browser',
    kipkit: 'Same app in Kipkit',
    rows: [
      {
        topic: 'Install',
        web: 'From a hosted website, through the browser menu',
        kipkit: 'A code, link or QR from any static host, even your PC',
      },
      {
        topic: 'Offline',
        web: 'Only what the service worker cached, and the browser may evict it',
        kipkit: 'The whole signed package is on the phone and is never evicted',
      },
      {
        topic: 'Scheduled reminders',
        web: 'Not available',
        kipkit: 'Yes, even with the app closed',
      },
      { topic: 'Background work', web: 'Chromium only, hours apart', kipkit: 'Planned' },
      {
        topic: 'Code integrity',
        web: 'The server can change the code at any time',
        kipkit: 'Signed; updates only from the same author key',
      },
      {
        topic: 'Network',
        web: 'Any site by default',
        kipkit: 'Denied by default; only the domains the app declares',
      },
      {
        topic: 'Reach',
        web: 'Every browser, iPhone included',
        kipkit: 'Android today; Windows later',
      },
    ],
  },
  safety: {
    title: 'Safe by default',
    facts: [
      {
        term: 'Each app on its own',
        text: 'Every app runs in its own origin. It cannot read another app’s data or leave its own pages.',
      },
      {
        term: 'No network unless declared',
        text: 'An app can only reach the domains it lists, and you see that list before installing.',
      },
      {
        term: 'Signed packages',
        text: 'The first install pins the author’s key. An update signed with another key is refused.',
      },
      {
        term: 'Nothing sent to us',
        text: 'Kipkit has no accounts and sends no data to our servers.',
      },
    ],
  },
  build: {
    title: 'For developers',
    lead: 'Build with the web you already know. The same package runs in any browser, and inside Kipkit it gains reminders, notifications and storage that stays.',
    points: [
      'Any framework that builds to static HTML, CSS, JavaScript and WebAssembly.',
      'A small SDK: check a capability with host.has() and the app keeps working where it is missing.',
      'A CLI, an MCP server and a skill, so an AI can create, validate and publish apps on the first try.',
    ],
    snippetLabel: 'Schedule a daily reminder',
    copy: 'Copy code',
    copied: 'Copied',
    copyFailed: 'Copy failed',
  },
  download: {
    title: 'Get Kipkit',
    requirements: 'Needs Android 8.0 or later. Windows will follow.',
    soonText:
      'The alpha is almost ready. Write to us and we will send it to you as soon as it is out.',
    soonAction: 'Ask for the alpha',
    soonSubject: 'Kipkit alpha',
    soonNote: 'We use your email address only to send you the alpha.',
    button: (version, size) => `Download Kipkit ${version} (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'Copy SHA-256 checksum',
    sideload: 'Your phone will ask you to allow installing apps from your browser the first time.',
  },
  footer: {
    license: 'Kipkit is open source under the Apache 2.0 license.',
    contact: 'Contact',
    privacy: 'Privacy',
    source: 'Source code',
    issues: 'Report a bug',
    languages: 'Languages',
  },
  privacyPage: {
    updated: 'Last updated: 14 December 2026',
    sections: [
      {
        title: 'Who is responsible',
        paragraphs: [
          'The person responsible for your data (the data controller) is {controller}, in Spain. For anything about this policy, write to contact@kipkit.dev.',
          'We do not sell data, build profiles or make automated decisions about you.',
        ],
      },
      {
        title: 'This website',
        paragraphs: [
          'kipkit.dev sets no cookies, runs no analytics, tracking or advertising, and loads nothing from other sites: fonts and images come from kipkit.dev itself.',
          'Our host, Cloudflare, processes technical data of each visit, such as your IP address, your browser and the page you ask for, to deliver the site and protect it from attacks. The legal basis is our legitimate interest in running a secure website (Art. 6(1)(f) GDPR). Cloudflare acts on our behalf under a data processing agreement and keeps this data only as long as it needs for that purpose; we do not store it or use it to identify you.',
          'If Cloudflare has to check that a visit is not an automated attack, it may set a security cookie (cf_clearance). It is strictly necessary for that check, needs no consent and is not used to track you.',
        ],
      },
      {
        title: 'When you write to us',
        paragraphs: [
          'If you email contact@kipkit.dev, for example to ask for the alpha, we receive your email address and your message. We use them only to answer you and, if you asked for the alpha, to send it to you.',
          'The legal basis is our legitimate interest in answering the messages we receive (Art. 6(1)(f) GDPR) and, for the alpha, your consent (Art. 6(1)(a) GDPR), which you can withdraw at any time by writing to us.',
          'Email reaches us through Cloudflare Email Routing and is kept in our Gmail mailbox (Google). We delete it when we no longer need it to answer you, and at the latest 12 months after your last message. Alpha requests are deleted once we have sent you the alpha, or earlier if you ask.',
        ],
      },
      {
        title: 'The Kipkit app',
        paragraphs: [
          'Kipkit has no accounts and sends no data to us. Your apps and their data stay on your phone, and we cannot see them.',
          'Kipkit connects only to: the registries you add, to download apps and check for their updates; GitHub (GitHub, Inc.), at most every 6 hours, to check for and download new versions of Kipkit; and the domains each app declares, which you see before installing it. Like any website, these services see your IP address; Kipkit sends them no identifier of you or your phone. The Kipkit update check is based on our legitimate interest in keeping the app secure and up to date (Art. 6(1)(f) GDPR).',
          'The camera is used only to scan QR codes, and notifications only to show the reminders your apps schedule. You can revoke both in Android settings.',
        ],
      },
      {
        title: 'Apps you install',
        paragraphs: [
          'Each app is made and published by its author, not by us. An app can only send data to the domains it declared. If an app handles personal data, its author is responsible for it: check the author’s own policy. The same goes for registries run by other people: whoever runs them is responsible for what they log.',
        ],
      },
      {
        title: 'Transfers outside the EU',
        paragraphs: [
          'Cloudflare, Google and GitHub are based in the United States. Transfers to them rely on the EU-US Data Privacy Framework, in which they take part, and on the European Commission’s standard contractual clauses.',
        ],
      },
      {
        title: 'Your rights',
        paragraphs: [
          'You can ask us for access to your data, to correct or delete it, to restrict or object to how we use it, and to receive it in a portable format. Write to contact@kipkit.dev; we answer within one month. As we hold very little data, we may ask for details that let us find what concerns you, such as the address you wrote from.',
          'If you think we have not handled your data properly, you can complain to the Spanish Data Protection Agency (AEPD, www.aepd.es) or to the data protection authority of your country.',
        ],
      },
      {
        title: 'Changes',
        paragraphs: ['If this policy changes, the date at the top changes with it.'],
      },
    ],
  },
};
