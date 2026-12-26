// Two ways to play the same game. Both take actions with send() and answer with onState({ code, view, events }).
import {
  act,
  addSeat,
  eventsFor,
  isValidTable,
  newTable,
  nextAt,
  start,
  tick,
  viewFor,
  wake,
} from './table.js';

const SERVER = 'https://cards.kipkit.dev';
/** Served over plain http only while developing (`pnpm --filter @kipkit/cards-server run dev`). */
const base = location.protocol === 'http:' ? location.origin : SERVER;

export const inviteLink = (code) => `${base}/?room=${code}`;

/** A game against bots, run on this phone. `save` gets the table after every change (null once it is over). */
export function soloSession({ saved, name, bots, onState, save }) {
  const random = Math.random;
  let table = saved;
  let timer = 0;
  if (isValidTable(saved)) wake(table, Date.now(), random);
  else {
    table = newTable();
    addSeat(table, { name });
    for (let i = 0; i < bots; i++) addSeat(table, { bot: true });
  }
  const me = table.seats.find((s) => !s.bot).id;

  function changed(events) {
    const now = Date.now();
    save(table.game?.winner === null ? table : null);
    onState({ code: null, view: viewFor(table, me, now), events: eventsFor(table, events, me) });
    clearTimeout(timer);
    const at = nextAt(table);
    if (at !== null) timer = setTimeout(() => changed(tick(table, Date.now(), random)), at - now);
  }

  return {
    code: null,
    begin: () => changed(table.game ? [] : start(table, Date.now(), random)),
    send(action) {
      try {
        changed(act(table, me, action, Date.now(), random));
      } catch {
        changed([]); // a tap that came too late: show the table as it is
      }
    },
    leave: () => clearTimeout(timer),
  };
}

/** The server closes with these when coming back makes no sense. */
const FINAL = { 4001: 'elsewhere', 4002: 'expired', 4003: 'removed', 4004: 'offline' };
const CHECK_EVERY_MS = 8000;
const ANSWER_MS = 3000;
const CONNECT_MS = 7000;
const MAX_TRIES = 12;

/**
 * A room on the server. `code` null opens a new one. `token` gives back the seat after losing the connection.
 * A phone that was locked or in another app may hold a connection that is dead but looks open, so the session asks
 * for an answer regularly, and connects again when none comes. onEnd(reason) is called once when it gives up.
 */
export function roomSession({ code, token, name, onState, onJoined, onLink, onNo, onEnd }) {
  let socket = null;
  let tries = 0;
  let retryTimer = 0;
  let deadline = 0;
  let ended = false;
  let joined = false;
  const heartbeat = setInterval(check, CHECK_EVERY_MS);

  function stop() {
    ended = true;
    clearInterval(heartbeat);
    clearTimeout(retryTimer);
    clearTimeout(deadline);
    socket?.close();
  }

  function end(reason) {
    if (ended) return;
    stop();
    onEnd(reason);
  }

  function expectAnswer(ms) {
    clearTimeout(deadline);
    deadline = setTimeout(retry, ms);
  }

  function retry() {
    if (ended) return;
    if (!joined || tries >= MAX_TRIES) {
      end('offline');
      return;
    }
    onLink(false);
    clearTimeout(retryTimer);
    retryTimer = setTimeout(connect, tries === 0 ? 0 : Math.min(5000, 300 * 2 ** tries));
    tries++;
  }

  function handle(data) {
    clearTimeout(deadline);
    deadline = 0;
    if (data === 'pong') return;
    const message = JSON.parse(data);
    if (message.t === 'welcome') {
      ({ code, token } = message);
      tries = 0;
      joined = true;
      onJoined({ code, token });
      onLink(true);
    } else if (message.t === 'state') onState(message);
    else if (message.t === 'no') onNo(message.code);
    else if (message.t === 'refused') end(message.code);
  }

  function connect() {
    clearTimeout(retryTimer);
    const old = socket;
    const mine = new WebSocket(`${base.replace(/^http/, 'ws')}/ws/${code ?? 'new'}`);
    socket = mine;
    old?.close();
    expectAnswer(CONNECT_MS);
    mine.onopen = () => mine.send(JSON.stringify({ t: 'hello', name, token }));
    mine.onmessage = ({ data }) => {
      if (mine === socket && !ended) handle(data);
    };
    mine.onclose = (event) => {
      if (mine !== socket || ended) return;
      clearTimeout(deadline);
      if (FINAL[event.code]) end(FINAL[event.code]);
      else retry();
    };
  }

  /** Is anybody there? */
  function check() {
    if (ended || !joined || deadline !== 0) return;
    if (socket.readyState === WebSocket.OPEN) {
      socket.send('ping');
      expectAnswer(ANSWER_MS);
    } else if (socket.readyState !== WebSocket.CONNECTING) {
      tries = 0;
      retry();
    }
  }
  connect();

  return {
    get code() {
      return code;
    },
    send(action) {
      if (socket.readyState === WebSocket.OPEN) {
        socket.send(JSON.stringify({ t: 'act', ...action }));
      }
      check();
    },
    check,
    leave() {
      if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ t: 'leave' }));
      stop();
    },
  };
}
