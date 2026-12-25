import {
  type GameEvent,
  type Table,
  act,
  addSeat,
  eventsFor,
  leave,
  newTable,
  nextAt,
  setAway,
  tick,
  viewFor,
} from '../../../examples/cards/table.js';

export const TURN_MS = 25_000;
export const MAX_MESSAGE_CHARS = 512;
export const MESSAGES_PER_10_S = 40;
/** A room nobody is connected to is deleted after this long, and one where nobody plays after IDLE_MS. */
export const EMPTY_MS = 10 * 60_000;
export const IDLE_MS = 60 * 60_000;

/** No 0/O or 1/I/L: codes are read aloud and typed on phones. */
const CODE_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
export const CODE_PATTERN = /^[2-9A-HJKMNP-Z]{5}$/;

export interface RoomData {
  code: string;
  table: Table;
  tokens: Record<number, string>;
  lastActive: number;
}

export interface Hello {
  name: string;
  token: string | null;
}

export type Message = { t: 'leave' } | { t: 'act'; type: string; [key: string]: unknown };

export function random(): number {
  return (crypto.getRandomValues(new Uint32Array(1))[0] ?? 0) / 4294967296;
}

export function newCode(): string {
  return Array.from(
    { length: 5 },
    () => CODE_ALPHABET[Math.floor(random() * CODE_ALPHABET.length)],
  ).join('');
}

function parseObject(raw: unknown): Record<string, unknown> | null {
  if (typeof raw !== 'string' || raw.length > MAX_MESSAGE_CHARS) return null;
  try {
    const value: unknown = JSON.parse(raw);
    return typeof value === 'object' && value !== null ? (value as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

export function parseHello(raw: unknown): Hello | null {
  const value = parseObject(raw);
  if (value?.['t'] !== 'hello' || typeof value['name'] !== 'string') return null;
  const token = value['token'];
  return { name: value['name'], token: typeof token === 'string' ? token : null };
}

export function parseMessage(raw: unknown): Message | null {
  const value = parseObject(raw);
  if (value?.['t'] === 'leave') return { t: 'leave' };
  if (value?.['t'] !== 'act' || typeof value['type'] !== 'string') return null;
  return { ...value, t: 'act', type: value['type'] };
}

/** One room: who holds which seat, and what each of them may see. The transport lives in worker.ts. */
export class Room {
  readonly data: RoomData;

  constructor(data: RoomData) {
    this.data = data;
  }

  static create(code: string, now: number): Room {
    return new Room({ code, table: newTable({ turnMs: TURN_MS }), tokens: {}, lastActive: now });
  }

  /** Gives back the seat the token belongs to, or a new one. Throws Error('room-full'). */
  join(hello: Hello, now: number): { seat: number; token: string } {
    const { table, tokens } = this.data;
    const known = table.seats.find(
      (s) => !s.left && !s.bot && hello.token !== null && tokens[s.id] === hello.token,
    );
    this.data.lastActive = now;
    if (known && hello.token !== null) {
      setAway(table, known.id, false, now, random);
      return { seat: known.id, token: hello.token };
    }
    const seat = addSeat(table, { name: hello.name });
    const token = crypto.randomUUID();
    tokens[seat.id] = token;
    return { seat: seat.id, token };
  }

  has(seat: number): boolean {
    return this.data.table.seats.some((s) => s.id === seat && !s.left);
  }

  disconnected(seat: number, now: number): void {
    this.data.lastActive = now;
    setAway(this.data.table, seat, true, now, random);
  }

  leave(seat: number, now: number): void {
    this.data.lastActive = now;
    leave(this.data.table, seat, now, random);
    this.forgetTokens();
  }

  /** Throws Error(code) when the rules do not allow it. */
  act(seat: number, message: Message & { t: 'act' }, now: number): GameEvent[] {
    const events = act(this.data.table, seat, message, now, random);
    this.data.lastActive = now;
    this.forgetTokens();
    return events;
  }

  tick(now: number): GameEvent[] {
    return tick(this.data.table, now, random);
  }

  expiresAt(connected: number): number {
    return this.data.lastActive + (connected > 0 ? IDLE_MS : EMPTY_MS);
  }

  wakeAt(connected: number): number {
    return Math.min(nextAt(this.data.table) ?? Infinity, this.expiresAt(connected));
  }

  /** The message for one seat: never holds the cards of anybody else. */
  stateFor(seat: number, events: GameEvent[], now: number): string {
    const { code, table } = this.data;
    return JSON.stringify({
      t: 'state',
      code,
      view: viewFor(table, seat, now),
      events: eventsFor(table, events, seat),
    });
  }

  private forgetTokens(): void {
    for (const id of Object.keys(this.data.tokens)) {
      if (!this.has(Number(id))) Reflect.deleteProperty(this.data.tokens, id);
    }
  }
}
