// Pure game rules for a colour-matching shedding game: no DOM, no SDK, no clock (table.js adds seats and time).
// A card is { id, color: 0..3 | null, kind: 'num' | 'skip' | 'rev' | 'draw2' | 'wild' | 'wild4', value }.
// A game is { players: [{ id, name, hand, called }], draw, discard, color, turn, dir, winner, pending, stack, exposed }.
// stack: how many cards the piled up +2s add up to (0: none). pending: the card just drawn that may be played.
// exposed: the player left with one card who has not called it and can be caught, or null.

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
 * While +2 cards pile up, only another +2 (of any colour) can follow. A +4 never piles up.
 */
export function canPlay(card, top, color, stack = 0) {
  if (stack > 0) return card.kind === 'draw2';
  if (isWild(card) || card.color === color) return true;
  if (card.kind === 'num') return top.kind === 'num' && card.value === top.value;
  return card.kind === top.kind;
}

export function playable(game, playerIndex) {
  const top = game.discard.at(-1);
  return game.players[playerIndex].hand.filter(
    (c) =>
      canPlay(c, top, game.color, game.stack) &&
      (game.pending === null || game.pending.cardId === c.id),
  );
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
  if (player.hand.length > 1) {
    player.called = false;
    if (game.exposed === playerIndex) game.exposed = null;
  }
  return drawn;
}

/** Deals a new game for players [{ id, name }]. The first card turned up is always a number. */
export function newGame(players, random, first = 0) {
  if (players.length < MIN_PLAYERS || players.length > MAX_PLAYERS) throw new Error('players');
  const draw = shuffle(newDeck(), random);
  const hands = players.map(() => draw.splice(-START_HAND));
  const [top] = draw.splice(
    draw.findLastIndex((c) => c.kind === 'num'),
    1,
  );
  return {
    players: players.map(({ id, name }, i) => ({ id, name, hand: hands[i], called: false })),
    draw,
    discard: [top],
    color: top.color,
    turn: first,
    dir: 1,
    winner: null,
    pending: null,
    stack: 0,
    exposed: null,
  };
}

/**
 * Plays a card for the player whose turn it is. Wilds need `color`.
 * A +2 adds to the stack the next player has to answer; a +4 makes the next player draw four and miss the turn.
 * Returns { card, stack, skipped, reversed, drew: { player, cards } | null, exposed, won }.
 */
export function play(game, cardId, color, random) {
  if (game.winner !== null) throw new Error('game-over');
  const me = game.turn;
  const player = game.players[me];
  const card = playable(game, me).find((c) => c.id === cardId);
  if (!card) throw new Error('cannot-play');
  if (isWild(card) && !(Number.isInteger(color) && color >= 0 && color < COLORS)) {
    throw new Error('pick-colour');
  }

  player.hand.splice(player.hand.indexOf(card), 1);
  game.discard.push(card);
  game.color = isWild(card) ? color : card.color;
  game.pending = null;
  if (card.kind === 'draw2') game.stack += 2;
  const effects = {
    card,
    stack: game.stack,
    skipped: null,
    reversed: false,
    drew: null,
    exposed: false,
    won: false,
  };

  if (player.hand.length === 0) {
    game.winner = me;
    game.exposed = null;
    effects.won = true;
    return effects;
  }
  if (player.hand.length === 1 && !player.called) {
    game.exposed = me;
    effects.exposed = true;
  }

  if (card.kind === 'rev') {
    effects.reversed = true;
    game.dir = -game.dir;
  }
  const skips =
    card.kind === 'skip' ||
    card.kind === 'wild4' ||
    (card.kind === 'rev' && game.players.length === 2);
  if (skips) effects.skipped = next(game);
  if (card.kind === 'wild4') {
    effects.drew = {
      player: effects.skipped,
      cards: drawCards(game, effects.skipped, 4, random),
    };
  }
  game.turn = next(game, skips ? 2 : 1);
  return effects;
}

/**
 * The player whose turn it is draws. Facing piled up +2s they take them all and lose the turn. Otherwise they
 * draw one card: if it can be played they may play it (`pending`) or pass; if not, the turn moves on.
 */
export function drawTurn(game, random) {
  if (game.winner !== null) throw new Error('game-over');
  if (game.pending) throw new Error('already-drew');
  const me = game.turn;
  if (game.stack > 0) {
    const cards = drawCards(game, me, game.stack, random);
    game.stack = 0;
    game.turn = next(game);
    return { cards, canPlay: false, forced: true };
  }
  const cards = drawCards(game, me, 1, random);
  const canPlayIt = cards.length > 0 && canPlay(cards[0], game.discard.at(-1), game.color);
  if (canPlayIt) game.pending = { cardId: cards[0].id };
  else game.turn = next(game);
  return { cards, canPlay: canPlayIt, forced: false };
}

/** Keeps the card just drawn. */
export function pass(game) {
  if (!game.pending) throw new Error('cannot-pass');
  game.pending = null;
  game.turn = next(game);
}

/** Someone noticed that `target` did not call their last card: they draw two. */
export function catchPlayer(game, target, random) {
  if (game.winner !== null || game.exposed === null || game.exposed !== target) {
    throw new Error('too-late');
  }
  return drawCards(game, target, MISSED_CALL_PENALTY, random);
}

/** Calling "last card" is allowed with two cards (before playing one) or one card. */
export function callLast(game, playerIndex) {
  const player = game.players[playerIndex];
  if (player.hand.length > 2) return false;
  player.called = true;
  if (game.exposed === playerIndex) game.exposed = null;
  return true;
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
  return (
    total === 108 &&
    Number.isInteger(game.stack) &&
    Number.isInteger(game.turn) &&
    (game.dir === 1 || game.dir === -1)
  );
}
