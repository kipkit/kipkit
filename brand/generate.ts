// Generates every Kipkit logo file from one geometry, so the master SVG and the
// Android icons never drift apart. Run with `pnpm brand` after changing a value.
//
// The mark is a "K": a vertical bar, two diagonal strokes and a tile (the app)
// pulled out of the letter. Coordinates are in a 1000-unit square.

import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');

export const palette = {
  tileTop: '#2E3CFF',
  tileBottom: '#1A23B8',
  mark: '#F4F5FF',
  accent: '#FFC93C',
} as const;

interface Vertex {
  x: number;
  y: number;
  r: number;
}

interface Shape {
  vertices: Vertex[];
  accent: boolean;
}

const SQRT2 = Math.SQRT2;
const bar = 166; // vertical bar width
const stroke = 150; // diagonal stroke width
const top = 168;
const bottom = 1000 - top;
const barLeft = 191;
const barGap = 45; // bar to upper stroke, horizontal
const strokeGap = 60; // between the strokes, and around the tile
const tileHalf = 153; // tile half-diagonal (sharp corners)
const cut = 16; // radius of the cut stroke ends
const tileRadius = 34;

function shapes(): Shape[] {
  const half = stroke / 2;
  const edge = half * SQRT2; // a stroke edge shifts x+y (or y-x) by this much
  const upperAxis = 890; // x + y on the upper stroke's axis
  const lowerAxis = 1000 - upperAxis; // y - x on the lower stroke's axis: mirror of the upper one
  const cutX = barLeft + bar + barGap;

  const upperCap = { x: upperAxis - (top + half), y: top + half };
  const lowerCap = { x: bottom - half - lowerAxis, y: bottom - half };
  const lowerStart = upperAxis + edge + strokeGap * SQRT2; // x + y where the lower stroke starts

  const tileSum = upperAxis + edge + tileHalf + strokeGap * SQRT2;
  const tileDiff = lowerAxis - edge - tileHalf - strokeGap * SQRT2;
  const tile = { x: (tileSum - tileDiff) / 2, y: (tileSum + tileDiff) / 2 };

  const onLines = (sum: number, diff: number, r: number): Vertex => ({
    x: (sum - diff) / 2,
    y: (sum + diff) / 2,
    r,
  });

  return [
    {
      accent: false,
      vertices: [
        { x: barLeft, y: top, r: bar / 2 },
        { x: barLeft + bar, y: top, r: bar / 2 },
        { x: barLeft + bar, y: bottom, r: bar / 2 },
        { x: barLeft, y: bottom, r: bar / 2 },
      ],
    },
    {
      accent: false,
      vertices: [
        { x: cutX, y: upperAxis - edge - cutX, r: cut },
        { x: upperCap.x, y: upperCap.y - edge, r: half },
        { x: upperCap.x + edge, y: upperCap.y, r: half },
        { x: cutX, y: upperAxis + edge - cutX, r: cut },
      ],
    },
    {
      accent: false,
      vertices: [
        onLines(lowerStart, lowerAxis - edge, cut),
        { x: lowerCap.x + edge, y: lowerCap.y, r: half },
        { x: lowerCap.x, y: lowerCap.y + edge, r: half },
        onLines(lowerStart, lowerAxis + edge, cut),
      ],
    },
    {
      accent: true,
      vertices: [
        { x: tile.x, y: tile.y - tileHalf, r: tileRadius },
        { x: tile.x + tileHalf, y: tile.y, r: tileRadius },
        { x: tile.x, y: tile.y + tileHalf, r: tileRadius },
        { x: tile.x - tileHalf, y: tile.y, r: tileRadius },
      ],
    },
  ];
}

/** Horizontal extent of the drawn mark, rounded corners included. */
function extent(all: Shape[]): { left: number; right: number } {
  const xs = all.flatMap((s) => s.vertices.map((v) => v.x));
  // The rightmost point is the accent tile's right corner, rounded.
  const tile = item(all.find((s) => s.accent)?.vertices ?? [], 1);
  return { left: Math.min(...xs), right: tile.x - tile.r * (SQRT2 - 1) };
}

/** Largest distance from the centre to the drawn mark, for the adaptive icon safe zone. */
function reach(all: Shape[], shiftX: number): number {
  let max = 0;
  for (const shape of all) {
    for (const v of shape.vertices) {
      // The farthest drawn point near a corner is on its arc: the arc's centre plus its radius.
      const { centre } = corner(shape.vertices, v);
      max = Math.max(max, Math.hypot(centre.x + shiftX - 500, centre.y - 500) + v.r);
    }
  }
  return max;
}

function corner(
  vertices: Vertex[],
  v: Vertex,
): { a: Vertex; b: Vertex; centre: { x: number; y: number } } {
  const i = vertices.indexOf(v);
  const prev = item(vertices, (i + vertices.length - 1) % vertices.length);
  const next = item(vertices, (i + 1) % vertices.length);
  const d1 = unit(prev.x - v.x, prev.y - v.y);
  const d2 = unit(next.x - v.x, next.y - v.y);
  const angle = Math.acos(d1.x * d2.x + d1.y * d2.y);
  const t = v.r / Math.tan(angle / 2);
  const bisector = unit(d1.x + d2.x, d1.y + d2.y);
  const toCentre = v.r / Math.sin(angle / 2);
  return {
    a: { x: v.x + d1.x * t, y: v.y + d1.y * t, r: 0 },
    b: { x: v.x + d2.x * t, y: v.y + d2.y * t, r: 0 },
    centre: { x: v.x + bisector.x * toCentre, y: v.y + bisector.y * toCentre },
  };
}

function item<T>(list: T[], index: number): T {
  const value = list[index];
  if (value === undefined) throw new Error(`no item at ${String(index)}`);
  return value;
}

function unit(x: number, y: number): { x: number; y: number } {
  const l = Math.hypot(x, y);
  return { x: x / l, y: y / l };
}

/** Path data for a convex polygon with rounded corners, clockwise on screen. */
function path(vertices: Vertex[], scale: number, dx: number, dy: number): string {
  const n = (value: number): string => String(Math.round(value * 1000) / 1000);
  const p = (x: number, y: number): string => `${n(x * scale + dx)},${n(y * scale + dy)}`;
  const parts: string[] = [];
  vertices.forEach((v, i) => {
    const { a, b } = corner(vertices, v);
    parts.push(`${i === 0 ? 'M' : 'L'}${p(a.x, a.y)}`);
    parts.push(`A${n(v.r * scale)},${n(v.r * scale)} 0 0,1 ${p(b.x, b.y)}`);
  });
  return parts.join(' ') + ' Z';
}

const all = shapes();
const { left, right } = extent(all);
// Centre the mark optically, not by its bounding box: the heavy bar sits left and the
// pointed tile right, so a box-centred mark looks pushed left, worst inside a circle
// mask. Centring the smallest circle around the mark overshoots the other way (the
// tile nearly touches the edge), so the mark sits halfway between the two centres.
const boxShift = 500 - (left + right) / 2;
let circleShift = boxShift;
for (let dx = -100; dx <= 100; dx += 0.5) {
  if (reach(all, boxShift + dx) < reach(all, circleShift)) circleShift = boxShift + dx;
}
const shiftX = (boxShift + circleShift) / 2;

interface Placement {
  size: number; // viewport size
  scale: number; // viewport units per design unit
}

function place(size: number, scale: number): Placement {
  return { size, scale };
}

function paths(at: Placement): { d: string; accent: boolean }[] {
  const offset = at.size / 2 - 500 * at.scale;
  return all.map((s) => ({
    accent: s.accent,
    d: path(
      s.vertices.map((v) => ({ ...v, x: v.x + shiftX })),
      at.scale,
      offset,
      offset,
    ),
  }));
}

function svgMark(at: Placement, colours: { mark: string; accent: string }): string {
  return paths(at)
    .map((p) => `  <path fill="${p.accent ? colours.accent : colours.mark}" d="${p.d}"/>`)
    .join('\n');
}

const tile = place(1000, 1);
const tileRadius1000 = 215;

const masterSvg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1000 1000">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="${palette.tileTop}"/>
      <stop offset="1" stop-color="${palette.tileBottom}"/>
    </linearGradient>
  </defs>
  <rect width="1000" height="1000" rx="${String(tileRadius1000)}" fill="url(#bg)"/>
${svgMark(tile, palette)}
</svg>
`;

const markSvg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1000 1000">
${svgMark(tile, { mark: palette.tileTop, accent: palette.accent })}
</svg>
`;

// Android adaptive icon: 108 dp canvas, everything drawn must stay inside the
// 66 dp safe circle (radius 33). Keep a 3 dp margin so it breathes in a circle mask.
const adaptive = place(108, 30 / reach(all, shiftX));
// Notification icon: 24 dp, the mark inside a 22 dp circle.
const notification = place(24, 11 / reach(all, shiftX));

function vector(at: Placement, body: string, extraNs = ''): string {
  return `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by brand/generate.ts. Do not edit by hand. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"${extraNs}
    android:width="${String(at.size)}dp"
    android:height="${String(at.size)}dp"
    android:viewportWidth="${String(at.size)}"
    android:viewportHeight="${String(at.size)}">
${body}</vector>
`;
}

function vectorPaths(at: Placement, colour: (accent: boolean) => string): string {
  return paths(at)
    .map(
      (p) => `    <path
        android:fillColor="${colour(p.accent)}"
        android:pathData="${p.d}" />
`,
    )
    .join('');
}

const argb = (hex: string): string => `#FF${hex.slice(1).toUpperCase()}`;

const background = vector(
  place(108, 1),
  `    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="54"
                android:startY="0"
                android:endX="54"
                android:endY="108"
                android:startColor="${argb(palette.tileTop)}"
                android:endColor="${argb(palette.tileBottom)}" />
        </aapt:attr>
    </path>
`,
  '\n    xmlns:aapt="http://schemas.android.com/aapt"',
);

const foreground = vector(
  adaptive,
  vectorPaths(adaptive, (a) => argb(a ? palette.accent : palette.mark)),
);
const monochrome = vector(
  adaptive,
  vectorPaths(adaptive, () => '#FFFFFFFF'),
);
const notify = vector(
  notification,
  vectorPaths(notification, () => '#FFFFFFFF'),
);

const adaptiveIcon = `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by brand/generate.ts. Do not edit by hand. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
`;

const colours = `<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by brand/generate.ts. Do not edit by hand. -->
<resources>
    <color name="brand_tile_top">${argb(palette.tileTop)}</color>
    <color name="brand_tile_bottom">${argb(palette.tileBottom)}</color>
</resources>
`;

const res = join(root, 'launcher-android/app/src/main/res');
const outputs: Record<string, string> = {
  [join(root, 'brand/kipkit-icon.svg')]: masterSvg,
  [join(root, 'brand/kipkit-mark.svg')]: markSvg,
  [join(res, 'drawable/ic_launcher_background.xml')]: background,
  [join(res, 'drawable/ic_launcher_foreground.xml')]: foreground,
  [join(res, 'drawable/ic_launcher_monochrome.xml')]: monochrome,
  [join(res, 'drawable/ic_notification.xml')]: notify,
  [join(res, 'mipmap-anydpi-v26/ic_launcher.xml')]: adaptiveIcon,
  [join(res, 'values/brand_colors.xml')]: colours,
};

for (const [file, content] of Object.entries(outputs)) {
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, content);
}
process.stdout.write(`wrote ${String(Object.keys(outputs).length)} files
`);
