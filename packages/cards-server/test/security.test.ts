import { describe, expect, it } from 'vitest';
import {
  CODE_PATTERN,
  EMPTY_MS,
  IDLE_MS,
  MAX_MESSAGE_CHARS,
  type Message,
  Room,
  newCode,
  parseHello,
  parseMessage,
} from '../src/room.ts';

interface Card {
  id: number;
}
interface State {
  code: string;
  view: { game: { me: number; hand: Card[]; playable: number[]; top: Card } };
}
const action = (type: string, rest: object = {}): Message & { t: 'act' } => ({
  t: 'act',
  type,
  ...rest,
});
const stateOf = (room: Room, seat: number): State =>
  JSON.parse(room.stateFor(seat, [], 0)) as State;

function roomOf(...names: string[]) {
  const room = Room.create('ABCDE', 0);
  const seats = names.map((name) => room.join({ name, token: null }, 0));
  return { room, seats };
}

describe('rooms server', () => {
  it('SEC-CARDS-01: what a phone receives never holds the cards or tokens of others, nor the deck', () => {
    const { room, seats } = roomOf('Ana', 'Leo', 'Eva');
    room.act(1, action('start'), 0);
    const hands = seats.map(({ seat }) => stateOf(room, seat).view.game.hand);
    seats.forEach(({ seat }, me) => {
      const text = room.stateFor(
        seat,
        [{ e: 'draw', p: (me + 1) % 3, cards: hands[(me + 1) % 3] }],
        0,
      );
      const ids = [...text.matchAll(/"id":(\d+),"color"/g)].map((m) => Number(m[1]));
      const allowed = new Set(
        [...(hands[me] ?? []), stateOf(room, seat).view.game.top].map((c) => c.id),
      );
      expect(ids.length).toBeGreaterThan(0);
      expect(ids.every((id) => allowed.has(id))).toBe(true);
      for (const { token } of seats) expect(text).not.toContain(token);
    });
  });

  it('SEC-CARDS-02: moves out of turn, with cards not held or against the rules change nothing', () => {
    const { room } = roomOf('Ana', 'Leo');
    room.act(1, action('start'), 0);
    const turn = room.data.table.game?.turn ?? 0;
    const [playing, waiting] = turn === 0 ? [1, 2] : [2, 1];
    const { hand } = stateOf(room, waiting).view.game;
    const before = JSON.stringify(room.data.table);
    expect(() => room.act(waiting, action('draw'), 0)).toThrow('not-your-turn');
    expect(() => room.act(playing, action('play', { card: hand[0]?.id }), 0)).toThrow(
      'cannot-play',
    );
    expect(() => room.act(playing, action('play', { card: '__proto__' }), 0)).toThrow(
      'cannot-play',
    );
    expect(() => room.act(waiting, action('catch', { p: 99 }), 0)).toThrow('too-late');
    expect(() => room.act(waiting, action('react', { r: 'length' }), 0)).toThrow('bad-action');
    expect(() => room.act(playing, action('constructor'), 0)).toThrow('bad-action');
    expect(() => room.act(2, action('start'), 0)).toThrow('not-host');
    expect(JSON.stringify(room.data.table)).toBe(before);
  });

  it('SEC-CARDS-03: only the token of a seat gives it back; a wrong one gets a new seat', () => {
    const { room, seats } = roomOf('Ana', 'Leo');
    const ana = seats[0];
    room.disconnected(1, 0);
    expect(room.join({ name: 'Ana', token: 'guess' }, 0).seat).toBe(3);
    expect(room.join({ name: 'Ana', token: '' }, 0).seat).toBe(4);
    expect(room.join({ name: 'Ana', token: ana?.token ?? null }, 0).seat).toBe(1);
    room.leave(1, 0);
    expect(room.join({ name: 'Ana', token: ana?.token ?? null }, 0).seat).toBe(5);
  });

  it('SEC-CARDS-04: malformed, oversized and unknown messages are ignored; names are cleaned', () => {
    for (const raw of [
      '',
      '{',
      'null',
      '[]',
      '"x"',
      '{"t":"act"}',
      '{"t":"x"}',
      new ArrayBuffer(4),
    ]) {
      expect(parseMessage(raw)).toBeNull();
      expect(parseHello(raw)).toBeNull();
    }
    const long = JSON.stringify({ t: 'hello', name: 'x'.repeat(MAX_MESSAGE_CHARS) });
    expect(parseHello(long)).toBeNull();
    const { room } = roomOf(`\u0000 Ana\u202e\n  María ${'x'.repeat(100)}`);
    expect(room.data.table.seats[0]?.name).toBe('Ana María xxxx');
  });

  it('wakes at whole milliseconds, so an alarm never fires before the move is due', () => {
    for (let i = 0; i < 40; i++) {
      const { room } = roomOf('Ana');
      room.act(1, action('addBot'), 0);
      room.act(1, action('start'), 0);
      expect(Number.isInteger(room.wakeAt(1))).toBe(true);
      room.tick(room.wakeAt(1));
      expect(Number.isInteger(room.wakeAt(1))).toBe(true);
    }
  });

  it('SEC-CARDS-05: a room holds six seats and is due for deletion when empty or idle', () => {
    const { room } = roomOf('1', '2', '3', '4', '5', '6');
    expect(() => room.join({ name: '7', token: null }, 0)).toThrow('room-full');
    expect(room.wakeAt(0)).toBe(EMPTY_MS);
    expect(room.wakeAt(6)).toBe(IDLE_MS);
    for (let i = 0; i < 200; i++) expect(newCode()).toMatch(CODE_PATTERN);
  });
});
