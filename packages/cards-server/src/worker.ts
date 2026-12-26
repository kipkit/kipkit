import { DurableObject, type DurableObjectState, type RoomSocket } from 'cloudflare:workers';
import type { GameEvent } from '../../../examples/cards/table.js';
import {
  CODE_PATTERN,
  MESSAGES_PER_10_S,
  Room,
  type RoomData,
  newCode,
  parseHello,
  parseMessage,
} from './room.ts';

interface Env {
  ROOMS: {
    getByName(name: string): {
      open(code: string): Promise<boolean>;
      fetch(request: Request): Promise<Response>;
    };
  };
  CONNECTS: { limit(options: { key: string }): Promise<{ success: boolean }> };
}

/** Close codes the app understands: it does not reconnect after them. */
const CLOSED = { refused: 4000, elsewhere: 4001, expired: 4002, removed: 4003, flood: 4004 };

/** One room per code. Sockets hibernate; the alarm drives bots, turn time and expiry. */
export class CardRoom extends DurableObject<Env> {
  private room: Room | null = null;
  private readonly counts = new WeakMap<RoomSocket, { since: number; n: number }>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    // phones ask whether the connection is still alive; answered without waking the room
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair('ping', 'pong'));
    void ctx.blockConcurrencyWhile(async () => {
      const data = (await ctx.storage.get('room')) as RoomData | undefined;
      if (data) this.room = new Room(data);
    });
  }

  /** Claims the code for a new room; false when it is in use. */
  async open(code: string): Promise<boolean> {
    if (this.room) return false;
    this.room = Room.create(code, Date.now());
    await this.save();
    return true;
  }

  fetch(): Response {
    const { 0: client, 1: server } = new WebSocketPair();
    this.ctx.acceptWebSocket(server);
    if (!this.room) refuse(server, 'no-room');
    return new Response(null, { status: 101, webSocket: client } as ResponseInit);
  }

  async webSocketMessage(socket: RoomSocket, raw: unknown): Promise<void> {
    if (!this.room) {
      refuse(socket, 'no-room');
      return;
    }
    if (this.floods(socket)) {
      socket.close(CLOSED.flood, 'flood');
      return;
    }
    const now = Date.now();
    const seat = seatOf(socket);
    if (seat === null) {
      this.welcome(this.room, socket, raw, now);
      await this.changed([], now);
      return;
    }
    const message = parseMessage(raw);
    if (!message) return;
    if (message.t === 'leave') {
      this.room.leave(seat, now);
      socket.serializeAttachment(null);
      socket.close(1000, 'left');
      await this.changed([], now);
      return;
    }
    try {
      await this.changed(this.room.act(seat, message, now), now);
    } catch (error) {
      // an illegal or late move: the phone gets the current state again
      const code = error instanceof Error ? error.message : 'bad-action';
      socket.send(JSON.stringify({ t: 'no', code }));
      socket.send(this.room.stateFor(seat, [], now));
    }
  }

  async webSocketClose(socket: RoomSocket): Promise<void> {
    try {
      socket.close(1000, 'bye'); // answers the phone's close, which otherwise waits for it
    } catch {
      // already closed
    }
    const seat = seatOf(socket);
    if (!this.room || seat === null) return;
    const now = Date.now();
    if (!this.sockets().some((other) => other !== socket && seatOf(other) === seat)) {
      this.room.disconnected(seat, now);
    }
    socket.serializeAttachment(null);
    await this.changed([], now);
  }

  async webSocketError(socket: RoomSocket): Promise<void> {
    await this.webSocketClose(socket);
  }

  async alarm(): Promise<void> {
    if (!this.room) return;
    // an alarm may fire a moment early: what it was set for is due all the same, or nothing would set the next one
    const due = this.room.wakeAt(this.sockets().length);
    const now = due - Date.now() < 100 ? Math.max(due, Date.now()) : Date.now();
    if (this.room.expiresAt(this.sockets().length) <= now) {
      for (const socket of this.ctx.getWebSockets()) socket.close(CLOSED.expired, 'expired');
      this.room = null;
      await this.ctx.storage.deleteAlarm();
      await this.ctx.storage.deleteAll();
      return;
    }
    await this.changed(this.room.tick(now), now);
  }

  private welcome(room: Room, socket: RoomSocket, raw: unknown, now: number): void {
    const hello = parseHello(raw);
    if (!hello) {
      refuse(socket, 'bad-hello');
      return;
    }
    try {
      const { seat, token } = room.join(hello, now);
      for (const other of this.sockets()) {
        if (seatOf(other) !== seat) continue;
        other.serializeAttachment(null);
        other.close(CLOSED.elsewhere, 'elsewhere');
      }
      socket.serializeAttachment(seat);
      socket.send(JSON.stringify({ t: 'welcome', code: room.data.code, token }));
    } catch (error) {
      refuse(socket, error instanceof Error ? error.message : 'bad-hello');
    }
  }

  /** Sockets that hold a seat. */
  private sockets(): RoomSocket[] {
    return this.ctx.getWebSockets().filter((socket) => seatOf(socket) !== null);
  }

  private async changed(events: GameEvent[], now: number): Promise<void> {
    const { room } = this;
    if (!room) return;
    await this.save();
    for (const socket of this.sockets()) {
      const seat = seatOf(socket);
      if (seat === null) continue;
      if (room.has(seat)) socket.send(room.stateFor(seat, events, now));
      else {
        socket.serializeAttachment(null);
        socket.close(CLOSED.removed, 'removed');
      }
    }
  }

  private async save(): Promise<void> {
    if (!this.room) return;
    await this.ctx.storage.put('room', this.room.data);
    await this.ctx.storage.setAlarm(this.room.wakeAt(this.sockets().length));
  }

  private floods(socket: RoomSocket): boolean {
    const now = Date.now();
    let count = this.counts.get(socket);
    if (!count || now - count.since > 10_000) count = { since: now, n: 0 };
    count.n++;
    this.counts.set(socket, count);
    return count.n > MESSAGES_PER_10_S;
  }
}

function seatOf(socket: RoomSocket): number | null {
  const seat = socket.deserializeAttachment();
  return typeof seat === 'number' ? seat : null;
}

/** A browser cannot read the HTTP status of a failed WebSocket, so the reason travels in a message. */
function refuse(socket: RoomSocket, code: string): void {
  socket.send(JSON.stringify({ t: 'refused', code }));
  socket.close(CLOSED.refused, code);
}

export default {
  /** GET /ws/new opens a room, GET /ws/{CODE} joins one; both are WebSockets. Everything else is the app itself (static). */
  async fetch(request: Request, env: Env): Promise<Response> {
    const target = /^\/ws\/([^/]+)$/.exec(new URL(request.url).pathname)?.[1]?.toUpperCase();
    if (target === undefined || (target !== 'NEW' && !CODE_PATTERN.test(target))) {
      return new Response('Not found', { status: 404 });
    }
    if (request.headers.get('Upgrade')?.toLowerCase() !== 'websocket') {
      return new Response('Expected a WebSocket', { status: 426 });
    }
    const key = request.headers.get('CF-Connecting-IP') ?? 'local';
    if (!(await env.CONNECTS.limit({ key })).success) {
      return new Response('Too many connections', { status: 429 });
    }
    if (target !== 'NEW') return env.ROOMS.getByName(target).fetch(request);
    for (let attempt = 0; attempt < 5; attempt++) {
      const code = newCode();
      const room = env.ROOMS.getByName(code);
      if (await room.open(code)) return room.fetch(request);
    }
    return new Response('No free room', { status: 503 });
  },
};
