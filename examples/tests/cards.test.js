import { describe, expect, it } from 'vitest';
import {
  botChoice,
  callLast,
  canPlay,
  catchPlayer,
  drawCards,
  drawTurn,
  handPoints,
  isValidGame,
  newDeck,
  newGame,
  pass,
  play,
  rng,
} from '../cards/logic.js';
import {
  CATCH_MS,
  act,
  addSeat,
  eventsFor,
  isValidTable,
  leave,
  newTable,
  nextAt,
  setAway,
  start,
  tick,
  viewFor,
} from '../cards/table.js';

const deck = newDeck();
/** Takes real cards by description, never the same one twice within a test. */
function dealer() {
  const left = [...deck];
  return (color, what) => {
    const at = left.findIndex(
      (c) => c.color === color && (typeof what === 'number' ? c.value === what : c.kind === what),
    );
    return left.splice(at, 1)[0];
  };
}

/** A game with chosen hands; the rest of the deck is the draw pile, so there are always 108 cards. */
function rigged(hands, top, turn = 0) {
  const used = new Set([...hands.flat(), top].map((c) => c.id));
  return {
    players: hands.map((hand, i) => ({ id: i + 1, name: `P${i}`, hand, called: false })),
    draw: deck.filter((c) => !used.has(c.id)),
    discard: [top],
    color: top.color,
    turn,
    dir: 1,
    winner: null,
    pending: null,
    stack: 0,
    exposed: null,
  };
}
const names = (n) => Array.from({ length: n }, (_, i) => ({ id: i + 1, name: `S${i}` }));

describe('last card: rules', () => {
  it('deals seven cards each and turns up a number', () => {
    for (let seed = 1; seed <= 30; seed++) {
      const game = newGame(names(6), rng(seed));
      expect(game.players.every((p) => p.hand.length === 7)).toBe(true);
      expect(game.discard[0].kind).toBe('num');
      expect(isValidGame(game)).toBe(true);
    }
  });

  it('matches by colour, number or symbol; wild cards always fit', () => {
    const c = dealer();
    const top = c(0, 5);
    expect(canPlay(c(0, 2), top, 0)).toBe(true);
    expect(canPlay(c(1, 5), top, 0)).toBe(true);
    expect(canPlay(c(1, 6), top, 0)).toBe(false);
    expect(canPlay(c(1, 'skip'), c(2, 'skip'), 2)).toBe(true);
    expect(canPlay(c(null, 'wild'), top, 0)).toBe(true);
    // after a wild card only the chosen colour counts
    expect(canPlay(c(3, 1), c(null, 'wild'), 3)).toBe(true);
    expect(canPlay(c(2, 1), c(null, 'wild'), 3)).toBe(false);
  });

  it('+2 answered with +2 adds up and moves on; whoever has none takes them all and misses the turn', () => {
    const c = dealer();
    const [a, b] = [c(0, 'draw2'), c(2, 'draw2')];
    const game = rigged(
      [[a, c(0, 1), c(0, 2)], [b, c(1, 1), c(1, 2)], [c(2, 1)], [c(3, 1)]],
      c(0, 9),
    );
    expect(play(game, a.id, null, rng(1)).stack).toBe(2);
    expect(play(game, b.id, null, rng(1)).stack).toBe(4);
    expect(game.players[1].hand).toHaveLength(2);
    expect(drawTurn(game, rng(1))).toMatchObject({ forced: true });
    expect(game.players[2].hand).toHaveLength(5);
    expect(game.stack).toBe(0);
    expect(game.turn).toBe(3);
  });

  it('only another +2 answers a +2: not a +4, a wild card or the same colour', () => {
    const c = dealer();
    const top = c(0, 'draw2');
    expect(canPlay(c(3, 'draw2'), top, 0, 2)).toBe(true);
    for (const card of [c(null, 'wild4'), c(null, 'wild'), c(0, 5), c(0, 'skip')]) {
      expect(canPlay(card, top, 0, 2)).toBe(false);
    }
  });

  it('+4 needs a colour, cannot be answered, and the next player draws four and misses the turn', () => {
    const c = dealer();
    const four = c(null, 'wild4');
    const game = rigged(
      [[four, c(0, 1), c(0, 2)], [c(null, 'wild4'), c(3, 'draw2')], [c(2, 1)]],
      c(0, 9),
    );
    expect(() => play(game, four.id, null, rng(2))).toThrow('pick-colour');
    expect(play(game, four.id, 3, rng(2)).drew).toMatchObject({ player: 1 });
    expect(game.players[1].hand).toHaveLength(6);
    expect(game).toMatchObject({ color: 3, stack: 0, turn: 2 });
  });

  it('reverse turns the direction, and with two players it is a skip', () => {
    const c = dealer();
    const rev = c(0, 'rev');
    const three = rigged([[rev, c(0, 1), c(0, 2)], [c(1, 1)], [c(2, 1)]], c(0, 9));
    play(three, rev.id, null, rng(3));
    expect(three).toMatchObject({ dir: -1, turn: 2 });
    const two = rigged([[rev, c(0, 1), c(0, 2)], [c(1, 1)]], c(0, 9));
    play(two, rev.id, null, rng(3));
    expect(two.turn).toBe(0);
  });

  it('forgetting the call leaves the player open to be caught, until they call', () => {
    const c = dealer();
    const [one, two, other, more, top] = [c(0, 1), c(0, 2), c(1, 1), c(1, 2), c(0, 9)];
    const setUp = () =>
      rigged(
        [
          [one, two],
          [other, more],
        ],
        top,
      );
    const caught = setUp();
    expect(play(caught, one.id, null, rng(4)).exposed).toBe(true);
    expect(catchPlayer(caught, 0, rng(4))).toHaveLength(2);
    expect(() => catchPlayer(caught, 0, rng(4))).toThrow('too-late');
    const saved = setUp();
    play(saved, one.id, null, rng(4));
    callLast(saved, 0);
    expect(() => catchPlayer(saved, 0, rng(4))).toThrow('too-late');
    const before = setUp();
    expect(callLast(before, 0)).toBe(true);
    expect(play(before, one.id, null, rng(4)).exposed).toBe(false);
  });

  it('a call needs two cards or fewer, and drawing cancels it', () => {
    const c = dealer();
    const game = rigged([[c(0, 1), c(0, 2), c(0, 3)], [c(1, 1)]], c(0, 9));
    expect(callLast(game, 0)).toBe(false);
    game.players[0].hand.pop();
    callLast(game, 0);
    drawCards(game, 0, 1, rng(5));
    expect(game.players[0].called).toBe(false);
  });

  it('after drawing a card that fits, only that card can be played, or kept', () => {
    const c = dealer();
    const [held, drawn] = [c(0, 1), c(0, 3)];
    const game = rigged([[held, c(1, 1)], [c(2, 1)]], c(0, 9));
    game.draw = [...game.draw.filter((card) => card.id !== drawn.id), drawn];
    expect(() => pass(game)).toThrow('cannot-pass');
    expect(drawTurn(game, rng(6)).canPlay).toBe(true);
    expect(() => play(game, held.id, null, rng(6))).toThrow('cannot-play');
    expect(() => drawTurn(game, rng(6))).toThrow('already-drew');
    pass(game);
    expect(game.turn).toBe(1);
  });

  it('playing the last card wins', () => {
    const c = dealer();
    const last = c(0, 1);
    const game = rigged([[last], [c(1, 1), c(1, 'skip')]], c(0, 9));
    expect(play(game, last.id, null, rng(7)).won).toBe(true);
    expect(game.winner).toBe(0);
    expect(handPoints(game.players[1].hand)).toBe(21);
    expect(() => drawTurn(game, rng(7))).toThrow('game-over');
  });

  it('shuffles the pile back in when the deck runs out', () => {
    const c = dealer();
    const top = c(0, 9);
    const game = rigged([[c(1, 1)], [c(2, 1)]], top);
    game.discard = [...game.draw.splice(0, 50), top];
    game.players[1].hand.push(...game.draw.splice(0));
    drawCards(game, 0, 3, rng(8));
    expect(game.discard).toEqual([top]);
    expect(game.players[0].hand).toHaveLength(4);
    expect(isValidGame(game)).toBe(true);
  });

  it('a bot keeps wild cards, goes after a player about to win and answers a +2', () => {
    const c = dealer();
    const [wild, plain, skip, two] = [c(null, 'wild'), c(0, 4), c(0, 'skip'), c(3, 'draw2')];
    const top = c(0, 9);
    const many = [c(2, 1), c(2, 2), c(2, 3)];
    expect(botChoice(rigged([many, [wild, plain]], top, 1), 1).cardId).toBe(plain.id);
    expect(botChoice(rigged([[c(2, 4)], [plain, skip]], top, 1), 1).cardId).toBe(skip.id);
    const piled = { ...rigged([many, [wild, plain, two]], top, 1), stack: 2 };
    expect(botChoice(piled, 1).cardId).toBe(two.id);
  });
});

describe('last card: table', () => {
  function table({ people = 1, bots = 0, turnMs = 0 } = {}) {
    const made = newTable({ turnMs });
    for (let i = 0; i < people; i++) addSeat(made, { name: `Person ${i + 1}` });
    for (let i = 0; i < bots; i++) addSeat(made, { bot: true });
    return made;
  }
  /** Runs the clock until `done`, returning every event. */
  function run(t, random, done, limit = 5000) {
    const events = [];
    for (let i = 0; i < limit && !done(t); i++) {
      const at = nextAt(t);
      expect(at).not.toBeNull();
      events.push(...tick(t, at, random));
    }
    return events;
  }

  it('plays whole games by the clock alone, never losing a card', () => {
    for (let seed = 1; seed <= 20; seed++) {
      const random = rng(seed);
      const t = table({ people: 1, bots: 1 + (seed % 5), turnMs: 25_000 });
      start(t, 0, random);
      const events = run(t, random, (x) => {
        expect(isValidGame(x.game)).toBe(true);
        return x.game.winner !== null;
      });
      expect(events.at(-1).e === 'win' || events.some((e) => e.e === 'win')).toBe(true);
      expect(t.seats.reduce((sum, s) => sum + s.wins, 0)).toBe(1);
      expect(nextAt(t)).toBeNull();
    }
  });

  it('takes the piled up cards by itself when the player has no +2, even with no turn limit', () => {
    const c = dealer();
    const t = table({ people: 2 });
    start(t, 0, rng(1));
    const two = c(0, 'draw2');
    Object.assign(t.game, rigged([[two, c(0, 1), c(0, 2)], [c(1, 1)]], c(0, 9)));
    act(t, 1, { type: 'play', card: two.id }, 1000, rng(1));
    const [event] = tick(t, nextAt(t), rng(1));
    expect(event).toMatchObject({ e: 'draw', p: 1, why: 'stack' });
    expect(event.cards).toHaveLength(2);
    expect(t.game.turn).toBe(0);
  });

  it('gives a few seconds to catch somebody, and calling in time saves them', () => {
    const c = dealer();
    const [one, two, other, more, top] = [c(0, 1), c(0, 2), c(1, 1), c(1, 2), c(0, 9)];
    const t = table({ people: 2 });
    start(t, 0, rng(1));
    const hands = () =>
      rigged(
        [
          [one, two],
          [other, more],
        ],
        top,
      );
    Object.assign(t.game, hands());
    act(t, 1, { type: 'play', card: one.id }, 1000, rng(1));
    expect(act(t, 2, { type: 'catch', p: 0 }, 1500, rng(1)).map((e) => e.e)).toEqual([
      'caught',
      'draw',
    ]);
    Object.assign(t.game, hands());
    act(t, 1, { type: 'play', card: one.id }, 1000, rng(1));
    tick(t, 1000 + CATCH_MS, rng(1));
    expect(() => act(t, 2, { type: 'catch', p: 0 }, 6000, rng(1))).toThrow('too-late');
  });

  it('plays for somebody who lost the connection or left, and waits while everybody is away', () => {
    const t = table({ people: 2, turnMs: 25_000 });
    start(t, 0, rng(2));
    const turn = t.game.turn;
    const id = t.game.players[turn].id;
    setAway(t, id, true, 100, rng(2));
    expect(nextAt(t)).toBeLessThan(2000);
    tick(t, nextAt(t), rng(2));
    setAway(t, id === 1 ? 2 : 1, true, 3000, rng(2));
    expect(nextAt(t)).toBeNull();
    setAway(t, id, false, 9000, rng(2));
    expect(nextAt(t)).toBeGreaterThan(9000);
    leave(t, id, 9100, rng(2));
    expect(t.game.players).toHaveLength(2);
  });

  it('only the host starts and changes the table; the next person present takes over', () => {
    const t = table({ people: 2 });
    expect(() => act(t, 2, { type: 'addBot' }, 0, rng(3))).toThrow('not-host');
    setAway(t, 1, true, 0, rng(3));
    act(t, 2, { type: 'addBot' }, 0, rng(3));
    expect(t.seats).toHaveLength(3);
    act(t, 2, { type: 'remove', seat: 3 }, 0, rng(3));
    expect(() => act(t, 2, { type: 'start' }, 0, rng(3))).toThrow('need-players');
  });

  it('somebody who arrives during a round watches it and plays the next one', () => {
    const t = table({ people: 2 });
    start(t, 0, rng(4));
    const late = addSeat(t, { name: 'Person 1' });
    expect(late.name).toBe('Person 1 2');
    expect(viewFor(t, late.id, 0).game).toMatchObject({ me: -1, hand: [], playable: [] });
    expect(() => act(t, late.id, { type: 'draw' }, 0, rng(4))).toThrow('not-playing');
    t.game.winner = 0;
    start(t, 0, rng(4));
    expect(t.game.players).toHaveLength(3);
  });

  it('a view and its events hold no card of the others', () => {
    const t = table({ people: 2 });
    start(t, 0, rng(5));
    const view = viewFor(t, 1, 0);
    expect(view.game.hand).toHaveLength(7);
    expect(view.game.players[1]).toEqual({
      id: 2,
      name: 'Person 2',
      count: 7,
      called: false,
      exposed: false,
      bot: false,
      away: false,
    });
    const event = { e: 'draw', p: 1, cards: t.game.players[1].hand, why: 'turn' };
    expect(eventsFor(t, [event], 1)).toEqual([{ e: 'draw', p: 1, n: 7, why: 'turn' }]);
    expect(eventsFor(t, [event], 2)[0].cards).toHaveLength(7);
  });

  it('rejects a damaged saved game', () => {
    const t = table({ people: 1, bots: 1 });
    expect(isValidTable(null)).toBe(false);
    expect(isValidTable(t)).toBe(false);
    start(t, 0, rng(6));
    expect(isValidTable(t)).toBe(true);
    t.game.draw.pop();
    expect(isValidTable(t)).toBe(false);
  });
});
