// The person's own cards: a fan that rearranges itself. Tap a card, or slide it to the table, to play it.
import { cardEl } from './pieces.js';

const DRAG_PX = 10;
const THROW_PX = 45;
const hand = document.getElementById('hand');
const cards = new Map();
let held = null;

const order = (c) => (c.color ?? 9) * 100 + (c.kind === 'num' ? c.value : 20 + c.kind.length);

export const handRect = () => hand.getBoundingClientRect();
export const cardRect = (id) => cards.get(id)?.el.getBoundingClientRect() ?? handRect();

/** Cards keep their element from one state to the next, so a finger on one never loses it. */
export function renderHand(list, { fits, dull, chosen }) {
  const now = new Set(list.map((c) => c.id));
  for (const [id, { el }] of cards) {
    if (now.has(id)) continue;
    el.remove();
    cards.delete(id);
  }
  for (const card of list) {
    if (cards.has(card.id)) continue;
    const el = cardEl(card, 'button');
    el.dataset.card = String(card.id);
    cards.set(card.id, { card, el });
    hand.append(el);
  }
  for (const [id, { el }] of cards) {
    el.classList.remove('gone');
    el.classList.toggle('fits', fits.includes(id));
    el.classList.toggle('dull', dull && !fits.includes(id));
    el.classList.toggle('chosen', id === chosen);
  }
  layOut();
}

export function hideCard(id) {
  cards.get(id)?.el.classList.add('gone');
}

export function chooseCard(id) {
  for (const [other, { el }] of cards) el.classList.toggle('chosen', other === id);
}

export function wobble(id) {
  cards.get(id)?.el.animate(
    [0, -6, 6, -4, 0].map((x) => ({ translate: `${x}px` })),
    { duration: 240 },
  );
}

function layOut() {
  const all = [...cards.values()].sort(
    (a, b) => order(a.card) - order(b.card) || a.card.id - b.card.id,
  );
  hand.classList.remove('crowded');
  const width = hand.clientWidth;
  if (all.length === 0) return;
  let w = all[0].el.offsetWidth;
  let perRow = Math.max(1, Math.floor((width - w) / (w * 0.4)) + 1);
  if (all.length > perRow) {
    hand.classList.add('crowded');
    w = all[0].el.offsetWidth;
    perRow = Math.max(1, Math.floor((width - w) / (w * 0.36)) + 1);
  }
  const rows = Math.max(1, Math.ceil(all.length / perRow));
  const inRow = Math.ceil(all.length / rows);
  hand.style.setProperty('--rows', String(rows));
  all.forEach(({ el }, i) => {
    const row = Math.floor(i / inRow);
    const count = Math.min(inRow, all.length - row * inRow);
    const off = (i % inRow) - (count - 1) / 2;
    const step = Math.min(w * 0.92, count > 1 ? (width - w) / (count - 1) : 0);
    el.style.setProperty('--x', `${off * step}px`);
    el.style.setProperty('--row', String(row));
    el.style.setProperty('--dip', `${rows === 1 ? off * off * 1.1 : 0}px`);
    el.style.setProperty('--rot', `${rows === 1 ? off * 1.6 : 0}deg`);
    el.style.zIndex = String(i);
  });
}

function letGo() {
  if (!held) return;
  held.el.classList.remove('held');
  held.el.style.removeProperty('--drag');
  held = null;
}

export function listenToHand(onPlay) {
  hand.addEventListener('pointerdown', (event) => {
    const el = event.target.closest('.card');
    if (!el || held) return;
    held = {
      el,
      id: Number(el.dataset.card),
      x: event.clientX,
      y: event.clientY,
      pointer: event.pointerId,
    };
    el.classList.add('held');
    hand.setPointerCapture(event.pointerId);
  });
  hand.addEventListener('pointermove', (event) => {
    if (held?.pointer !== event.pointerId) return;
    const [dx, dy] = [event.clientX - held.x, event.clientY - held.y];
    if (Math.hypot(dx, dy) > DRAG_PX) held.el.style.setProperty('--drag', `${dx}px, ${dy}px`);
  });
  hand.addEventListener('pointerup', (event) => {
    if (held?.pointer !== event.pointerId) return;
    const { id } = held;
    const [dx, dy] = [event.clientX - held.x, event.clientY - held.y];
    const plays = Math.hypot(dx, dy) <= DRAG_PX || dy < -THROW_PX;
    if (plays) onPlay(id);
    letGo();
  });
  hand.addEventListener('pointercancel', letGo);
  // keyboard and screen readers: a click with no pointer behind it
  hand.addEventListener('click', (event) => {
    const el = event.target.closest('.card');
    if (el && event.detail === 0) onPlay(Number(el.dataset.card));
  });
  addEventListener('resize', layOut);
}
