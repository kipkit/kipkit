// Cards and faces, drawn as SVG.
import { cardName } from './text.js';

/** Far apart in hue and in lightness, and each with its own shape, so nobody has to tell them by colour alone. */
export const COLOURS = ['#c4122a', '#ffd21f', '#10a37f', '#1c6fe8'];
const INK = '#1d1a26';
const SHAPES = [
  '<path d="M50 3 93 50 50 97 7 50Z"/>',
  '<path d="m50 4 14 30 33 4-24 23 6 33-29-16-29 16 6-33L3 38l33-4Z"/>',
  '<path d="M50 8 95 88H5Z"/>',
  '<circle cx="50" cy="50" r="43"/>',
];
const ICONS = {
  skip: '<circle cx="50" cy="50" r="32"/><path d="M28 72 72 28"/>',
  rev: '<path d="M20 38h52M56 20l18 18-18 18M80 64H28M44 46 26 64l18 18"/>',
  back: '<path d="M62 22 34 50l28 28"/>',
  sound: '<path d="M20 40v20h14l20 16V24L34 40ZM68 36c8 8 8 20 0 28M80 26c14 14 14 34 0 48"/>',
  mute: '<path d="M20 40v20h14l20 16V24L34 40ZM68 40l20 20M88 40 68 60"/>',
};

const eye = (x, y) =>
  `<g class="eye"><ellipse cx="${x}" cy="${y}" rx="6" ry="8" fill="${INK}"/><circle cx="${x + 2}" cy="${y - 3}" r="2.2" fill="#fff"/></g>`;
const mouth = (y) =>
  `<g fill="none" stroke="${INK}" stroke-width="4" stroke-linecap="round"><path class="calm" d="M42 ${y}q8 7 16 0"/><path class="sad" d="M41 ${y + 5}q9-9 18 0"/></g><path class="glad" d="M37 ${y - 2}h26q-3 16-13 16t-13-16Z" fill="${INK}"/>`;
const FACES = [
  [
    '#7bd3c6',
    `<path d="M20 52 22 14l24 18h8l24-18 2 38q0 36-30 36T20 52Z" fill="#6b6f8a"/><path d="M35 60q15-12 30 0 2 24-15 24T35 60Z" fill="#fff"/>${eye(36, 50)}${eye(64, 50)}<path d="m45 60 5 5 5-5Z" fill="#f28ba0"/>${mouth(69)}`,
  ],
  [
    '#ffd9a0',
    `<circle cx="31" cy="30" r="15" fill="#54b06a"/><circle cx="69" cy="30" r="15" fill="#54b06a"/><ellipse cx="50" cy="58" rx="37" ry="31" fill="#54b06a"/><circle cx="31" cy="30" r="10" fill="#fff"/><circle cx="69" cy="30" r="10" fill="#fff"/>${eye(32, 31)}${eye(68, 31)}<circle cx="26" cy="62" r="5" fill="#f4a3a3"/><circle cx="74" cy="62" r="5" fill="#f4a3a3"/>${mouth(62)}`,
  ],
  [
    '#ffb3c1',
    `<circle cx="24" cy="26" r="13" fill="${INK}"/><circle cx="76" cy="26" r="13" fill="${INK}"/><circle cx="50" cy="54" r="35" fill="#fff"/><ellipse cx="35" cy="50" rx="11" ry="13" fill="#4a4660" transform="rotate(20 35 50)"/><ellipse cx="65" cy="50" rx="11" ry="13" fill="#4a4660" transform="rotate(-20 65 50)"/><circle cx="36" cy="50" r="6" fill="#fff"/><circle cx="64" cy="50" r="6" fill="#fff"/>${eye(36, 50)}${eye(64, 50)}<ellipse cx="50" cy="63" rx="5" ry="3.5" fill="${INK}"/>${mouth(71)}`,
  ],
  [
    '#bfe3ff',
    `<path d="M16 16 42 30h16L84 16l-3 40q-6 32-31 32T19 56Z" fill="#ef7f36"/><path d="M19 58q15 0 31 14 16-14 31-14-6 30-31 30T19 58Z" fill="#fff"/>${eye(35, 50)}${eye(65, 50)}<ellipse cx="50" cy="66" rx="6" ry="4.5" fill="${INK}"/>${mouth(75)}`,
  ],
  [
    '#d9c8ff',
    `<circle cx="25" cy="28" r="13" fill="#9a623c"/><circle cx="75" cy="28" r="13" fill="#9a623c"/><circle cx="25" cy="28" r="6" fill="#e0ab82"/><circle cx="75" cy="28" r="6" fill="#e0ab82"/><circle cx="50" cy="54" r="35" fill="#9a623c"/><ellipse cx="50" cy="67" rx="18" ry="15" fill="#e8c09c"/>${eye(35, 49)}${eye(65, 49)}<ellipse cx="50" cy="60" rx="6" ry="4.5" fill="${INK}"/>${mouth(69)}`,
  ],
  [
    '#a5e8c0',
    `<path d="M42 22q2-14 8-14 0 8 6 4 4 6-2 12Z" fill="#f29f05"/><circle cx="50" cy="54" r="35" fill="#ffd84d"/>${eye(34, 48)}${eye(66, 48)}<path d="m38 58 12-6 12 6-12 9Z" fill="#f27f1b"/><circle cx="24" cy="60" r="5" fill="#ffae7a"/><circle cx="76" cy="60" r="5" fill="#ffae7a"/>${mouth(74)}`,
  ],
  [
    '#ffe28a',
    `<path d="M18 50q0-36 32-36t32 36v30q-5 10-11 0-5-8-10 0-5 10-11 0-5-10-11 0-5 8-10 0-6 10-11 0Z" fill="#c86bd8"/>${eye(36, 46)}${eye(64, 46)}<circle cx="26" cy="57" r="5" fill="#f0a6e8"/><circle cx="74" cy="57" r="5" fill="#f0a6e8"/>${mouth(57)}`,
  ],
];

function svg(inner, className) {
  const el = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  el.setAttribute('viewBox', '0 0 100 100');
  el.setAttribute('aria-hidden', 'true');
  el.setAttribute('class', className);
  el.innerHTML = inner; // only the constants above
  return el;
}

export function element(tag, className, text) {
  const el = document.createElement(tag);
  if (className) el.className = className;
  if (text !== undefined) el.textContent = text;
  if (tag === 'button') el.type = 'button';
  return el;
}

export const icon = (name) => svg(ICONS[name], 'line');

export function shape(colour, tint = COLOURS[colour]) {
  const el = svg(SHAPES[colour], 'shape');
  el.style.fill = tint;
  return el;
}

/** The same player always has the same face. */
export function avatar(id) {
  const [background, face] = FACES[(id - 1) % FACES.length];
  const el = svg(face, 'avatar');
  el.style.background = background;
  return el;
}

function cardMark(card, className) {
  if (ICONS[card.kind]) return svg(ICONS[card.kind], `${className} line`);
  const text = { draw2: '+2', wild4: '+4', wild: '' }[card.kind] ?? String(card.value);
  return element('span', className, text);
}

export function cardEl(card, tag = 'div') {
  const el = element(tag, 'card');
  const corner = element('span', 'corner');
  corner.append(cardMark(card, 'mark'));
  if (card.color === null) {
    el.classList.add('wild');
    const four = element('span', 'four');
    four.append(...COLOURS.map((_, colour) => shape(colour)));
    el.append(four);
  } else {
    el.style.setProperty('--card', COLOURS[card.color]);
    el.classList.toggle('light', card.color === 1);
    el.append(shape(card.color, ''));
    corner.append(shape(card.color, 'currentColor'));
  }
  el.append(corner, cardMark(card, 'face'));
  el.setAttribute('aria-label', cardName(card));
  return el;
}

export const cardBack = () => element('div', 'card back');
