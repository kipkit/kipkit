// docs/specs/package-format.md#publish-time-host-check: finds the absolute URLs a package's text files mention.
type Range = readonly [start: number, end: number];

export interface UrlMention {
  index: number;
  host: string;
  port: number | undefined;
  /** True when the URL sits where the WebView fetches it (a request, a resource attribute, CSS `url()`); false for any other mention. */
  isLoad: boolean;
}

interface ScanContext {
  /** The file sets a loading `rel` (stylesheet, preload, icon…) on an element, so assigning that element's `href` loads something. */
  createsLinks: boolean;
}

type SegmentKind = 'js' | 'css' | 'plain' | 'attribute';

const MARKUP_EXTENSIONS = new Set(['html', 'htm', 'xhtml', 'svg', 'xml']);
const SCRIPT_EXTENSIONS = new Set(['js', 'mjs', 'cjs', 'jsx', 'ts', 'tsx', 'mts', 'cts']);
const PLAIN_EXTENSIONS = new Set(['json', 'webmanifest', 'geojson']);
const SCRIPT_TYPES = new Set(['', 'module', 'text/javascript', 'application/javascript']);
const TEXT_ATTRIBUTES = new Set(['placeholder', 'title', 'alt', 'aria-label', 'aria-description']);
const NAVIGATION_TAGS = new Set(['a', 'area']);
const NAVIGATION_ATTRIBUTES = new Set(['href', 'xlink:href']);
const WORDS_BEFORE_REGEX = new Set([
  'return',
  'typeof',
  'instanceof',
  'in',
  'of',
  'new',
  'delete',
  'void',
  'throw',
  'case',
  'do',
  'else',
  'yield',
  'await',
]);

const SCHEME_URL = /\b(?:https|wss):(?:\\?\/){2}((?:\[[0-9a-f:.]*\])?[^\s/\\?#"'`<>)\]}]*)/gi;
const QUOTED_RELATIVE_URL = /(["'`])(\/\/[a-z0-9][a-z0-9.-]*\.[a-z]{2,}[^\s"'`]*)/gi;
const ATTRIBUTE_RELATIVE_URL = /(?:^|[\s,;=(])(\/\/[a-z0-9][a-z0-9.-]*\.[a-z]{2,}[^\s"'`,]*)/gi;
const CSS_RELATIVE_URL =
  /(?:url\(\s*["']?|@import\s+["']?)(\/\/[a-z0-9][a-z0-9.-]*\.[a-z]{2,}[^\s"')]*)/gi;
const HOST_SHAPE = /^(?:[a-z0-9-]+\.)*[a-z0-9-]+$|^\[[0-9a-f:.]+\]$/;
const DYNAMIC_AUTHORITY = /[${%]/;
const JS_TOKEN = /["'`/{}]/g;
const TAG_START = /<([a-zA-Z][a-zA-Z0-9:-]*)/y;
const ATTRIBUTE = /([^\s"'<>/=]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'<>`]+)))?/y;
const WHITESPACE = /\s/;
const CONTEXT_CHARACTERS = 300;
const LINK_BEFORE_URL = /<(?:a|area)\b[^<>]*\bhref\s*=\s*\\?["']$/i;
const TEXT_ATTRIBUTE_BEFORE_URL = /\b(?:placeholder|title|alt|aria-label)\s*=\s*\\?["']$/i;
const NAVIGATION_BEFORE_URL =
  /(?:\bopen\s*\(|\blocation(?:\.(?:href|assign|replace))?\s*(?:=|\())\s*["'`]$/;
const URL_FUNCTION_BEFORE_URL = /\burl$/i;
// A string literal that ends right after one of these is fetched: calls that request, resource attributes in HTML text, module imports.
const LOAD_BEFORE_URL =
  /(?:\b(?:fetch|import|importScripts|axios(?:\.\w+)?)\s*\(\s*|\bnew\s+(?:WebSocket|EventSource|Worker|SharedWorker|Request)\s*\(\s*|\bsendBeacon\s*\(\s*|\$\.(?:get|post|ajax|getJSON|getScript)\s*\(\s*|\.open\s*\(\s*(["'`])[A-Za-z]+\1\s*,\s*|\b(?:import|from)\s+|\.(?:src|srcset|poster)\s*=\s*|\bsetAttribute\s*\(\s*["'`](?:src|srcset|poster|action|formaction|data)["'`]\s*,\s*|<[a-z][^<>]*\b(?:src|srcset|poster|action|formaction|data|background)\s*=\s*\\?|<link\b[^<>]*\bhref\s*=\s*\\?|\burl\(\s*)["'`]$/i;
const LINK_ASSIGNMENT_BEFORE_URL =
  /(?:\.href\s*=\s*|\bsetAttribute\s*\(\s*["'`]href["'`]\s*,\s*)["'`]$/;
const CREATES_LINKS =
  /(?:\.rel\s*=\s*|\bsetAttribute\s*\(\s*["'`]rel["'`]\s*,\s*)["'`](?:stylesheet|preload|modulepreload|prefetch|preconnect|dns-prefetch|icon|manifest)["'`]/;
const CSS_LOAD_BEFORE_URL = /(?:\burl\(\s*|@import\s+(?:url\(\s*)?)["']?$/i;
const LOAD_ATTRIBUTES = new Set([
  'src',
  'srcset',
  'imagesrcset',
  'poster',
  'action',
  'formaction',
  'background',
  'ping',
]);
const SVG_LOAD_TAGS = new Set(['image', 'use', 'script', 'feimage', 'mpath']);
// `<link rel>` values that only describe or point at another page; any other value makes the browser fetch the target.
const HARMLESS_RELS = new Set([
  'canonical',
  'alternate',
  'author',
  'license',
  'help',
  'bookmark',
  'prev',
  'next',
  'me',
  'search',
  'external',
  'nofollow',
  'noopener',
  'noreferrer',
  'tag',
  'privacy-policy',
  'terms-of-service',
]);
const TEXT_END = /[\s"'`<>)]/;

function extensionOf(path: string): string {
  const name = path.slice(path.lastIndexOf('/') + 1);
  return name.includes('.') ? name.slice(name.lastIndexOf('.') + 1).toLowerCase() : '';
}

function lineEnd(text: string, from: number): number {
  const end = text.indexOf('\n', from);
  return end < 0 ? text.length : end;
}

function skipString(text: string, start: number, quote: string): number {
  let index = start + 1;
  while (index < text.length) {
    const char = text[index];
    if (char === '\\') index += 2;
    else if (char === quote) return index + 1;
    else if (char === '\n') return index;
    else index += 1;
  }
  return text.length;
}

function startsRegex(text: string, slash: number): boolean {
  let index = slash - 1;
  while (index >= 0 && WHITESPACE.test(text[index] ?? '')) index -= 1;
  if (index < 0) return true;
  const previous = text[index] ?? '';
  if (previous === ')' || previous === ']' || previous === '"' || previous === "'") return false;
  if (previous === '`') return false;
  if (!/[\w$]/.test(previous)) return true;
  const end = index + 1;
  while (index >= 0 && /[\w$]/.test(text[index] ?? '')) index -= 1;
  return WORDS_BEFORE_REGEX.has(text.slice(index + 1, end));
}

function skipRegex(text: string, slash: number): number {
  let inClass = false;
  for (let index = slash + 1; index < text.length; index += 1) {
    const char = text[index];
    if (char === '\n') return slash + 1;
    if (char === '\\') index += 1;
    else if (char === '[') inClass = true;
    else if (char === ']') inClass = false;
    else if (char === '/' && !inClass) return index + 1;
  }
  return slash + 1;
}

function skipTemplate(text: string, start: number, comments: Range[]): number {
  let index = start + 1;
  while (index < text.length) {
    const char = text[index];
    if (char === '\\') index += 2;
    else if (char === '`') return index + 1;
    else if (char === '$' && text[index + 1] === '{')
      index = scanScript(text, index + 2, comments, true);
    else index += 1;
  }
  return text.length;
}

/** Walks code, skipping strings, templates and regular expressions, and records where the comments are. */
function scanScript(text: string, start: number, comments: Range[], isNested: boolean): number {
  const token = new RegExp(JS_TOKEN);
  let depth = 0;
  let index = start;
  for (;;) {
    token.lastIndex = index;
    const match = token.exec(text);
    if (match === null) return text.length;
    const char = match[0];
    index = match.index + 1;
    if (char === '{') depth += 1;
    else if (char === '}') {
      if (isNested && depth === 0) return index;
      depth = Math.max(0, depth - 1);
    } else if (char === '"' || char === "'") index = skipString(text, match.index, char);
    else if (char === '`') index = skipTemplate(text, match.index, comments);
    else if (text[index] === '/') {
      const end = lineEnd(text, match.index);
      comments.push([match.index, end]);
      index = end;
    } else if (text[index] === '*') {
      const close = text.indexOf('*/', index + 1);
      const end = close < 0 ? text.length : close + 2;
      comments.push([match.index, end]);
      index = end;
    } else if (startsRegex(text, match.index)) index = skipRegex(text, match.index);
  }
}

function scriptComments(text: string): Range[] {
  const comments: Range[] = [];
  scanScript(text, 0, comments, false);
  return comments;
}

function styleComments(text: string): Range[] {
  const comments: Range[] = [];
  const token = /["'/]/g;
  for (let match = token.exec(text); match !== null; match = token.exec(text)) {
    const char = match[0];
    if (char === '/' && text[match.index + 1] === '*') {
      const close = text.indexOf('*/', match.index + 2);
      const end = close < 0 ? text.length : close + 2;
      comments.push([match.index, end]);
      token.lastIndex = end;
    } else if (char !== '/') token.lastIndex = skipString(text, match.index, char);
  }
  return comments;
}

function authorityToMention(
  authority: string,
  index: number,
  isLoad: boolean,
): UrlMention | undefined {
  if (authority === '' || DYNAMIC_AUTHORITY.test(authority)) return undefined;
  let url: URL;
  try {
    url = new URL(`https://${authority}`);
  } catch {
    return undefined;
  }
  const host = url.hostname.replace(/\.$/, '');
  if (!HOST_SHAPE.test(host)) return undefined;
  return { index, host, port: url.port === '' ? undefined : Number(url.port), isLoad };
}

type ScriptVerdict = 'skip' | 'load' | 'text';

/**
 * How a URL found in script or JSON text counts. A URL inside a sentence ("see https://…"), one that ends in an ellipsis, a
 * link's `href`, a placeholder and the target of `open()` or `location` are text or navigation (`skip`: the runtime confirms
 * navigation with the user). A string passed to a request call or assigned to a resource attribute is a `load`; any other
 * string is `text`: it may be shown, opened in the system browser or never used, so it is only worth a warning.
 */
function scriptVerdict(text: string, index: number, context: ScanContext): ScriptVerdict {
  const before = text.slice(Math.max(0, index - CONTEXT_CHARACTERS), index);
  const previous = before.slice(-1);
  const end = text.slice(index).search(TEXT_END);
  const token = text.slice(index, end < 0 ? undefined : index + end);
  if (token.endsWith('…') || token.endsWith('...')) return 'skip';
  if (previous === '' || previous === '=') return 'text';
  if (previous === '(') return URL_FUNCTION_BEFORE_URL.test(before.slice(0, -1)) ? 'load' : 'skip';
  if (!'"\'`'.includes(previous)) return 'skip';
  if (
    [LINK_BEFORE_URL, TEXT_ATTRIBUTE_BEFORE_URL, NAVIGATION_BEFORE_URL].some((p) => p.test(before))
  )
    return 'skip';
  if (LOAD_BEFORE_URL.test(before)) return 'load';
  return context.createsLinks && LINK_ASSIGNMENT_BEFORE_URL.test(before) ? 'load' : 'text';
}

function relativeIsLoad(text: string, quoteIndex: number, context: ScanContext): boolean {
  const before = text.slice(Math.max(0, quoteIndex + 1 - CONTEXT_CHARACTERS), quoteIndex + 1);
  return (
    LOAD_BEFORE_URL.test(before) ||
    (context.createsLinks && LINK_ASSIGNMENT_BEFORE_URL.test(before))
  );
}

function mentionsIn(
  text: string,
  kind: SegmentKind,
  context: ScanContext,
  isAttributeLoad = false,
): UrlMention[] {
  if (!text.includes('//') && !text.includes('\\/')) return [];
  const mentions: UrlMention[] = [];
  const add = (mention: UrlMention | undefined): void => {
    if (mention !== undefined) mentions.push(mention);
  };
  const isScript = kind === 'js' || kind === 'plain';
  for (const match of text.matchAll(SCHEME_URL)) {
    let isLoad = isAttributeLoad;
    if (isScript) {
      const verdict = scriptVerdict(text, match.index, context);
      if (verdict === 'skip') continue;
      isLoad = kind === 'js' && verdict === 'load';
    } else if (kind === 'css') {
      isLoad = CSS_LOAD_BEFORE_URL.test(text.slice(Math.max(0, match.index - 40), match.index));
    }
    add(authorityToMention(match[1] ?? '', match.index, isLoad));
  }
  const relative =
    kind === 'attribute'
      ? ATTRIBUTE_RELATIVE_URL
      : kind === 'css'
        ? CSS_RELATIVE_URL
        : QUOTED_RELATIVE_URL;
  for (const match of text.matchAll(relative)) {
    const url = match[isScript ? 2 : 1] ?? '';
    const isLoad = isScript
      ? kind === 'js' && relativeIsLoad(text, match.index, context)
      : kind === 'css' || isAttributeLoad;
    add(authorityToMention(url.slice(2).split(/[/?#]/)[0] ?? '', match.index, isLoad));
  }
  return mentions;
}

function mentionsOutsideComments(
  text: string,
  kind: SegmentKind,
  context: ScanContext,
): UrlMention[] {
  const mentions = mentionsIn(text, kind, context);
  if (mentions.length === 0 || kind === 'plain' || kind === 'attribute') return mentions;
  const comments = kind === 'js' ? scriptComments(text) : styleComments(text);
  return mentions.filter(
    ({ index }) => !comments.some(([start, end]) => index >= start && index < end),
  );
}

function shifted(mentions: UrlMention[], offset: number): UrlMention[] {
  return mentions.map((mention) => ({ ...mention, index: mention.index + offset }));
}

interface MarkupAttribute {
  name: string;
  value: string;
}

function readAttributes(
  text: string,
  start: number,
): { attributes: MarkupAttribute[]; end: number } {
  const attributes: MarkupAttribute[] = [];
  let index = start;
  while (index < text.length) {
    while (index < text.length && (WHITESPACE.test(text[index] ?? '') || text[index] === '/'))
      index += 1;
    if (text[index] === '>') return { attributes, end: index + 1 };
    ATTRIBUTE.lastIndex = index;
    const match = ATTRIBUTE.exec(text);
    if (match === null) index += 1;
    else {
      attributes.push({
        name: (match[1] ?? '').toLowerCase(),
        value: match[2] ?? match[3] ?? match[4] ?? '',
      });
      index = ATTRIBUTE.lastIndex;
    }
  }
  return { attributes, end: text.length };
}

function relIsLoad(attributes: MarkupAttribute[]): boolean {
  const rel = attributes.find(({ name }) => name === 'rel')?.value.toLowerCase() ?? '';
  const tokens = rel.split(/\s+/).filter((token) => token !== '');
  return tokens.length === 0 || tokens.some((token) => !HARMLESS_RELS.has(token));
}

function isLoadAttribute(tag: string, name: string, attributes: MarkupAttribute[]): boolean {
  if (LOAD_ATTRIBUTES.has(name)) return true;
  if (name === 'data') return tag === 'object';
  if (name === 'manifest') return tag === 'html';
  if (name === 'content') {
    const equiv = attributes.find(({ name: other }) => other === 'http-equiv')?.value ?? '';
    return tag === 'meta' && equiv.trim().toLowerCase() === 'refresh';
  }
  if (name !== 'href' && name !== 'xlink:href') return false;
  if (tag === 'base') return true;
  if (tag === 'link') return relIsLoad(attributes);
  return SVG_LOAD_TAGS.has(tag);
}

function attributeMentions(
  tag: string,
  attributes: MarkupAttribute[],
  at: number,
  context: ScanContext,
): UrlMention[] {
  return attributes.flatMap(({ name, value }) => {
    if (NAVIGATION_TAGS.has(tag) && NAVIGATION_ATTRIBUTES.has(name)) return [];
    if (TEXT_ATTRIBUTES.has(name)) return [];
    if (name === 'style') return shifted(mentionsIn(value, 'css', context), at);
    if (name.startsWith('on')) return shifted(mentionsIn(value, 'js', context), at);
    const isLoad = isLoadAttribute(tag, name, attributes);
    return shifted(mentionsIn(value, 'attribute', context, isLoad), at);
  });
}

function scriptKind(attributes: MarkupAttribute[]): SegmentKind {
  const type =
    attributes
      .find(({ name }) => name === 'type')
      ?.value.trim()
      .toLowerCase() ?? '';
  return SCRIPT_TYPES.has(type) ? 'js' : 'plain';
}

function markupMentions(text: string, context: ScanContext): UrlMention[] {
  const mentions: UrlMention[] = [];
  let index = 0;
  while (index < text.length) {
    const open = text.indexOf('<', index);
    if (open < 0) break;
    if (text.startsWith('<!--', open)) {
      const close = text.indexOf('-->', open + 4);
      index = close < 0 ? text.length : close + 3;
      continue;
    }
    TAG_START.lastIndex = open;
    const start = TAG_START.exec(text);
    if (start === null) {
      index = open + 1;
      continue;
    }
    const tag = (start[1] ?? '').toLowerCase();
    const { attributes, end } = readAttributes(text, open + start[0].length);
    mentions.push(...attributeMentions(tag, attributes, open, context));
    index = end;
    if (tag !== 'script' && tag !== 'style') continue;
    const close = new RegExp(`</${tag}`, 'gi');
    close.lastIndex = end;
    const closing = close.exec(text);
    const contentEnd = closing === null ? text.length : closing.index;
    const kind = tag === 'style' ? 'css' : scriptKind(attributes);
    mentions.push(
      ...shifted(mentionsOutsideComments(text.slice(end, contentEnd), kind, context), end),
    );
    index = contentEnd;
  }
  return mentions;
}

/** Absolute and protocol-relative URLs in a text file, outside comments; `[]` for files that are not scanned. */
function scanned(path: string, text: string): UrlMention[] {
  const extension = extensionOf(path);
  const context: ScanContext = { createsLinks: CREATES_LINKS.test(text) };
  if (MARKUP_EXTENSIONS.has(extension)) return markupMentions(text, context);
  if (SCRIPT_EXTENSIONS.has(extension)) return mentionsOutsideComments(text, 'js', context);
  if (extension === 'css') return mentionsOutsideComments(text, 'css', context);
  // Data files are never fetched by the launcher itself (it ignores web manifests); a URL in them is only a mention.
  if (PLAIN_EXTENSIONS.has(extension)) return mentionsIn(text, 'plain', context);
  return [];
}

/** Absolute and protocol-relative URLs in a text file, outside comments, in file order; `[]` for files that are not scanned. */
export function findUrlMentions(path: string, text: string): UrlMention[] {
  return scanned(path, text).sort((a, b) => a.index - b.index);
}
