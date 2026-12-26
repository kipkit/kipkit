// The table during a round: who sits where, what happens on it, and what the person taps.
import { buzz, calm, floatEmoji, fly, shake, shout, sound, wait } from './fx.js';
import {
  cardRect,
  chooseCard,
  handRect,
  hideCard,
  listenToHand,
  renderHand,
  wobble,
} from './hand.js';
import { COLOURS, avatar, cardBack, cardEl, element, icon, shape } from './pieces.js';
import { REACTIONS } from './table.js';
import { cardName, t } from './text.js';

const $ = (id) => document.getElementById(id);
/** Places round the table, clockwise from the left of the person: [x, y] in % upright, then lying down. */
const PLACES = {
  1: [[50, 15, 50, 20]],
  2: [
    [22, 16, 22, 26],
    [78, 16, 78, 26],
  ],
  3: [
    [15, 40, 12, 52],
    [50, 14, 50, 19],
    [85, 40, 88, 52],
  ],
  4: [
    [15, 46, 11, 62],
    [27, 14, 30, 20],
    [73, 14, 70, 20],
    [85, 46, 89, 62],
  ],
  5: [
    [14, 49, 10, 66],
    [17, 18, 22, 20],
    [50, 13, 50, 19],
    [83, 18, 78, 20],
    [86, 49, 90, 66],
  ],
};
/** A tap while cards are still moving counts, if it is this recent when they stop. */
const TAP_KEPT_MS = 1500;
const ANSWER_MS = 3000;

let view = null;
let actions = null; // { send, toast, isBusy }
let seats = new Map();
let seated = '';
let pile = [];
let choosing = null;
let thrown = null;
let sentAt = 0;
let tapped = null;
let reactedAt = 0;
let callTarget = null; // who forgot to call their last card; null: the button calls the person's own

export function resetBoard() {
  view = null;
  pile = [];
  seated = '';
  thrown = null;
  tapped = null;
  sentAt = 0;
  closePicker();
}

const seatRect = (p) =>
  p === view?.game?.me
    ? handRect()
    : (seats.get(p)?.el.querySelector('.avatar') ?? $('pile')).getBoundingClientRect();

function sitDown(game) {
  const key = `${game.me}:${game.players.map((p) => p.id).join()}`;
  if (key === seated) return;
  seated = key;
  const n = game.players.length;
  const others = game.players.map((_, k) => (Math.max(game.me, 0) + (game.me < 0 ? 0 : 1) + k) % n);
  if (game.me >= 0) others.pop();
  // somebody watching a full table: the last player sits next to the first
  const places = [...PLACES[Math.min(5, others.length)], [50, 40, 50, 50]];
  seats = new Map(others.map((p, i) => [p, newSeat(game.players[p], p, places[i])]));
  $('seats-ring').replaceChildren(...[...seats.values()].map((seat) => seat.el));
}

function newSeat(player, p, [x, y, wideX, wideY]) {
  const el = element('div', 'seat');
  el.dataset.p = String(p);
  for (const [name, value] of Object.entries({ x, y, 'wide-x': wideX, 'wide-y': wideY })) {
    el.style.setProperty(`--${name}`, `${value}%`);
  }
  const head = element('div', 'head');
  const ring = element('span', 'ring');
  head.append(ring, avatar(player.id));
  const fan = element('div', 'mini-fan');
  const count = element('b', 'count');
  const said = element('span', 'said');
  const cards = element('div', 'mini');
  cards.append(fan, count);
  el.append(head, cards, element('span', 'who', player.name), said);
  return { el, head, ring, fan, count, said, shown: 0 };
}

function setCount(seat, n) {
  seat.shown = Math.max(0, n);
  seat.count.textContent = String(seat.shown);
  const backs = Math.min(seat.shown, 9);
  while (seat.fan.childElementCount > backs) seat.fan.lastChild.remove();
  while (seat.fan.childElementCount < backs) seat.fan.append(element('i'));
}

function bump(p, by) {
  const seat = seats.get(p);
  if (seat) setCount(seat, seat.shown + by);
}

function feel(p, mood) {
  const face = seats.get(p)?.head;
  if (!face) return;
  face.dataset.mood = mood;
  setTimeout(() => face.dataset.mood === mood && delete face.dataset.mood, 1800);
  if (calm()) return;
  const moves = { sad: [0, -7, 7, -5, 5, 0], glad: [0, 0, 0] }[mood];
  face.animate(
    moves.map((x, i) => ({
      transform: `translate(${x}px, ${mood === 'glad' && i === 1 ? -14 : 0}px)`,
    })),
    { duration: 420 },
  );
}

/** A simple sign over a player: what just happened to them. */
function mark(p, sign) {
  const box = seatRect(p);
  const el = element('div', 'sign');
  el.append(sign);
  el.style.left = `${box.left + box.width / 2}px`;
  el.style.top = `${p === view?.game?.me ? box.top : box.top + box.height / 2}px`;
  $('fx').append(el);
  setTimeout(() => el.remove(), 1200);
}

/** Shows what happened, before `render` draws the result. */
export async function showEvents({ view: next, events }) {
  if (document.hidden) return;
  view ??= next;
  for (const event of events) {
    const { game } = next;
    const name = game.players[event.p].name;
    const mine = event.p === game.me;
    if (event.e === 'start') await deal(next);
    else if (event.e === 'play') await showPlay(event, game, mine, name);
    else if (event.e === 'draw') await showDraw(event, mine, name);
    else if (event.e === 'call') {
      feel(event.p, 'glad');
      shout(t.call, { size: 0.55, near: seatRect(event.p) });
      sound('call');
    } else if (event.e === 'caught') {
      feel(event.p, 'sad');
      shout(t.caught, { sub: name });
      sound('caught');
      if (mine) buzz([60, 40, 120]);
      await wait(calm() ? 0 : 500);
    } else if (event.e === 'react') {
      floatEmoji(REACTIONS[event.r], mine ? $('react').getBoundingClientRect() : seatRect(event.p));
    } else if (event.e === 'win') {
      feel(event.p, 'glad');
      await actions.onWin(event, mine, name);
    }
  }
}

async function deal(next) {
  resetBoard();
  const { game } = next;
  const players = game.players.map((p) => ({ ...p, count: 0 }));
  render({ view: { ...next, game: { ...game, players, hand: [], playable: [], turn: -1 } } });
  if (calm()) return;
  const from = $('deck').getBoundingClientRect();
  const flights = [];
  for (let i = 0; i < 7 * players.length; i++) {
    const p = i % players.length;
    const flight = fly(cardBack(), from, seatRect(p), { ms: 280, scale: 0.8 });
    flights.push(flight.then(() => bump(p, 1)));
    if (i % 2 === 0) sound('draw');
    await wait(Math.min(45, 900 / (7 * players.length)));
  }
  await Promise.all(flights);
}

const newTilt = () => Math.round(Math.random() * 26 - 13);

function throwToPile(card, from, options) {
  return fly(cardEl(card), from, $('pile').getBoundingClientRect(), options);
}

async function showPlay(event, game, mine, name) {
  const { card } = event;
  $('log').textContent = t.logPlay(name, cardName(card));
  let tilt = newTilt();
  if (mine && thrown?.id === card.id) {
    ({ tilt } = thrown);
    await thrown.landed;
  } else {
    const from = mine ? cardRect(card.id) : seatRect(event.p);
    if (mine) hideCard(card.id);
    bump(event.p, -1);
    await throwToPile(card, from, {
      ms: mine ? 260 : 400,
      spin: tilt,
      scale: 0.7,
      faceDown: !mine,
    });
  }
  if (pile.at(-1)?.card.id !== card.id) pile = [...pile.slice(-4), { card, tilt }];
  renderPile();
  $('pile').animate([{ transform: 'scale(1.12)' }, { transform: 'none' }], 160);
  sound('land');
  paintColour(event.color);
  await showEffect(event, game);
}

async function showEffect(event, game) {
  const { card } = event;
  const victim = event.skipped === null ? '' : game.players[event.skipped].name;
  if (event.stack > 0) {
    shout(t.draws(event.stack), { size: 0.9 + event.stack / 8 });
    sound('stack', event.stack);
    shake(event.stack);
    buzz(20 * event.stack);
    showStack(event.stack);
    await wait(380);
  } else if (card.kind === 'wild4') {
    shout(t.draws(4), { sub: victim, size: 1.5 });
    sound('slam');
    shake(8);
    buzz(120);
    await wait(380);
  } else if (event.reversed) {
    shout(t.reverse, { sub: victim, size: 0.8 });
    sound('reverse');
    $('dir').classList.toggle('back', game.dir < 0);
    await wait(240);
  } else if (event.skipped !== null) {
    feel(event.skipped, 'sad');
    mark(event.skipped, icon('skip'));
    shout(t.skip, { sub: victim, size: 0.8 });
    sound('skip');
    await wait(240);
  } else if (card.kind === 'wild') sound('wild');
}

async function showDraw(event, mine, name) {
  $('log').textContent = t.logDraw(name, event.n);
  const from = $('deck').getBoundingClientRect();
  if (event.why !== 'turn') feel(event.p, 'sad');
  mark(event.p, t.draws(event.n));
  if (event.why === 'stack') {
    shout(t.draws(event.n), { sub: name, size: 1 + event.n / 8 });
    sound('slam');
    if (mine) {
      shake(event.n);
      buzz([80, 40, 80]);
    }
    showStack(0);
  }
  const flights = [];
  for (let i = 0; i < event.n; i++) {
    const el = event.cards ? cardEl(event.cards[i]) : cardBack();
    const options = { ms: mine ? 520 : 400, faceDown: Boolean(event.cards) };
    flights.push(fly(el, from, seatRect(event.p), options).then(() => bump(event.p, 1)));
    if (!calm()) $('deck').animate([{ translate: '0 7px' }, { translate: '0 0' }], 160);
    sound('draw');
    if (!calm()) await wait(Math.min(90, 700 / event.n));
  }
  await Promise.all(flights);
}

function renderPile() {
  $('pile').replaceChildren(
    ...pile.map(({ card, tilt }) => {
      const el = cardEl(card);
      el.style.transform = `rotate(${tilt}deg)`;
      return el;
    }),
  );
}

function paintColour(colour) {
  const board = $('board');
  if (board.dataset.colour === String(colour)) return;
  board.dataset.colour = String(colour);
  board.style.setProperty('--now', COLOURS[colour]);
  $('colour').replaceChildren(shape(colour), element('b', '', t.colours[colour]));
  if (!calm()) $('colour').animate([{ transform: 'scale(1.5)' }, { transform: 'none' }], 300);
}

function showStack(n) {
  $('stack').hidden = n === 0;
  $('stack').textContent = t.draws(n);
}

export function render(state) {
  const before = view?.game;
  view = state.view;
  const { game } = view;
  thrown = null;
  sentAt = 0;
  sitDown(game);
  paintColour(game.color);
  if (pile.at(-1)?.card.id !== game.top.id) pile = [{ card: game.top, tilt: -4 }];
  renderPile();
  $('dir').classList.toggle('back', game.dir < 0);
  showStack(game.stack);
  for (const [p, seat] of seats) renderSeat(seat, game.players[p], game, p);

  const myTurn = game.turn === game.me;
  if (myTurn && before?.turn !== game.me) {
    sound('turn');
    buzz(30);
  }
  $('table').classList.toggle('my-turn', myTurn);
  $('status').textContent = statusText(game, myTurn);
  $('deck').classList.toggle('hint', myTurn && game.playable.length === 0 && game.stack === 0);
  $('keep').hidden = !(myTurn && game.drawn !== null);
  $('time').hidden = !(myTurn && game.left !== null);
  if (!$('time').hidden) runDown($('time').firstElementChild, game, 'scaleX');
  renderCall(game, myTurn);
  $('react').hidden = game.me < 0;
  if (choosing !== null && !(myTurn && game.playable.includes(choosing))) closePicker();
  renderHand(game.hand, { fits: game.playable, dull: myTurn, chosen: choosing });
}

function renderSeat(seat, player, game, p) {
  const isTurn = game.turn === p;
  setCount(seat, player.count);
  seat.el.classList.toggle('turn', isTurn);
  seat.el.classList.toggle('away', player.away);
  seat.el.classList.toggle('exposed', player.exposed);
  seat.said.hidden = !(player.count === 1 && player.called);
  seat.said.textContent = t.call;
  seat.ring.getAnimations().forEach((a) => a.cancel());
  if (isTurn && game.left !== null) runDown(seat.ring, game, 'ring');
}

function runDown(el, game, kind) {
  const share = game.left / game.turnMs;
  const frames =
    kind === 'ring'
      ? [{ '--left': `${share * 360}deg` }, { '--left': '0deg' }]
      : [{ transform: `scaleX(${share})` }, { transform: 'scaleX(0)' }];
  el.getAnimations().forEach((a) => a.cancel());
  el.animate(frames, { duration: game.left, fill: 'forwards' });
}

function renderCall(game, myTurn) {
  const me = game.players[game.me];
  const forgot = game.players.findIndex((p) => p.exposed);
  const isAbout = me?.count === 2 && !me.called && myTurn && game.playable.length > 0;
  const target = me && forgot >= 0 && forgot !== game.me ? forgot : null;
  const isNow = me && (forgot >= 0 || isAbout);
  const button = $('call');
  if (target !== null && callTarget === null) sound('alarm');
  callTarget = target;
  button.hidden = !me;
  button.disabled = !isNow;
  button.classList.toggle('catching', target !== null);
  button.textContent = target === null ? t.call : t.catchName(game.players[target].name);
}

function statusText(game, myTurn) {
  if (game.me < 0) return t.watching;
  if (game.turn < 0) return '';
  if (!myTurn) return t.turnOf(game.players[game.turn].name);
  if (game.stack > 0) {
    return game.playable.length > 0 ? t.canStack(game.stack) : t.mustTake(game.stack);
  }
  if (game.drawn !== null) return t.drawn;
  return game.playable.length > 0 ? t.yourTurn : t.noCard;
}

const isWaiting = () => Date.now() - sentAt < ANSWER_MS;

function send(action) {
  sentAt = Date.now();
  actions.send(action);
}

function refuse(id, reason) {
  sound('no');
  wobble(id);
  actions.toast(reason);
}

function playCard(id) {
  if (actions.isBusy()) {
    tapped = { at: Date.now(), again: () => view.game.playable.includes(id) && playCard(id) };
    return;
  }
  const { game } = view;
  if (isWaiting()) return;
  if (game.turn !== game.me) return refuse(id, t.notYet);
  if (!game.playable.includes(id)) {
    if (game.stack > 0) return refuse(id, t.onlyTwo);
    return refuse(id, game.drawn === null ? t.noFit : t.playIt);
  }
  const card = game.hand.find((c) => c.id === id);
  if (card.color === null) openPicker(id);
  else throwCard(card);
}

/** The card leaves the hand at once, without waiting for the server; `render` brings it back if it was refused. */
function throwCard(card, colour) {
  closePicker();
  const tilt = newTilt();
  const landed = throwToPile(card, cardRect(card.id), { ms: 260, spin: tilt });
  thrown = { id: card.id, tilt, landed };
  renderHand(view.game.hand, { fits: [], dull: false, chosen: null });
  hideCard(card.id);
  send({ type: 'play', card: card.id, color: colour });
}

function drawCard() {
  if (actions.isBusy()) {
    tapped = { at: Date.now(), again: () => view.game.playable.length === 0 && drawCard() };
    return;
  }
  const { game } = view;
  if (isWaiting() || game.drawn !== null) return;
  if (game.turn === game.me) send({ type: 'draw' });
  else actions.toast(t.notYet);
}

/** The cards stopped moving: does what was tapped meanwhile. */
export function settle() {
  const last = tapped;
  tapped = null;
  if (last && view?.game?.turn === view?.game?.me && Date.now() - last.at < TAP_KEPT_MS)
    last.again();
}

function openPicker(id) {
  choosing = id;
  chooseCard(id);
  $('picker').hidden = false;
}

export function closePicker() {
  choosing = null;
  chooseCard(null);
  $('picker').hidden = true;
}

function toggleReactions(open) {
  $('reactions').hidden = !open;
  $('react').setAttribute('aria-expanded', String(open));
}

function react(r) {
  toggleReactions(false);
  if (Date.now() - reactedAt < 1000) return;
  reactedAt = Date.now();
  actions.send({ type: 'react', r });
}

export function setUpBoard(callbacks) {
  actions = callbacks;
  listenToHand(playCard);
  $('deck').addEventListener('click', drawCard);
  $('keep').addEventListener('click', () => send({ type: 'pass' }));
  $('call').addEventListener('click', () =>
    actions.send(callTarget === null ? { type: 'call' } : { type: 'catch', p: callTarget }),
  );
  $('picker-cancel').addEventListener('click', closePicker);
  $('swatches').append(
    ...COLOURS.map((tint, colour) => {
      const b = element('button', 'swatch');
      b.style.background = tint;
      b.classList.toggle('light', colour === 1);
      b.append(shape(colour, 'currentColor'), element('span'));
      b.addEventListener('click', () => {
        const card = view.game.hand.find((c) => c.id === choosing);
        if (card) throwCard(card, colour);
      });
      return b;
    }),
  );
  $('react').addEventListener('click', () => toggleReactions($('reactions').hidden));
  $('reactions').append(
    ...REACTIONS.map((emoji, r) => {
      const b = element('button', 'icon-btn', emoji);
      b.addEventListener('click', () => react(r));
      return b;
    }),
  );
}

/** The texts that do not change during a round. */
export function translateBoard() {
  $('deck').setAttribute('aria-label', t.deck);
  $('react').setAttribute('aria-label', t.react);
  document.querySelectorAll('.swatch span').forEach((el, i) => (el.textContent = t.colours[i]));
}
