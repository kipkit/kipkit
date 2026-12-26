import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { stateQueue } from '../cards/queue.js';

describe('last card: showing states', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('draws the table even when an animation fails or never ends', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    const drawn = [];
    const queue = stateQueue({
      show: (n) => (n === 1 ? Promise.reject(new Error('broken')) : new Promise(() => {})),
      render: (n) => drawn.push(n),
      onIdle: () => drawn.push('idle'),
      limitMs: 1000,
    });
    queue.push(1);
    queue.push(2);
    await vi.advanceTimersByTimeAsync(1500);
    expect(drawn).toEqual([1, 2, 'idle']);
    expect(queue.busy).toBe(false);
  });

  it('forgets the states of a game that was left', async () => {
    const drawn = [];
    const queue = stateQueue({
      show: () => new Promise((resolve) => setTimeout(resolve, 100)),
      render: (n) => drawn.push(n),
      onIdle: () => {},
    });
    queue.push('old');
    queue.clear();
    queue.push('new');
    await vi.advanceTimersByTimeAsync(500);
    expect(drawn).toEqual(['new']);
  });
});

describe('last card: connection', () => {
  const sockets = [];
  class FakeSocket {
    static CONNECTING = 0;
    static OPEN = 1;
    readyState = 0;
    sent = [];
    constructor() {
      sockets.push(this);
    }
    send(text) {
      this.sent.push(text);
    }
    close() {
      this.readyState = 3;
    }
    welcome() {
      this.readyState = 1;
      this.onopen();
      this.onmessage({ data: '{"t":"welcome","code":"ABCDE","token":"seat-token"}' });
    }
  }
  let session;
  let onLink;
  beforeEach(async () => {
    vi.useFakeTimers();
    sockets.length = 0;
    vi.stubGlobal('WebSocket', FakeSocket);
    vi.stubGlobal('location', { protocol: 'https:' });
    const { roomSession } = await import('../cards/session.js');
    onLink = vi.fn();
    const ignore = () => {};
    session = roomSession({
      code: null,
      token: null,
      name: 'Ana',
      onLink,
      onState: ignore,
      onJoined: ignore,
      onNo: ignore,
      onEnd: ignore,
    });
    sockets[0].welcome();
  });
  afterEach(() => {
    session.leave();
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  it('comes back to the same seat when the connection died without saying so', () => {
    session.check();
    expect(sockets[0].sent.at(-1)).toBe('ping');
    vi.advanceTimersByTime(3100);
    expect(onLink).toHaveBeenLastCalledWith(false);
    sockets[1].welcome();
    expect(JSON.parse(sockets[1].sent[0])).toMatchObject({ t: 'hello', token: 'seat-token' });
    expect(onLink).toHaveBeenLastCalledWith(true);
  });

  it('keeps a connection that answers', () => {
    session.check();
    sockets[0].onmessage({ data: 'pong' });
    vi.advanceTimersByTime(3100);
    expect(sockets).toHaveLength(1);
  });
});
