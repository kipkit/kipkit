// Pure game rules for a colour-matching shedding game. No DOM, no SDK: app.js renders and drives it.
// A card is { id, color: 0..3 | null, kind: 'num' | 'skip' | 'rev' | 'draw2' | 'wild' | 'wild4', value }.
// A game is { players: [{ name, bot, hand, called }], draw, discard, color, turn, dir, winner, pending, stack }.
// stack is { count, kind: 'draw2' | 'wild4' } while +2/+4 cards pile up, else null.

export const COLORS = 4;
export const START_HAND = 7;
export const MISSED_CALL_PENALTY = 2;
export const MIN_PLAYERS = 2;
export const MAX_PLAYERS = 6;

/** Deterministic PRNG (mulberry32) so games can be replayed in tests. */
export function rng(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** 108 cards: per colour one 0, two of 1-9, two of each action; four of each wild. */
export function newDeck() {
  const cards = [];
  const add = (color, kind, value) => cards.push({ id: cards.length, color, kind, value });
  for (let color = 0; color < COLORS; color++) {
    add(color, 'num', 0);
    for (let n = 1; n <= 9; n++) {
      add(color, 'num', n);
      add(color, 'num', n);
    }
    for (const kind of ['skip', 'rev', 'draw2']) {
      add(color, kind, null);
      add(color, kind, null);
    }
  }
  for (let i = 0; i < 4; i++) {
    add(null, 'wild', null);
    add(null, 'wild4', null);
  }
  return cards;
}

export function shuffle(cards, random) {
  const out = cards.slice();
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(random() * (i + 1));
    [out[i], out[j]] = [out[j], out[i]];
  }
  return out;
}

export const isWild = (card) => card.kind === 'wild' || card.kind === 'wild4';

/**
 * A card can go on the pile if it is wild, matches the current colour, or matches the top card's number or action.
 * While +2/+4 cards are piling up only another one can follow: a +4 always, a +2 on a +2 stack of any colour,
 * and a +2 on a +4 stack only in the colour the +4 asked for.
 */
export function canPlay(card, top, color, stack = null) {
  if (stack) {
    if (card.kind === 'wild4') return true;
    if (card.kind !== 'draw2') return false;
    return stack.kind === 'draw2' || card.color === color;
  }
  if (isWild(card)) return true;
  if (card.color === color) return true;
  if (card.kind === 'num') return top.kind === 'num' && card.value === top.value;
  return card.kind === top.kind;
}

export function playable(game, playerIndex) {
  const top = game.discard[game.discard.length - 1];
  return game.players[playerIndex].hand.filter((c) => canPlay(c, top, game.color, game.stack));
}

export function next(game, steps = 1) {
  const n = game.players.length;
  return (((game.turn + steps * game.dir) % n) + n) % n;
}

/** Takes one card from the draw pile, reshuffling the discard pile (minus its top) when it runs out. */
function takeCard(game, random) {
  if (game.draw.length === 0) {
    const top = game.discard.pop();
    game.draw = shuffle(game.discard, random);
    game.discard = [top];
  }
  return game.draw.pop() ?? null;
}

export function drawCards(game, playerIndex, count, random) {
  const player = game.players[playerIndex];
  const drawn = [];
  for (let i = 0; i < count; i++) {
    const card = takeCard(game, random);
    if (!card) break;
    player.hand.push(card);
    drawn.push(card);
  }
  if (player.hand.length > 1) player.called = false;
  return drawn;
}

/**
 * Deals a new game for seats [{ name, bot }]. The first card turned up is never a wild +4; a first action card
 * acts as if the dealer played it (a first +2 starts a stack the first player can answer).
 */
export function newGame(seats, random) {
  if (seats.length < MIN_PLAYERS || seats.length > MAX_PLAYERS) throw new Error('2 to 6 players');
  const game = {
    players: seats.map(({ name, bot }) => ({ name, bot: Boolean(bot), hand: [], called: false })),
    draw: shuffle(newDeck(), random),
    discard: [],
    color: 0,
    turn: 0,
    dir: 1,
    winner: null,
    pending: null,
    stack: null,
  };
  for (let round = 0; round < START_HAND; round++) {
    for (let p = 0; p < game.players.length; p++) game.players[p].hand.push(game.draw.pop());
  }
  let first = game.draw.pop();
  while (first.kind === 'wild4') {
    game.draw.unshift(first);
    first = game.draw.pop();
  }
  game.discard.push(first);
  game.color = first.color ?? 0;
  if (first.kind === 'wild') game.pending = { type: 'color', player: 0 };
  else if (first.kind === 'skip') game.turn = next(game);
  else if (first.kind === 'rev') {
    game.dir = -1;
    game.turn = game.players.length === 2 ? 1 : game.players.length - 1;
  } else if (first.kind === 'draw2') game.stack = { count: 2, kind: 'draw2' };
  return game;
}

/**
 * Plays a card for the player whose turn it is. Wilds need `color`.
 * Returns the effects for the UI: { stack, skipped, reversed, penalty, won }; stack is the running +2/+4 total.
 */
export function play(game, cardId, color, random) {
  if (game.winner !== null) throw new Error('game over');
  const player = game.players[game.turn];
  const index = player.hand.findIndex((c) => c.id === cardId);
  if (index < 0) throw new Error('not in hand');
  const card = player.hand[index];
  const top = game.discard[game.discard.length - 1];
  if (!canPlay(card, top, game.color, game.stack)) throw new Error('cannot play');
  if (isWild(card) && !(Number.isInteger(color) && color >= 0 && color < COLORS)) {
    throw new Error('pick a colour');
  }

  player.hand.splice(index, 1);
  game.discard.push(card);
  game.color = isWild(card) ? color : card.color;
  game.pending = null;
  const effects = { stack: 0, skipped: null, reversed: false, penalty: false, won: false };
  if (card.kind === 'draw2' || card.kind === 'wild4') {
    game.stack = {
      count: (game.stack?.count ?? 0) + (card.kind === 'draw2' ? 2 : 4),
      kind: card.kind,
    };
    effects.stack = game.stack.count;
  }

  if (player.hand.length === 0) {
    game.winner = game.turn;
    effects.won = true;
    return effects;
  }
  if (player.hand.length === 1 && !player.called) {
    drawCards(game, game.turn, MISSED_CALL_PENALTY, random);
    effects.penalty = true;
  }

  let steps = 1;
  if (card.kind === 'skip') {
    effects.skipped = next(game);
    steps = 2;
  } else if (card.kind === 'rev') {
    effects.reversed = true;
    if (game.players.length === 2) {
      effects.skipped = next(game);
      steps = 2;
    } else game.dir = -game.dir;
  }
  game.turn = next(game, steps);
  return effects;
}

/**
 * The player whose turn it is draws. Facing a +2/+4 stack they take the whole stack and lose the turn
 * ({ forced: count }). Otherwise they draw one card; if it can be played they may play it (pending 'drawn').
 */
export function drawTurn(game, random) {
  if (game.winner !== null) throw new Error('game over');
  if (game.stack) {
    const drawn = drawCards(game, game.turn, game.stack.count, random);
    game.stack = null;
    game.pending = null;
    game.turn = next(game);
    return { card: null, canPlay: false, forced: drawn.length };
  }
  const [card] = drawCards(game, game.turn, 1, random);
  const top = game.discard[game.discard.length - 1];
  if (card && canPlay(card, top, game.color)) {
    game.pending = { type: 'drawn', player: game.turn, cardId: card.id };
    return { card, canPlay: true, forced: 0 };
  }
  game.turn = next(game);
  return { card: card ?? null, canPlay: false, forced: 0 };
}

export function pass(game) {
  game.pending = null;
  game.turn = next(game);
}

/** Calling "last card" is allowed with two cards (before playing one) or one card. */
export function callLast(game, playerIndex) {
  const player = game.players[playerIndex];
  if (player.hand.length <= 2) player.called = true;
  return player.called;
}

/** The colour the player holds most of (ties go to the lowest colour); used for wilds. */
export function bestColor(hand) {
  const counts = new Array(COLORS).fill(0);
  for (const c of hand) if (c.color !== null) counts[c.color]++;
  return counts.indexOf(Math.max(...counts));
}

/**
 * The bot's choice: { cardId, color } or null to draw. It keeps wilds for last, punishes a
 * next player who is close to winning, and otherwise sheds the card whose colour it holds most of.
 */
export function botChoice(game, playerIndex) {
  const options = playable(game, playerIndex);
  if (options.length === 0) return null;
  const hand = game.players[playerIndex].hand;
  const counts = new Array(COLORS).fill(0);
  for (const c of hand) if (c.color !== null) counts[c.color]++;
  const nextCards = game.players[next(game)].hand.length;
  const score = (c) => {
    if (game.stack) return c.kind === 'draw2' ? 10 : 5; // answer a stack, keeping the +4 if a +2 does it
    if (c.kind === 'wild4') return nextCards <= 2 ? 50 : -20;
    if (c.kind === 'wild') return -10;
    let s = counts[c.color] * 2;
    if (c.kind !== 'num') s += nextCards <= 2 ? 30 : 3;
    else s += c.value / 10;
    return s;
  };
  const best = options.reduce((a, b) => (score(b) > score(a) ? b : a));
  const rest = hand.filter((c) => c.id !== best.id);
  return { cardId: best.id, color: isWild(best) ? bestColor(rest) : null };
}

/** End-of-game points: what the losers still hold (numbers at face value, actions 20, wilds 50). */
export function handPoints(hand) {
  return hand.reduce((sum, c) => sum + (c.kind === 'num' ? c.value : isWild(c) ? 50 : 20), 0);
}

/** A saved game came from storage: accept it only if its shape is sound, else start over. */
export function isValidGame(game) {
  if (!game || !Array.isArray(game.players)) return false;
  if (game.players.length < MIN_PLAYERS || game.players.length > MAX_PLAYERS) {
    return false;
  }
  if (!Array.isArray(game.draw) || !Array.isArray(game.discard) || game.discard.length === 0)
    return false;
  const total =
    game.draw.length +
    game.discard.length +
    game.players.reduce((s, p) => s + (p.hand?.length ?? 0), 0);
  const stackOk =
    game.stack == null ||
    (Number.isInteger(game.stack.count) && ['draw2', 'wild4'].includes(game.stack.kind));
  return (
    total === 108 && stackOk && Number.isInteger(game.turn) && (game.dir === 1 || game.dir === -1)
  );
}
