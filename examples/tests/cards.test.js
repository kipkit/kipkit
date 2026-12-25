import { describe, expect, it } from 'vitest';
import {
  botChoice,
  callLast,
  canPlay,
  drawCards,
  drawTurn,
  handPoints,
  isValidGame,
  newDeck,
  newGame,
  play,
  rng,
} from '../cards/logic.js';

const num = (color, value, id = 900 + color * 10 + value) => ({ id, color, kind: 'num', value });
const act = (color, kind, id) => ({ id, color, kind, value: null });

/** A game with chosen hands; the rest of the deck is the draw pile so card counts stay 108. */
function rigged(hands, top, { turn = 0, dir = 1 } = {}) {
  const used = new Set([...hands.flat(), top].map((c) => c.id));
  return {
    players: hands.map((hand, i) => ({ name: `P${i}`, bot: i > 0, hand, called: false })),
    draw: newDeck().filter((c) => !used.has(c.id)),
    discard: [top],
    color: top.color,
    turn,
    dir,
    winner: null,
    pending: null,
    stack: null,
  };
}
const seats = (n) => Array.from({ length: n }, (_, i) => ({ name: `S${i}`, bot: true }));

describe('last card: rules', () => {
  it('has a 108-card deck and deals seven each', () => {
    expect(newDeck()).toHaveLength(108);
    const game = newGame(seats(3), rng(1));
    expect(game.players.map((p) => p.hand.length).filter((n) => n === 7).length).toBeGreaterThan(1);
    expect(isValidGame(game)).toBe(true);
    expect(game.discard[0].kind).not.toBe('wild4');
  });

  it('matches by colour, number or symbol; wilds always', () => {
    const top = num(0, 5);
    expect(canPlay(num(0, 2, 1), top, 0)).toBe(true);
    expect(canPlay(num(1, 5, 2), top, 0)).toBe(true);
    expect(canPlay(num(1, 6, 3), top, 0)).toBe(false);
    expect(canPlay(act(1, 'skip', 4), act(2, 'skip', 5), 2)).toBe(true);
    expect(canPlay({ id: 6, color: null, kind: 'wild', value: null }, top, 0)).toBe(true);
    // after a wild the chosen colour counts, not the wild itself
    expect(canPlay(num(3, 1, 7), { id: 8, color: null, kind: 'wild', value: null }, 3)).toBe(true);
  });

  it('+2 makes the next player draw two and lose the turn unless they stack', () => {
    const game = rigged(
      [[act(0, 'draw2', 19), num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 20)], [num(2, 1, 39)]],
      num(0, 9, 17),
    );
    expect(play(game, 19, null, rng(2)).stack).toBe(2);
    expect(game.turn).toBe(1);
    expect(drawTurn(game, rng(2)).forced).toBe(2);
    expect(game.players[1].hand).toHaveLength(3);
    expect(game.stack).toBeNull();
    expect(game.turn).toBe(2);
  });

  it('+2 piles on +2 of any colour and +4 on anything in a stack; the next one takes it all', () => {
    const wild4 = newDeck().find((c) => c.kind === 'wild4');
    const game = rigged(
      [
        [act(0, 'draw2', 19), num(0, 1, 1), num(0, 2, 3)],
        [act(2, 'draw2', 63), num(1, 1, 30)],
        [wild4, num(2, 1, 50)],
        [num(3, 1, 80)],
      ],
      num(0, 9, 17),
    );
    play(game, 19, null, rng(3));
    expect(canPlay(num(0, 5, 9), game.discard.at(-1), game.color, game.stack)).toBe(false);
    play(game, 63, null, rng(3));
    expect(play(game, wild4.id, 1, rng(3)).stack).toBe(8);
    expect(game.turn).toBe(3);
    drawTurn(game, rng(3));
    expect(game.players[3].hand).toHaveLength(9);
    expect(game.turn).toBe(0);
  });

  it('+2 goes on a +4 only in the colour the +4 asked for', () => {
    const wild4 = { id: 104, color: null, kind: 'wild4', value: null };
    const stack = { count: 4, kind: 'wild4' };
    expect(canPlay(act(2, 'draw2', 63), wild4, 2, stack)).toBe(true);
    expect(canPlay(act(1, 'draw2', 43), wild4, 2, stack)).toBe(false);
    expect(canPlay({ id: 105, color: null, kind: 'wild4', value: null }, wild4, 2, stack)).toBe(
      true,
    );
    expect(canPlay({ id: 106, color: null, kind: 'wild', value: null }, wild4, 2, stack)).toBe(
      false,
    );
  });

  it('reverse flips the direction, and with two players acts as a skip', () => {
    const three = rigged(
      [[act(0, 'rev', 21), num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 30)], [num(2, 1, 50)]],
      num(0, 9, 17),
    );
    play(three, 21, null, rng(3));
    expect(three.dir).toBe(-1);
    expect(three.turn).toBe(2);
    const two = rigged(
      [[act(0, 'rev', 21), num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 30)]],
      num(0, 9, 17),
    );
    play(two, 21, null, rng(3));
    expect(two.turn).toBe(0);
  });

  it('a wild needs a colour and sets it', () => {
    const wild = newDeck().find((c) => c.kind === 'wild4');
    const game = rigged(
      [[wild, num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 30)], [num(2, 1, 50)]],
      num(0, 9, 17),
    );
    expect(() => play(game, wild.id, null, rng(4))).toThrow('pick a colour');
    play(game, wild.id, 3, rng(4));
    expect(game.color).toBe(3);
    expect(game.stack).toEqual({ count: 4, kind: 'wild4' });
    expect(game.turn).toBe(1);
  });

  it('going down to one card without calling costs two cards; calling avoids it', () => {
    const game = rigged([[num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 30)]], num(0, 9, 17));
    expect(play(game, 1, null, rng(5)).penalty).toBe(true);
    expect(game.players[0].hand).toHaveLength(3);
    const called = rigged([[num(0, 1, 1), num(0, 2, 3)], [num(1, 1, 30)]], num(0, 9, 17));
    expect(callLast(called, 0)).toBe(true);
    expect(play(called, 1, null, rng(5)).penalty).toBe(false);
    expect(called.players[0].hand).toHaveLength(1);
  });

  it('cannot call with three or more cards, and drawing clears a call', () => {
    const game = rigged(
      [[num(0, 1, 1), num(0, 2, 3), num(0, 3, 5)], [num(1, 1, 30)]],
      num(0, 9, 17),
    );
    expect(callLast(game, 0)).toBe(false);
    game.players[0].hand.pop();
    callLast(game, 0);
    drawCards(game, 0, 1, rng(6));
    expect(game.players[0].called).toBe(false);
  });

  it('playing the last card wins', () => {
    const game = rigged([[num(0, 1, 1)], [num(1, 1, 30), act(1, 'skip', 37)]], num(0, 9, 17));
    expect(play(game, 1, null, rng(7)).won).toBe(true);
    expect(game.winner).toBe(0);
    expect(handPoints(game.players[1].hand)).toBe(21);
    expect(() => play(game, 30, null, rng(7))).toThrow('game over');
  });

  it('drawing a playable card waits for the player; otherwise the turn passes', () => {
    const game = rigged([[num(1, 1, 30)], [num(2, 1, 50)]], num(0, 9, 17));
    game.draw.push(num(0, 3, 5));
    expect(drawTurn(game, rng(8)).canPlay).toBe(true);
    expect(game.pending).toEqual({ type: 'drawn', player: 0, cardId: 5 });
    game.draw.push(num(3, 3, 85));
    game.pending = null;
    expect(drawTurn(game, rng(8)).canPlay).toBe(false);
    expect(game.turn).toBe(1);
  });

  it('reshuffles the discard pile into the draw pile when it runs out', () => {
    const game = rigged([[num(1, 1, 30)], [num(2, 1, 50)]], num(0, 9, 17));
    game.discard = [...game.draw.splice(0, 50), game.discard[0]];
    const rest = game.draw.splice(0);
    game.players[1].hand.push(...rest);
    drawCards(game, 0, 3, rng(9));
    expect(game.discard).toEqual([num(0, 9, 17)]);
    expect(game.players[0].hand).toHaveLength(4);
    expect(isValidGame(game)).toBe(true);
  });

  it('the bot keeps wilds for last and attacks a player about to win', () => {
    const wild = newDeck().find((c) => c.kind === 'wild');
    const calm = rigged(
      [
        [num(1, 1, 30)],
        [wild, num(0, 4, 7), num(2, 2, 43)],
        [num(2, 1, 50), num(2, 2, 52), num(2, 3, 54)],
      ],
      num(0, 9, 17),
      { turn: 1 },
    );
    expect(botChoice(calm, 1)).toEqual({ cardId: 7, color: null });
    const urgent = rigged(
      [[num(1, 1, 30)], [num(0, 4, 7), act(0, 'skip', 19)], [num(2, 1, 50)]],
      num(0, 9, 17),
      { turn: 1 },
    );
    expect(botChoice(urgent, 1).cardId).toBe(19);
    const stuck = rigged([[num(1, 1, 30)], [num(2, 2, 43)], [num(2, 1, 50)]], num(0, 9, 17), {
      turn: 1,
    });
    expect(botChoice(stuck, 1)).toBeNull();
  });

  it('bots finish a whole game on their own without losing cards', () => {
    for (let seed = 1; seed <= 20; seed++) {
      const random = rng(seed);
      const game = newGame(seats(2 + (seed % 5)), random);
      if (game.pending) game.pending = null;
      for (let moves = 0; game.winner === null && moves < 2000; moves++) {
        if (game.players[game.turn].hand.length === 2) callLast(game, game.turn);
        const choice = botChoice(game, game.turn);
        if (choice) play(game, choice.cardId, choice.color, random);
        else if (drawTurn(game, random).canPlay) {
          const again = botChoice(game, game.turn);
          play(game, again.cardId, again.color, random);
        }
        expect(isValidGame(game)).toBe(true);
      }
      expect(game.winner).not.toBeNull();
    }
  });

  it('rejects a damaged saved game', () => {
    expect(isValidGame(null)).toBe(false);
    expect(isValidGame({ players: [], draw: [], discard: [] })).toBe(false);
    const game = newGame(seats(2), rng(10));
    game.draw.pop();
    expect(isValidGame(game)).toBe(false);
  });
});
