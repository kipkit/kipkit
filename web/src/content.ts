// Types and registry of the website's languages. The texts live in
// src/i18n/{lang}.ts, one file per language with the same shape. Claims about
// Kipkit must match docs/00-vision.md ("Kipkit vs a PWA") and the specs:
// nothing may promise more than the launcher does today. When a text changes,
// change it in every language file.

import { de } from './i18n/de.ts';
import { en } from './i18n/en.ts';
import { es } from './i18n/es.ts';
import { fr } from './i18n/fr.ts';
import { it } from './i18n/it.ts';
import { pt } from './i18n/pt.ts';

// Order of the language menu; English is the default (x-default, at /).
export const languages = ['en', 'es', 'pt', 'fr', 'de', 'it'] as const;
export type Lang = (typeof languages)[number];

export interface ComparisonRow {
  topic: string;
  web: string;
  kipkit: string;
}

export interface Step {
  title: string;
  text: string;
  code?: string;
}

export interface Fact {
  term: string;
  text: string;
}

export interface Content {
  /** BCP 47 tag for `lang` and `hreflang`. */
  code: string;
  /** Open Graph locale. */
  locale: string;
  /** The language's own name, shown in the language menu. */
  name: string;
  home: { path: string; title: string; description: string };
  privacy: { path: string; title: string; description: string };
  notFound: { title: string; text: string; back: string };
  skip: string;
  nav: { label: string; download: string; build: string; language: string };
  hero: {
    title: string;
    lead: string;
    download: string;
    build: string;
    codeLabel: string;
    exampleNote: string;
    gridLabel: string;
    apps: [string, string, string];
    newApp: string;
    /** Where Kipkit runs today; kept out of the headline on purpose. */
    platforms: string;
  };
  steps: { title: string; items: [Step, Step, Step] };
  comparison: {
    title: string;
    lead: string;
    caption: string;
    web: string;
    kipkit: string;
    rows: ComparisonRow[];
  };
  safety: { title: string; facts: Fact[] };
  build: {
    title: string;
    lead: string;
    points: string[];
    snippetLabel: string;
    copy: string;
    copied: string;
    copyFailed: string;
  };
  download: {
    title: string;
    requirements: string;
    soonText: string;
    soonAction: string;
    soonSubject: string;
    /** Shown under the alpha request: what the email address is used for. */
    soonNote: string;
    button: (version: string, size: string) => string;
    checksum: string;
    copyChecksum: string;
    sideload: string;
  };
  footer: {
    license: string;
    contact: string;
    privacy: string;
    source: string;
    issues: string;
    languages: string;
  };
  privacyPage: { updated: string; sections: { title: string; paragraphs: string[] }[] };
}

export const content: Record<Lang, Content> = { en, es, pt, fr, de, it };

// The snippet shown in "For developers"; same API as docs/specs/sdk-api.md.
export const snippet = `import { host } from '@kipkit/sdk';

if (host.has('schedule')) {
  await host.schedule({
    id: 'water',
    at: '2026-12-15T09:00:00',
    title: 'Drink water',
    repeat: 'daily',
  });
}`;
