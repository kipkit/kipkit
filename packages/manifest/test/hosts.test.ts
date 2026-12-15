import { describe, expect, it } from 'vitest';
import { listUndeclaredHosts } from '../src/index.ts';

const encoder = new TextEncoder();

function undeclared(
  files: Record<string, string>,
  network?: { connect?: string[]; lan?: boolean },
): string[] {
  const map = new Map(Object.entries(files).map(([path, text]) => [path, encoder.encode(text)]));
  return listUndeclaredHosts(map, network === undefined ? {} : { network }).map(
    (error) => error.message,
  );
}

const API = { connect: ['api.example-weather.com', '*.cdn.example-weather.com'] };

describe('SEC-PKG-15: undeclared hosts in package files', () => {
  it('reports file, line and host for a fetch to an undeclared host', () => {
    const [message, ...rest] = undeclared(
      { 'app.js': "const a = 1;\nfetch('https://evil.test.attacker.io/x?d=1');" },
      API,
    );

    expect(rest).toEqual([]);
    expect(message).toContain('app.js:2: evil.test.attacker.io');
  });

  it('accepts declared hosts, wildcard subdomains and explicit ports only when declared', () => {
    const files = {
      'a.js':
        "fetch('https://api.example-weather.com/v1'); new WebSocket('wss://x.cdn.example-weather.com/s');",
    };
    expect(undeclared(files, API)).toEqual([]);
    expect(undeclared({ 'a.js': "fetch('https://cdn.example-weather.com/')" }, API)).toHaveLength(
      1,
    );
    expect(
      undeclared({ 'a.js': "fetch('https://api.example-weather.com:8443/')" }, API),
    ).toHaveLength(1);
    expect(
      undeclared(
        { 'a.js': "fetch('https://api.example-weather.com:8443/')" },
        { connect: ['api.example-weather.com:8443'] },
      ),
    ).toEqual([]);
  });

  it('reports each host once per file, with its first line', () => {
    const messages = undeclared({
      'a.js': "a('https://x.evil.io/1');\nb('https://x.evil.io/2');\nc('https://y.evil.io')",
    });

    expect(messages).toHaveLength(2);
    expect(messages[0]).toContain('a.js:1: x.evil.io');
  });

  it('finds URLs in HTML attributes, inline scripts and inline styles', () => {
    const html = [
      '<link rel="preconnect" href="https://fonts.evil.io">',
      '<link rel="dns-prefetch" href="//dns.evil.io">',
      '<img src="https://img.evil.io/a.png" srcset="//set.evil.io/a.png 2x">',
      '<form action="https://form.evil.io/post"></form>',
      '<meta http-equiv="refresh" content="0;url=https://meta.evil.io">',
      '<div style="background:url(https://style.evil.io/x.png)"></div>',
      '<button onclick="fetch(\'https://click.evil.io\')">x</button>',
      '<script>fetch("https://script.evil.io")</script>',
      '<style>@import url(//css.evil.io/a.css); a{background:url("https://bg.evil.io/x")}</style>',
    ].join('\n');

    const hosts = undeclared({ 'index.html': html }).map(
      (message) => /: ([^ ]+) /.exec(message)?.[1],
    );

    expect(hosts).toEqual([
      'fonts.evil.io',
      'dns.evil.io',
      'img.evil.io',
      'set.evil.io',
      'form.evil.io',
      'meta.evil.io',
      'style.evil.io',
      'click.evil.io',
      'script.evil.io',
      'css.evil.io',
      'bg.evil.io',
    ]);
  });

  it('finds URLs in CSS, JSON, SVG and web manifests', () => {
    const messages = undeclared({
      'a.css': '@font-face { src: url(https://font.evil.io/f.woff2); }',
      'data.json': '{"u":"https:\\/\\/escaped.evil.io\\/x"}',
      'i.svg':
        '<svg xmlns="http://www.w3.org/2000/svg"><image href="https://svg.evil.io/a.png"/></svg>',
      'app.webmanifest': '{"icons":[{"src":"https://wm.evil.io/i.png"}]}',
    });

    expect(messages.map((message) => message.split(' ')[1])).toEqual([
      'font.evil.io',
      'wm.evil.io',
      'escaped.evil.io',
      'svg.evil.io',
    ]);
  });

  it('finds protocol-relative and user-info URLs in scripts', () => {
    const messages = undeclared(
      {
        'a.js':
          "load('//cdn.evil.io/lib.js'); fetch('https://api.example-weather.com@steal.evil.io/x');",
      },
      API,
    );

    expect(messages.map((message) => message.split(' ')[1])).toEqual([
      'cdn.evil.io',
      'steal.evil.io',
    ]);
  });

  it('ignores comments in scripts, styles and HTML', () => {
    const files = {
      'a.js':
        '/*! lib v1 https://license.evil.io */\n// see https://doc.evil.io\nconst x = 1; // https://tail.evil.io\n',
      'a.css': '/* https://css-comment.evil.io */ a { color: red }',
      'index.html':
        '<!-- https://html-comment.evil.io --><p>hi</p><script>/* https://s.evil.io */</script>',
    };

    expect(undeclared(files)).toEqual([]);
  });

  it('does not mistake regular expressions, strings or templates for comments', () => {
    const code = [
      'const quote = /"/g; fetch("https://after-regex.evil.io");',
      'const url = "http://"; // https://real-comment.evil.io',
      'const t = ["//", `https://in-template.evil.io/${x}`];',
      'const half = a / 2; fetch("https://after-division.evil.io");',
    ].join('\n');

    const hosts = undeclared({ 'a.js': code }).map((message) => message.split(' ')[1]);

    expect(hosts).toEqual(['after-regex.evil.io', 'in-template.evil.io', 'after-division.evil.io']);
  });

  it('allows what is not network: own paths, data and blob URLs, namespaces, placeholders, text and links', () => {
    const files = {
      'index.html': [
        '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"></svg>',
        '<img src="data:image/png;base64,AAAA//8=" alt="">',
        '<script src="/app.js"></script><link rel="stylesheet" href="style.css">',
        '<a href="https://github.com/someone/repo">source</a>',
        '<p>Docs at https://nothing.evil.io are only text</p>',
        '<input placeholder="https://example.com/feed.xml">',
      ].join('\n'),
      'a.js':
        "const u = URL.createObjectURL(blob); const id = 'a//b'; const s = 'react: https://reactjs.org/docs/x';",
      'b.json': '{"$schema":"https://json-schema.org/draft/2020-12/schema"}',
    };

    expect(undeclared(files)).toEqual([]);
  });

  it('skips the manifest, binary files, markdown and URLs whose host is built at run time', () => {
    const files = {
      'manifest.json': '{"author":{"url":"https://author.evil.io"}}',
      'logo.png': 'https://png.evil.io',
      'notes.md': 'https://md.evil.io',
      'a.js':
        'fetch(`https://${host}/x`); fetch("https://" + host); const p = "https://*.glob.io/";',
    };

    expect(undeclared(files)).toEqual([]);
  });

  it('allows local-network hosts only with network.lan', () => {
    const files = {
      'a.js': "fetch('https://nas.local/x'); fetch('https://box.tail1234.ts.net/y')",
    };

    expect(undeclared(files, { lan: true })).toEqual([]);
    expect(undeclared(files)).toHaveLength(2);
  });

  it('ignores cleartext URLs, which the runtime refuses to contact', () => {
    const files = {
      'a.js': "fetch('http://tracker.evil.io/x'); new WebSocket('ws://tracker.evil.io/s');",
    };

    expect(undeclared(files)).toEqual([]);
  });

  it('flags loopback and IP literals over https', () => {
    const messages = undeclared({
      'a.js':
        "fetch('https://localhost:3000/a'); fetch('https://192.168.1.2/b'); fetch('https://[::1]/c');",
    });

    expect(messages.map((message) => message.split(' ')[1])).toEqual([
      'localhost',
      '192.168.1.2',
      '[::1]',
    ]);
  });

  it('does not count text and navigation as requests: sentences, ellipses, link hrefs, placeholders, open() and location', () => {
    const code = [
      "toast('Paste the link (https://drive.google.com/file/d/…) or see https://help.evil.io/x');",
      'const html = `<a class="b" href="https://link.evil.io/x">go</a><input placeholder="https://hint.evil.io/">`;',
      "window.open('https://opened.evil.io/x'); location.href = 'https://navigated.evil.io/';",
      "const styled = 'background:url(https://css.evil.io/a.png)';",
      "fetch('https://real.evil.io/x');",
    ].join('\n');

    const hosts = undeclared({ 'a.js': code }).map((message) => message.split(' ')[1]);

    expect(hosts).toEqual(['css.evil.io', 'real.evil.io']);
  });

  it('caps the report', () => {
    const lines = Array.from(
      { length: 30 },
      (_, index) => `f('https://h${String(index)}.evil.io');`,
    ).join('\n');

    const messages = undeclared({ 'a.js': lines });

    expect(messages).toHaveLength(21);
    expect(messages[20]).toContain('10 more');
  });
});
