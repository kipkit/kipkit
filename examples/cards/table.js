// A table: seats (people and bots), the clock and the running game. Pure: callers pass `now` (ms) and `random`.
// The app runs a table on the phone for games against bots; the server (packages/cards-server) runs the same code
// for a room, and sends each phone only `viewFor` and `eventsFor`, never somebody else's cards.
import {
  MAX_PLAYERS,
  MIN_PLAYERS,
  botChoice,
  callLast,
  catchPlayer,
  drawTurn,
  handPoints,
  isValidGame,
  newGame,
  pass,
  play,
  playable,
} from './logic.js';

export const REACTIONS = ['😂', '😱', '😡', '👏', '🔥', '😭'];
export const BOT_NAMES = ['Ada', 'Bruno', 'Cleo', 'Dario', 'Eva', 'Fito'];
export const NAME_MAX = 14;
/** How long a player who forgot to call their last card can be caught. */
export const CATCH_MS = 4000;
const TAKE_STACK_MS = 1500;
const BOT_FORGETS = 0.25;
const BOT_CATCHES = 0.6;

/** turnMs: time a person has for a turn (0: no limit). */
export function newTable({ turnMs = 0 } = {}) {
  return {
    turnMs,
    nextId: 1,
    seats: [],
    game: null,
    clock: { act: null, catch: null, safe: null },
  };
}

export function cleanName(name) {
  return String(name ?? '')
    .replace(/[\p{C}\s]+/gu, ' ')
    .trim()
    .slice(0, NAME_MAX)
    .trim();
}

const playing = (table) => table.game !== null && table.game.winner === null;
const seatOf = (table, id) => table.seats.find((s) => s.id === id);
const people = (table) => table.seats.filter((s) => !s.bot && !s.left);

/** The first person at the table who is present runs it: starts rounds, adds and removes players. */
export function hostId(table) {
  return people(table).find((s) => !s.away)?.id ?? null;
}

export function addSeat(table, { name, bot = false }) {
  if (table.seats.filter((s) => !s.left).length >= MAX_PLAYERS) throw new Error('room-full');
  const taken = new Set(table.seats.map((s) => s.name));
  let label = cleanName(name) || (bot ? BOT_NAMES.find((b) => !taken.has(b)) : null) || 'Player';
  for (let n = 2, base = label; taken.has(label); n++) label = `${base} ${n}`;
  const seat = { id: table.nextId++, name: label, bot, away: false, left: false, wins: 0 };
  table.seats.push(seat);
  return seat;
}

/** Between rounds the seat goes away; during one, the game plays on for it. */
export function leave(table, id, now, random) {
  const seat = seatOf(table, id);
  if (!seat) return;
  seat.left = true;
  if (!playing(table)) table.seats = table.seats.filter((s) => s !== seat);
  else arm(table, now, random);
}

/** Connection lost or back. While someone is away the game plays for them. */
export function setAway(table, id, away, now, random) {
  const seat = seatOf(table, id);
  if (!seat || seat.away === away) return;
  const paused = people(table).every((s) => s.away);
  seat.away = away;
  const turnIsTheirs = playing(table) && table.game.players[table.game.turn].id === id;
  if (turnIsTheirs || paused || people(table).every((s) => s.away)) arm(table, now, random);
}

function isAuto(table, player) {
  const seat = seatOf(table, player.id);
  return !seat || seat.bot || seat.away || seat.left;
}

/** Sets when the current turn moves on by itself: a bot thinks, a player with no +2 takes the pile, a person runs out of time. */
function arm(table, now, random) {
  const { game, clock } = table;
  clock.act = null;
  if (!playing(table)) {
    clock.catch = null;
    clock.safe = null;
    return;
  }
  if (people(table).every((s) => s.away)) return; // nobody is looking: the game waits
  if (game.stack > 0 && playable(game, game.turn).length === 0) clock.act = now + TAKE_STACK_MS;
  else if (isAuto(table, game.players[game.turn]))
    clock.act = now + 750 + Math.floor(random() * 750);
  else if (table.turnMs > 0) clock.act = now + table.turnMs;
}

export function start(table, now, random) {
  if (playing(table)) throw new Error('already-started');
  const seats = table.seats.filter((s) => !s.left && !s.away);
  if (seats.length < MIN_PLAYERS) throw new Error('need-players');
  table.seats = seats;
  const first = Math.floor(random() * seats.length);
  table.game = newGame(seats, random, first);
  table.clock = { act: null, catch: null, safe: null };
  arm(table, now, random);
  // the deal takes a moment on screen
  if (table.clock.act !== null) table.clock.act += 1200;
  return [{ e: 'start', p: first }];
}

function afterPlay(table, p, effects, now, random) {
  const { game, clock } = table;
  const events = [
    {
      e: 'play',
      p,
      card: effects.card,
      color: game.color,
      stack: effects.card.kind === 'draw2' ? effects.stack : 0,
      skipped: effects.skipped,
      reversed: effects.reversed,
    },
  ];
  if (effects.drew) {
    events.push({ e: 'draw', p: effects.drew.player, cards: effects.drew.cards, why: 'four' });
  }
  if (effects.exposed) {
    clock.safe = now + CATCH_MS;
    const watching = game.players.some((other, i) => i !== p && seatOf(table, other.id)?.bot);
    clock.catch =
      watching && random() < BOT_CATCHES
        ? now + Math.floor(CATCH_MS * (0.5 + random() * 0.45))
        : null;
  }
  if (effects.won) {
    const seat = seatOf(table, game.players[p].id);
    if (seat) seat.wins++;
    const points = game.players.reduce((sum, player) => sum + handPoints(player.hand), 0);
    events.push({ e: 'win', p, points });
    table.seats = table.seats.filter((s) => !s.left);
  }
  arm(table, now, random);
  return events;
}

function draw(table, now, random) {
  const p = table.game.turn;
  const result = drawTurn(table.game, random);
  arm(table, now, random);
  return {
    ...result,
    event: { e: 'draw', p, cards: result.cards, why: result.forced ? 'stack' : 'turn' },
  };
}

function caught(table, target, by, now, random) {
  const cards = catchPlayer(table.game, target, random);
  table.clock.catch = null;
  table.clock.safe = null;
  if (table.game.turn === target) arm(table, now, random);
  return [
    { e: 'caught', p: target, by },
    { e: 'draw', p: target, cards, why: 'caught' },
  ];
}

/**
 * What a person at the table asked for. Throws Error(code) when the rules do not allow it.
 * Actions: start, addBot, remove { seat }, play { card, color }, draw, pass, call, catch { p }, react { r }.
 */
export function act(table, id, action, now, random) {
  if (['start', 'addBot', 'remove'].includes(action.type)) {
    if (hostId(table) !== id) throw new Error('not-host');
    if (action.type === 'start') return start(table, now, random);
    if (playing(table)) throw new Error('already-started');
    if (action.type === 'addBot') addSeat(table, { bot: true });
    else if (action.seat !== id) leave(table, action.seat, now, random);
    return [];
  }
  const { game } = table;
  const p = game ? game.players.findIndex((player) => player.id === id) : -1;
  if (p < 0) throw new Error('not-playing');
  if (action.type === 'react') {
    if (!Number.isInteger(action.r) || !(action.r in REACTIONS)) throw new Error('bad-action');
    return [{ e: 'react', p, r: action.r }];
  }
  if (game.winner !== null) throw new Error('game-over');
  if (action.type === 'call') {
    if (game.players[p].called) return [];
    if (!callLast(game, p)) throw new Error('too-many-cards');
    return [{ e: 'call', p }];
  }
  if (action.type === 'catch') {
    if (action.p === p) throw new Error('bad-action');
    return caught(table, action.p, p, now, random);
  }
  if (game.turn !== p) throw new Error('not-your-turn');
  if (action.type === 'play') {
    return afterPlay(table, p, play(game, action.card, action.color, random), now, random);
  }
  if (action.type === 'draw') return [draw(table, now, random).event];
  if (action.type === 'pass') {
    pass(game);
    arm(table, now, random);
    return [];
  }
  throw new Error('bad-action');
}

/** When `tick` has something to do next, or null. */
export function nextAt(table) {
  if (!playing(table) || people(table).every((s) => s.away)) return null;
  const { act: turn, catch: seen, safe } = table.clock;
  const times = [turn, seen, safe].filter((at) => at !== null);
  return times.length > 0 ? Math.min(...times) : null;
}

/** Does what is due: a bot catches somebody, the time to catch ends, or the current turn plays itself. */
export function tick(table, now, random) {
  const { game, clock } = table;
  if (!playing(table)) return [];
  const events = [];
  if (clock.catch !== null && clock.catch <= now) {
    clock.catch = null;
    const target = game.exposed;
    const by = game.players.findIndex((p, i) => i !== target && seatOf(table, p.id)?.bot);
    if (target !== null && by >= 0) events.push(...caught(table, target, by, now, random));
  }
  if (clock.safe !== null && clock.safe <= now) {
    clock.safe = null;
    game.exposed = null;
  }
  if (clock.act !== null && clock.act <= now) events.push(...autoTurn(table, now, random));
  return events;
}

function autoTurn(table, now, random) {
  const { game } = table;
  const p = game.turn;
  const player = game.players[p];
  const seat = seatOf(table, player.id);
  if (!isAuto(table, player)) {
    // a person ran out of time, or has no +2 to answer with: draw, and keep the card
    if (game.pending) pass(game);
    else {
      const result = draw(table, now, random);
      if (game.pending) pass(game);
      arm(table, now, random);
      return [result.event];
    }
    arm(table, now, random);
    return [];
  }
  const choice = botChoice(game, p);
  if (!choice) {
    const result = draw(table, now, random);
    const events = [result.event];
    if (result.forced && seat?.bot && random() < 0.7) {
      events.push({ e: 'react', p, r: [1, 2, 5][Math.floor(random() * 3)] });
    }
    return events;
  }
  const events = [];
  if (player.hand.length === 2 && !player.called && !(seat?.bot && random() < BOT_FORGETS)) {
    callLast(game, p);
    events.push({ e: 'call', p });
  }
  const effects = play(game, choice.cardId, choice.color, random);
  events.push(...afterPlay(table, p, effects, now, random));
  if (seat?.bot && (effects.drew || effects.stack >= 4) && random() < 0.5) {
    events.push({ e: 'react', p, r: [0, 4][Math.floor(random() * 2)] });
  }
  return events;
}

/** The table as one seat may see it: their own cards, and only how many the others hold. */
export function viewFor(table, id, now) {
  const { game } = table;
  const me = game ? game.players.findIndex((p) => p.id === id) : -1;
  return {
    you: id,
    host: hostId(table),
    seats: table.seats
      .filter((s) => !s.left)
      .map(({ id: seat, name, bot, away, wins }) => ({ id: seat, name, bot, away, wins })),
    game: game && {
      me,
      players: game.players.map((p, i) => {
        const seat = seatOf(table, p.id);
        return {
          id: p.id,
          name: p.name,
          count: p.hand.length,
          called: p.called,
          exposed: game.exposed === i,
          bot: seat?.bot ?? false,
          away: !seat || seat.away || seat.left,
        };
      }),
      hand: me < 0 ? [] : game.players[me].hand,
      playable: me < 0 || game.turn !== me ? [] : playable(game, me).map((c) => c.id),
      drawn: game.turn === me ? (game.pending?.cardId ?? null) : null,
      top: game.discard.at(-1),
      color: game.color,
      turn: game.turn,
      dir: game.dir,
      stack: game.stack,
      deck: game.draw.length,
      winner: game.winner,
      turnMs: table.turnMs,
      left:
        table.turnMs > 0 && table.clock.act !== null && !isAuto(table, game.players[game.turn])
          ? Math.max(0, Math.round(table.clock.act - now))
          : null,
    },
  };
}

/** What happened, as one seat may know it: cards drawn by others are only a number. */
export function eventsFor(table, events, id) {
  const me = table.game?.players.findIndex((p) => p.id === id) ?? -1;
  return events.map((event) => {
    if (event.e !== 'draw') return event;
    const { cards, ...rest } = event;
    return event.p === me ? { ...rest, n: cards.length, cards } : { ...rest, n: cards.length };
  });
}

/** A game against bots saved on the phone: accepted only when it is sound and unfinished. */
export function isValidTable(table) {
  return (
    Array.isArray(table?.seats) &&
    table.seats.some((s) => s?.bot === false) &&
    typeof table.clock === 'object' &&
    isValidGame(table.game) &&
    table.game.winner === null
  );
}

/** Restarts the clock of a saved table (its times belong to when it was closed). */
export function wake(table, now, random) {
  table.clock.catch = null;
  table.clock.safe = null;
  table.game.exposed = null;
  arm(table, now, random);
}
