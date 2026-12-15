/** Helpers to cut pieces out of the normative specs, so the guide never copies a fact by hand. */

export const REPO_URL = 'https://github.com/kipkit/kipkit';
export const REPO_BLOB = `${REPO_URL}/blob/main/`;

/** GitHub-style heading id: lower case, punctuation removed, spaces become hyphens. */
export function slugify(text: string): string {
  return text
    .toLowerCase()
    .replace(/<[^>]*>/g, '')
    .replace(/[^\p{L}\p{N}\s-]/gu, '')
    .trim()
    .replace(/\s/g, '-');
}

export interface Section {
  level: number;
  title: string;
  /** Body including nested headings, without the heading line itself. */
  body: string;
}

/** Splits a document into headings (outside code fences) with their bodies. */
export function sectionsOf(markdown: string): Section[] {
  const lines = markdown.split('\n');
  const found: { level: number; title: string; start: number }[] = [];
  let inFence = false;
  lines.forEach((line, index) => {
    if (/^```/.test(line)) inFence = !inFence;
    const match = inFence ? null : /^(#{1,6}) (.+?)\s*$/.exec(line);
    if (match?.[1] !== undefined && match[2] !== undefined)
      found.push({ level: match[1].length, title: match[2], start: index });
  });
  return found.map((heading, position) => {
    let end = lines.length;
    for (const next of found.slice(position + 1)) {
      if (next.level <= heading.level) {
        end = next.start;
        break;
      }
    }
    return {
      level: heading.level,
      title: heading.title,
      body: lines
        .slice(heading.start + 1, end)
        .join('\n')
        .trim(),
    };
  });
}

/** The section called `title` (at `level` when given), as `## title` plus its body. */
export function pickSection(markdown: string, title: string, level = 2): string {
  const section = sectionsOf(markdown).find(
    (candidate) => candidate.title === title && candidate.level === level,
  );
  if (section === undefined) throw new Error(`Spec section not found: "${title}"`);
  return `${'#'.repeat(level)} ${title}\n\n${section.body}`;
}

/** Every `|` table row of a markdown table found in `text`, as cells. */
export function tableRows(text: string): string[][] {
  return text
    .split('\n')
    .filter((line) => line.startsWith('|') && !/^\|[\s|:-]+\|$/.test(line))
    .map((line) =>
      line
        .slice(1, -1)
        .split(/(?<!\\)\|/)
        .map((cell) => cell.trim()),
    );
}

/** Rewrites relative links of a spec so they work from the guide: known specs map to guide pages. */
export function rewriteSpecLinks(
  text: string,
  specPath: string,
  guidePages: Record<string, string>,
): string {
  const base = new URL(specPath, 'file:///repo/');
  return text.replace(/\]\(([^)\s]+)\)/g, (whole, target: string) => {
    if (/^(https?:|mailto:|#)/.test(target)) return whole;
    const [path = '', anchor] = target.split('#');
    const resolved = new URL(path, base).pathname.replace(/^\/repo\//, '');
    const page = guidePages[resolved];
    if (page !== undefined) return `](${page}${anchor === undefined ? '' : `#${anchor}`})`;
    return `](${REPO_BLOB}${resolved}${anchor === undefined ? '' : `#${anchor}`})`;
  });
}
