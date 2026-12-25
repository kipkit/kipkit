import { host } from './kipkit-sdk/index.js';
import {
  MAX_PLAYERS,
  bestColor,
  MIN_PLAYERS,
  botChoice,
  callLast,
  canPlay,
  drawTurn,
  handPoints,
  isValidGame,
  isWild,
  newGame,
  pass,
  play,
} from './logic.js';

const TEXT = {
  en: {
    menu: 'Menu',
    rules:
      'Match the colour, number or symbol of the top card. Wilds go on anything. +2 piles on +2, +4 on anything in a pile, and +2 on +4 only in the colour asked for; whoever cannot add takes the whole pile. Tap “Last card!” before playing your second-to-last card, or you draw 2. Several people can play on one phone: it asks you to pass it on.',
    players: 'Players',
    addPlayer: 'Add player',
    human: 'Person',
    bot: 'Bot',
    remove: 'Remove',
    needHuman: 'At least one player must be a person.',
    newGame: 'New game',
    tapAgain: 'Tap again to abandon this game',
    noPeeking: 'Everyone else looks away.',
    passTo: (n) => `Pass the phone to ${n}`,
    reveal: (n) => `I am ${n}: show my cards`,
    callLast: 'Last card!',
    called: 'Called!',
    keep: 'Keep it',
    pickColor: 'Choose a colour',
    again: 'Play again',
    defaultHuman: (i) => `Player ${i}`,
    bots: ['Ada', 'Bruno', 'Cleo', 'Dario', 'Eva', 'Fito'],
    yourTurn: (n) => `${n}, your turn. Play a card or draw.`,
    stackTurn: (n, k) => `${n}: add a +2 or +4, or tap the deck to take ${k}.`,
    drewPlayable: 'You drew a card you can play. Play it or keep it.',
    drewNone: 'You drew a card. Next player.',
    thinking: (n) => `${n} is thinking…`,
    played: (n, c) => `${n} played ${c}.`,
    drew: (n) => `${n} drew a card.`,
    took: (n, k) => `${n} takes ${k} cards and misses the turn.`,
    piled: (k) => `The pile is at +${k}.`,
    skipped: (n) => `${n} misses a turn.`,
    reversed: 'Direction reversed.',
    penalty: (n) => `${n} forgot to call “Last card!” and draws 2.`,
    lastCall: (n) => `${n}: “Last card!”`,
    chose: (c) => `Colour is now ${c}.`,
    wins: (n) => `${n} wins!`,
    points: (p) => `Cards left in the other hands: ${p} points.`,
    stats: (w, p) => (p ? `People won ${w} of ${p} games.` : 'No games played yet.'),
    colors: ['orange', 'teal', 'violet', 'rose'],
    kinds: { skip: 'Skip', rev: 'Reverse', draw2: '+2', wild: 'Wild', wild4: 'Wild +4' },
  },
  es: {
    menu: 'Menú',
    rules:
      'Echa una carta del mismo color, número o símbolo que la de arriba. Los comodines van sobre cualquiera. Un +2 se apila sobre otro +2, un +4 sobre cualquier montón, y un +2 sobre un +4 solo si es del color pedido; quien no pueda apilar roba todo el montón. Pulsa «¡Última!» antes de echar tu penúltima carta o robarás 2. Varias personas pueden jugar con un solo móvil: te pedirá que lo pases.',
    players: 'Jugadores',
    addPlayer: 'Añadir jugador',
    human: 'Persona',
    bot: 'Bot',
    remove: 'Quitar',
    needHuman: 'Al menos un jugador tiene que ser una persona.',
    newGame: 'Nueva partida',
    tapAgain: 'Pulsa otra vez para abandonar esta partida',
    noPeeking: 'Los demás, que no miren.',
    passTo: (n) => `Pasa el móvil a ${n}`,
    reveal: (n) => `Soy ${n}: ver mis cartas`,
    callLast: '¡Última!',
    called: '¡Cantada!',
    keep: 'Quedármela',
    pickColor: 'Elige un color',
    again: 'Otra partida',
    defaultHuman: (i) => `Jugador ${i}`,
    bots: ['Ada', 'Bruno', 'Cleo', 'Darío', 'Eva', 'Fito'],
    yourTurn: (n) => `${n}, te toca. Echa una carta o roba.`,
    stackTurn: (n, k) => `${n}: apila un +2 o +4, o pulsa el mazo para robar ${k}.`,
    drewPlayable: 'Has robado una carta que puedes echar. Échala o quédatela.',
    drewNone: 'Has robado una carta. Siguiente jugador.',
    thinking: (n) => `${n} está pensando…`,
    played: (n, c) => `${n} ha echado ${c}.`,
    drew: (n) => `${n} ha robado una carta.`,
    took: (n, k) => `${n} roba ${k} cartas y pierde el turno.`,
    piled: (k) => `El montón va por +${k}.`,
    skipped: (n) => `${n} pierde el turno.`,
    reversed: 'Cambio de sentido.',
    penalty: (n) => `${n} no ha cantado «¡Última!» y roba 2.`,
    lastCall: (n) => `${n}: «¡Última!»`,
    chose: (c) => `Ahora el color es ${c}.`,
    wins: (n) => `¡Gana ${n}!`,
    points: (p) => `Cartas en las otras manos: ${p} puntos.`,
    stats: (w, p) =>
      p ? `Las personas han ganado ${w} de ${p} partidas.` : 'Aún no se ha jugado.',
    colors: ['naranja', 'turquesa', 'violeta', 'rosa'],
    kinds: { skip: 'Salto', rev: 'Cambio', draw2: '+2', wild: 'Comodín', wild4: 'Comodín +4' },
  },
};
const lang = (navigator.language || 'en').toLowerCase().startsWith('es') ? 'es' : 'en';
const t = TEXT[lang];
document.documentElement.lang = lang;

const SHAPES = ['●', '▲', '■', '◆'];
const SYMBOLS = { skip: '⊘', rev: '⇄', draw2: '+2', wild: '★', wild4: '+4' };
const BOT_DELAY = 850;
const random = Math.random;
const $ = (id) => document.getElementById(id);

const defaultSeats = () => [
  { name: t.defaultHuman(1), bot: false },
  { name: t.bots[0], bot: true },
  { name: t.bots[1], bot: true },
];
const cleanSeats = (seats) =>
  Array.isArray(seats) && seats.length >= MIN_PLAYERS && seats.length <= MAX_PLAYERS
    ? seats.map((s, i) => ({
        name: String(s?.name ?? '').slice(0, 20) || t.defaultHuman(i + 1),
        bot: Boolean(s?.bot),
      }))
    : defaultSeats();

let seats = cleanSeats((await host.storage.get('settings'))?.seats);
let stats = { played: 0, won: 0, ...(await host.storage.get('stats')) };
let game = await host.storage.get('game');
if (!isValidGame(game)) game = null;
let busy = false;
let confirmNew = false;
const humans = () => game.players.map((p, i) => (p.bot ? -1 : i)).filter((i) => i >= 0);
// viewer: the person whose cards are on screen. With several people, a cover hides the hand between turns.
let viewer = 0;
let covered = false;
if (game) {
  const turnIsHuman = !game.players[game.turn].bot;
  viewer = turnIsHuman
    ? game.turn
    : game.players[game.viewer]?.bot === false
      ? game.viewer
      : humans()[0];
  covered = humans().length > 1 && game.winner === null && turnIsHuman;
}

const save = () => host.storage.set('game', { ...game, viewer });
const saveSeats = () => host.storage.set('settings', { seats });
const say = (message) => {
  $('status').textContent = message;
};
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const nameOf = (i) => game.players[i].name;
const cardName = (c) =>
  c.kind === 'num'
    ? `${c.value} ${t.colors[c.color]}`
    : isWild(c)
      ? t.kinds[c.kind]
      : `${t.kinds[c.kind]} ${t.colors[c.color]}`;

function startGame() {
  if (seats.every((s) => s.bot)) {
    say(t.needHuman);
    return;
  }
  game = newGame(seats, random);
  viewer = humans()[0];
  covered = false;
  confirmNew = false;
  $('new-hint').hidden = true;
  $('menu').hidden = true;
  $('menu-btn').setAttribute('aria-expanded', 'false');
  say('');
  save();
  render();
  advance();
}

// ---- rendering ----

function cardEl(card, tag = 'div') {
  const el = document.createElement(tag);
  el.className = `card ${isWild(card) ? 'wild' : `c${card.color}`}`;
  const corner = isWild(card) ? '★' : SHAPES[card.color];
  for (const cls of ['corner', 'corner br']) {
    const span = document.createElement('span');
    span.className = cls;
    span.textContent = corner;
    el.append(span);
  }
  const face = document.createElement('span');
  face.className = 'face';
  face.textContent = card.kind === 'num' ? String(card.value) : SYMBOLS[card.kind];
  el.append(face);
  el.setAttribute('aria-label', cardName(card));
  return el;
}

function renderSeats() {
  const list = $('seats');
  list.replaceChildren(
    ...seats.map((seat, i) => {
      const li = document.createElement('li');
      const input = document.createElement('input');
      input.value = seat.name;
      input.maxLength = 20;
      input.setAttribute('aria-label', `${t.players} ${i + 1}`);
      input.addEventListener('change', () => {
        seat.name =
          input.value.trim().slice(0, 20) || (seat.bot ? t.bots[i] : t.defaultHuman(i + 1));
        input.value = seat.name;
        saveSeats();
      });
      const kind = document.createElement('button');
      kind.type = 'button';
      kind.className = 'kind';
      kind.textContent = seat.bot ? t.bot : t.human;
      kind.setAttribute('aria-pressed', String(!seat.bot));
      kind.addEventListener('click', () => {
        seat.bot = !seat.bot;
        saveSeats();
        renderSeats();
      });
      const remove = document.createElement('button');
      remove.type = 'button';
      remove.className = 'ghost';
      remove.textContent = '✕';
      remove.setAttribute('aria-label', t.remove);
      remove.disabled = seats.length <= MIN_PLAYERS;
      remove.addEventListener('click', () => {
        seats.splice(i, 1);
        saveSeats();
        renderSeats();
      });
      li.append(input, kind, remove);
      return li;
    }),
  );
  $('add-seat').disabled = seats.length >= MAX_PLAYERS;
}

function render() {
  const menuOpen = !$('menu').hidden;
  $('stats').textContent = t.stats(stats.won, stats.played);
  renderSeats();
  if (!game) {
    $('menu').hidden = false;
    return;
  }

  const me = game.players[viewer];
  const over = game.winner !== null;
  const hide = covered && !over;
  $('cover').hidden = !hide;
  if (hide) {
    $('cover-title').textContent = t.passTo(nameOf(game.turn));
    $('reveal').textContent = t.reveal(nameOf(game.turn));
  }

  const n = game.players.length;
  const others = Array.from({ length: n - 1 }, (_, k) => (viewer + 1 + k) % n);
  $('opponents').replaceChildren(
    ...others.map((i) => {
      const p = game.players[i];
      const box = document.createElement('div');
      box.className = `opp${game.turn === i && !over ? ' turn' : ''}`;
      const name = document.createElement('div');
      name.className = 'name';
      name.textContent = p.name;
      const fan = document.createElement('div');
      fan.className = 'fan';
      for (let c = 0; c < Math.min(p.hand.length, 10); c++)
        fan.append(document.createElement('span'));
      const tag = document.createElement('div');
      tag.className = 'tag';
      tag.textContent = `${p.hand.length}${p.hand.length === 1 ? ` · ${t.callLast}` : ''}`;
      box.append(name, fan, tag);
      return box;
    }),
  );

  const top = game.discard[game.discard.length - 1];
  $('discard').replaceChildren(cardEl(top));
  $('color-dot').style.background = `var(--c${game.color})`;
  $('color-dot').title = t.colors[game.color];
  $('dir').textContent = game.dir === 1 ? '↻' : '↺';
  $('draw-count').textContent = String(game.draw.length);
  $('stack-count').hidden = !game.stack;
  $('stack-count').textContent = game.stack ? `+${game.stack.count}` : '';

  const myTurn = game.turn === viewer && !over && !busy && !hide;
  const drawn =
    game.pending?.type === 'drawn' && game.pending.player === viewer ? game.pending.cardId : null;
  const choosing = game.pending?.type === 'color';
  $('draw-pile').disabled = !myTurn || drawn !== null || choosing;
  $('pass').hidden = !(myTurn && drawn !== null);
  const last = $('last');
  last.hidden = over || hide;
  last.disabled = me.called || me.hand.length > 2;
  last.classList.toggle('done', me.called);
  last.textContent = me.called ? t.called : t.callLast;

  $('hand').hidden = hide;
  $('hand').replaceChildren(
    ...me.hand
      .slice()
      .sort((a, b) => (a.color ?? 9) - (b.color ?? 9) || (a.value ?? 20) - (b.value ?? 20))
      .map((card) => {
        const el = cardEl(card, 'button');
        el.type = 'button';
        const ok = canPlay(card, top, game.color, game.stack);
        el.classList.toggle('can', ok && myTurn);
        el.classList.toggle('new', card.id === drawn);
        el.disabled = !myTurn || choosing || !ok || (drawn !== null && card.id !== drawn);
        el.addEventListener('click', () => humanPlay(card));
        return el;
      }),
  );

  $('over').hidden = !over;
  if (over) {
    $('over-title').textContent = t.wins(nameOf(game.winner));
    $('over-points').textContent = t.points(
      game.players.reduce((s, p) => s + handPoints(p.hand), 0),
    );
  }
  if (choosing && game.turn === viewer && !hide && $('picker').hidden) showPicker(chooseStartColor);
  $('menu').hidden = !menuOpen;
}

function showPicker(onPick) {
  const picker = $('picker');
  picker.querySelector('.swatches').replaceChildren(
    ...t.colors.map((name, color) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.style.background = `var(--c${color})`;
      b.textContent = SHAPES[color];
      b.setAttribute('aria-label', name);
      b.addEventListener('click', () => {
        picker.hidden = true;
        onPick(color);
      });
      return b;
    }),
  );
  picker.hidden = false;
}

// ---- turns ----

function report(playerIndex, card, effects) {
  const lines = [t.played(nameOf(playerIndex), cardName(card))];
  if (isWild(card)) lines.push(t.chose(t.colors[game.color]));
  if (effects.penalty) lines.push(t.penalty(nameOf(playerIndex)));
  if (effects.stack) lines.push(t.piled(effects.stack));
  if (effects.reversed && game.players.length > 2) lines.push(t.reversed);
  else if (effects.skipped !== null) lines.push(t.skipped(nameOf(effects.skipped)));
  say(lines.join(' '));
}

async function afterMove(playerIndex, card, effects) {
  report(playerIndex, card, effects);
  if (effects.won) {
    stats = { played: stats.played + 1, won: stats.won + (game.players[game.winner].bot ? 0 : 1) };
    await host.storage.set('stats', stats);
  }
  await save();
  render();
  if (!effects.won) advance();
}

function humanPlay(card) {
  if (game.turn !== viewer || busy || !$('picker').hidden) return;
  const go = (color) => afterMove(viewer, card, play(game, card.id, color, random));
  if (isWild(card)) showPicker(go);
  else go(null);
}

async function chooseStartColor(color) {
  game.color = color;
  game.pending = null;
  say(t.chose(t.colors[color]));
  await save();
  render();
}

async function botTurn() {
  const i = game.turn;
  const bot = game.players[i];
  busy = true;
  if (game.pending?.type === 'drawn') {
    // reopened in the middle of this bot's draw: it keeps the card
    pass(game);
    busy = false;
    await save();
    return advance();
  }
  if (game.pending?.type === 'color') {
    // the first card turned up was a wild and this bot sits first: it names the colour
    game.color = bestColor(bot.hand);
    game.pending = null;
  }
  render();
  const before = $('status').textContent;
  say(`${before} ${t.thinking(bot.name)}`.trim());
  await sleep(BOT_DELAY);
  let choice = botChoice(game, i);
  if (!choice) {
    const result = drawTurn(game, random);
    say(result.forced ? t.took(bot.name, result.forced) : t.drew(bot.name));
    await save();
    render();
    if (!result.canPlay) {
      busy = false;
      return advance();
    }
    await sleep(BOT_DELAY / 2);
    choice = botChoice(game, i);
    if (!choice || choice.cardId !== result.card.id) {
      pass(game);
      busy = false;
      await save();
      return advance();
    }
  }
  if (bot.hand.length === 2) callLast(game, i);
  const card = bot.hand.find((c) => c.id === choice.cardId);
  const effects = play(game, choice.cardId, choice.color, random);
  busy = false;
  await afterMove(i, card, effects);
}

function advance() {
  if (!game || game.winner !== null) return;
  const player = game.players[game.turn];
  if (player.bot) {
    botTurn();
    return;
  }
  if (game.turn !== viewer) {
    viewer = game.turn;
    covered = true;
    $('picker').hidden = true;
  }
  if (!covered && game.pending?.type !== 'color') {
    const status = $('status').textContent;
    const prompt = game.stack
      ? t.stackTurn(player.name, game.stack.count)
      : t.yourTurn(player.name);
    if (!status.endsWith(prompt)) say(`${status} ${prompt}`.trim());
  }
  render();
}

// ---- controls ----

$('reveal').addEventListener('click', () => {
  covered = false;
  save();
  advance();
});

$('draw-pile').addEventListener('click', async () => {
  if (game.turn !== viewer || busy || game.pending) return;
  const result = drawTurn(game, random);
  say(
    result.forced
      ? t.took(nameOf(viewer), result.forced)
      : result.canPlay
        ? t.drewPlayable
        : t.drewNone,
  );
  await save();
  render();
  if (!result.canPlay) advance();
});

$('pass').addEventListener('click', async () => {
  pass(game);
  say('');
  await save();
  render();
  advance();
});

$('last').addEventListener('click', async () => {
  if (callLast(game, viewer)) {
    say(t.lastCall(nameOf(viewer)));
    await save();
  }
  render();
});

$('menu-btn').addEventListener('click', () => {
  const open = $('menu').hidden;
  $('menu').hidden = !open;
  $('menu-btn').setAttribute('aria-expanded', String(open));
  confirmNew = false;
  $('new-hint').hidden = true;
});

$('add-seat').addEventListener('click', () => {
  if (seats.length >= MAX_PLAYERS) return;
  const used = new Set(seats.map((s) => s.name));
  seats.push({
    name: t.bots.find((b) => !used.has(b)) ?? t.defaultHuman(seats.length + 1),
    bot: true,
  });
  saveSeats();
  renderSeats();
});

// confirm() does nothing in the launcher: abandoning a running game takes a second tap.
$('new-game').addEventListener('click', () => {
  const running = game && game.winner === null && game.discard.length > 1;
  if (running && !confirmNew) {
    confirmNew = true;
    $('new-hint').hidden = false;
    return;
  }
  startGame();
});

$('again').addEventListener('click', startGame);

for (const el of document.querySelectorAll('[data-t]')) {
  const value = t[el.dataset.t];
  if (typeof value === 'string') el.textContent = value;
}

host.on('resume', () => render());

render();
if (game) advance();
