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

/**
 * A room on the server. `code` null opens a new one. `token` gives back the seat after losing the connection.
 * onEnd(reason) is called once when the room is over for this phone.
 */
export function roomSession({ code, token, name, onState, onJoined, onLink, onNo, onEnd }) {
  let socket = null;
  let tries = 0;
  let timer = 0;
  let ended = false;
  let joined = false;

  function end(reason) {
    if (ended) return;
    ended = true;
    clearTimeout(timer);
    socket?.close();
    onEnd(reason);
  }

  function connect() {
    clearTimeout(timer);
    const mine = new WebSocket(`${base.replace(/^http/, 'ws')}/ws/${code ?? 'new'}`);
    socket = mine;
    mine.onopen = () => mine.send(JSON.stringify({ t: 'hello', name, token }));
    mine.onmessage = ({ data }) => {
      if (mine !== socket || ended) return;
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
    };
    mine.onclose = (event) => {
      if (mine !== socket || ended) return;
      if (FINAL[event.code]) return end(FINAL[event.code]);
      if (!joined || tries >= 10) return end('offline');
      onLink(false);
      timer = setTimeout(connect, Math.min(8000, 400 * 2 ** tries++));
    };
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
    },
    /** Back on screen: do not wait for the next try. */
    wake() {
      if (!ended && joined && socket.readyState > WebSocket.OPEN) {
        tries = 0;
        connect();
      }
    },
    leave() {
      if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ t: 'leave' }));
      ended = true;
      clearTimeout(timer);
      socket.close();
    },
  };
}
