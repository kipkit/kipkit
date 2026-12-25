import { host } from './kipkit-sdk/index.js';
import {
  buzz,
  calm,
  confetti,
  floatEmoji,
  fly,
  setMuted,
  shake,
  shout,
  sound,
  unlockAudio,
  wait,
} from './fx.js';
import { inviteLink, roomSession, soloSession } from './session.js';
import { REACTIONS, cleanName, isValidTable } from './table.js';
import { cardName, lang, t } from './text.js';

const $ = (id) => document.getElementById(id);
const COLOURS = ['#e8590c', '#0c8599', '#7048e8', '#d6336c'];
const SHAPES = [
  '<circle cx="50" cy="50" r="42"/>',
  '<path d="M50 8 94 86H6Z"/>',
  '<rect x="12" y="12" width="76" height="76" rx="6"/>',
  '<path d="M50 3 93 50 50 97 7 50Z"/>',
];
const ICONS = {
  skip: '<circle cx="50" cy="50" r="32"/><path d="M28 72 72 28"/>',
  rev: '<path d="M20 38h52M56 20l18 18-18 18M80 64H28M44 46 26 64l18 18"/>',
  back: '<path d="M62 22 34 50l28 28"/>',
  sound: '<path d="M20 40v20h14l20 16V24L34 40ZM68 36c8 8 8 20 0 28M80 26c14 14 14 34 0 48"/>',
  mute: '<path d="M20 40v20h14l20 16V24L34 40ZM68 40l20 20M88 40 68 60"/>',
};

const settings = {
  name: '',
  rivals: 2,
  sound: true,
  ...(await host.storage.get('settings')),
};
let stats = { played: 0, won: 0, streak: 0, best: 0, ...(await host.storage.get('stats')) };
let savedTable = await host.storage.get('solo');
let lastRoom = await host.storage.get('room');

let session = null;
let view = null;
let pile = [];
let choosing = null; // the wild card waiting for a colour
let reactedAt = 0;

document.documentElement.lang = lang;
setMuted(!settings.sound);
const saveSettings = () => host.storage.set('settings', settings);

// ---- pieces ----

function svg(inner, className) {
  const el = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  el.setAttribute('viewBox', '0 0 100 100');
  el.setAttribute('aria-hidden', 'true');
  el.setAttribute('class', className);
  el.innerHTML = inner; // only the constants above
  return el;
}

function element(tag, className, text) {
  const el = document.createElement(tag);
  if (className) el.className = className;
  if (text !== undefined) el.textContent = text;
  return el;
}

function cardMark(card, className) {
  if (ICONS[card.kind]) return svg(ICONS[card.kind], `${className} line`);
  const text = { draw2: '+2', wild4: '+4', wild: '' }[card.kind] ?? String(card.value);
  return element('span', className, text);
}

/** Every colour has its own shape behind the number, so colours are never the only clue. */
function cardEl(card, tag = 'div') {
  const el = element(tag, 'card');
  if (card.color === null) {
    el.classList.add('wild');
    const four = element('span', 'four');
    SHAPES.forEach((shape, i) => {
      const part = svg(shape, 'shape');
      part.style.fill = COLOURS[i];
      four.append(part);
    });
    el.append(four);
  } else {
    el.style.setProperty('--card', COLOURS[card.color]);
    el.append(svg(SHAPES[card.color], 'shape'));
  }
  el.append(cardMark(card, 'corner'), cardMark(card, 'face'));
  if (tag === 'button') el.type = 'button';
  el.setAttribute('aria-label', cardName(card));
  return el;
}

function cardBack() {
  return element('div', 'card back');
}

function show(screen) {
  for (const id of ['home', 'table', 'lobby']) $(id).hidden = id !== screen;
}

let toastTimer = 0;
function toast(text, sticky = false) {
  clearTimeout(toastTimer);
  $('toast').hidden = !text;
  $('toast').textContent = text ?? '';
  if (text && !sticky) toastTimer = setTimeout(() => toast(null), 3200);
}

/** The whole table takes the colour in play; a new one spreads out from the pile. */
let tableColour = null;
function paintTable(colour, spread) {
  if (colour === tableColour) return;
  tableColour = colour;
  const felt = $('felt');
  const wash = element('div', `wash c${colour}`);
  document.querySelector('meta[name=theme-color]').content = [
    '#7a2c06',
    '#07444e',
    '#352080',
    '#701838',
  ][colour];
  const done = () => {
    while (felt.firstChild !== wash && felt.firstChild) felt.firstChild.remove();
  };
  felt.append(wash);
  if (!spread || calm()) return done();
  const box = $('pile').getBoundingClientRect();
  const at = `${box.left + box.width / 2}px ${box.top + box.height / 2}px`;
  wash.animate([{ clipPath: `circle(0 at ${at})` }, { clipPath: `circle(120vmax at ${at})` }], {
    duration: 650,
    easing: 'ease-out',
  }).onfinish = done;
}

// ---- home ----

function goHome(message) {
  session?.leave();
  session = null;
  view = null;
  queue.length = 0;
  closePicker();
  show('home');
  paintTable(2, false);
  toast(message ?? null);
  $('name').value = settings.name;
  $('solo').textContent = isValidTable(savedTable) ? t.continueBots : t.playBots;
  $('resume').hidden = !lastRoom;
  if (lastRoom) $('resume').textContent = t.back(lastRoom.code);
  $('stats').textContent = stats.played > 0 ? t.stats(stats) : '';
  $('rivals').replaceChildren(
    ...[1, 2, 3, 4, 5].map((n) => {
      const b = element('button', '', String(n));
      b.type = 'button';
      b.setAttribute('role', 'radio');
      b.setAttribute('aria-checked', String(n === settings.rivals));
      b.addEventListener('click', () => {
        settings.rivals = n;
        savedTable = null;
        host.storage.delete('solo');
        saveSettings();
        goHome();
      });
      return b;
    }),
  );
}

function readName() {
  settings.name = cleanName($('name').value);
  saveSettings();
  return settings.name || t.player;
}

function playSolo() {
  unlockAudio();
  const name = readName();
  resetTable();
  session = soloSession({
    saved: savedTable,
    name,
    bots: settings.rivals,
    onState: receive,
    save(table) {
      savedTable = table;
      if (table) host.storage.set('solo', table);
      else host.storage.delete('solo');
    },
  });
  session.begin();
}

function forgetRoom() {
  lastRoom = null;
  host.storage.delete('room');
}

function playRoom(code) {
  unlockAudio();
  const name = readName();
  resetTable();
  toast(t.connecting, true);
  session = roomSession({
    code,
    token: lastRoom?.code === code ? lastRoom.token : null,
    name,
    onState: receive,
    onJoined(room) {
      lastRoom = room;
      host.storage.set('room', room);
    },
    onLink: (up) => (up ? toast(null) : toast(t.reconnecting, true)),
    onNo(reason) {
      if (reason === 'too-late') toast(t.errors[reason]);
    },
    onEnd(reason) {
      session = null;
      if (reason !== 'offline' && reason !== 'elsewhere') forgetRoom();
      goHome(t.errors[reason] ?? t.errors.offline);
    },
  });
}

function resetTable() {
  session?.leave();
  view = null;
  pile = [];
  queue.length = 0;
}

// ---- states arrive one by one; what happened is shown before the new table ----

const queue = [];
let working = false;

async function receive(state) {
  queue.push(state);
  if (working) return;
  working = true;
  while (queue.length > 0) {
    const next = queue.shift();
    const current = session;
    // behind (the app was in the background): skip to the end
    if (queue.length < 4 && !document.hidden) await showEvents(next);
    else pile = [];
    if (session === current && session) render(next);
  }
  working = false;
}

const playerBox = (p) =>
  (p === view?.game?.me
    ? $('hand')
    : (document.querySelector(`[data-p="${p}"]`) ?? $('pile'))
  ).getBoundingClientRect();

const countEl = (p) => document.querySelector(`[data-p="${p}"] .count`);
function bump(p, by) {
  const el = countEl(p);
  if (el) el.textContent = String(Math.max(0, Number(el.textContent) + by));
}

async function showEvents({ view: next, events }) {
  for (const event of events) {
    const { game } = next;
    const name = game.players[event.p].name;
    const mine = event.p === game.me;
    if (event.e === 'start') await deal(next);
    else if (event.e === 'play') await showPlay(event, game, mine, name);
    else if (event.e === 'draw') await showDraw(event, mine, name);
    else if (event.e === 'call') {
      shout(t.call, {
        size: 0.55,
        near: mine ? $('status').getBoundingClientRect() : playerBox(event.p),
      });
      sound('call');
    } else if (event.e === 'caught') {
      shout(t.caught, { sub: name });
      sound('caught');
      if (mine) buzz([60, 40, 120]);
      await wait(calm() ? 0 : 500);
    } else if (event.e === 'react') {
      floatEmoji(
        REACTIONS[event.r],
        mine ? $('react').getBoundingClientRect() : playerBox(event.p),
      );
    } else if (event.e === 'win') await showWin(event, mine, name);
  }
}

async function deal(next) {
  view = next;
  pile = [];
  render({
    view: { ...next, game: { ...next.game, hand: [], playable: [] } },
    code: session?.code,
  });
  if (calm()) return;
  const from = $('deck').getBoundingClientRect();
  const flights = [];
  for (let round = 0; round < 3; round++) {
    for (let p = 0; p < next.game.players.length; p++) {
      flights.push(fly(cardBack(), from, playerBox(p), { ms: 260 }));
      sound('draw');
      await wait(45);
    }
  }
  await Promise.all(flights);
}

async function showPlay(event, game, mine, name) {
  const { card } = event;
  $('log').textContent = t.logPlay(name, cardName(card));
  const held = mine && document.querySelector(`[data-card="${card.id}"]`);
  const from = held ? held.getBoundingClientRect() : playerBox(event.p);
  if (held) held.style.visibility = 'hidden';
  bump(event.p, -1);
  const rot = Math.round(Math.random() * 24 - 12);
  await fly(cardEl(card), from, $('pile').getBoundingClientRect(), {
    ms: mine ? 230 : 340,
    spin: rot,
    scale: mine ? 1 : 0.5,
  });
  dropOnPile(card, rot);
  sound('land');
  paintTable(event.color, true);
  const victim = event.skipped === null ? '' : game.players[event.skipped].name;
  if (event.stack > 0) {
    shout(t.draws(event.stack), { size: 0.9 + event.stack / 8 });
    sound('stack', event.stack);
    shake(event.stack);
    buzz(20 * event.stack);
    $('stack').hidden = false;
    $('stack').textContent = t.draws(event.stack);
    await wait(420);
  } else if (card.kind === 'wild4') {
    shout(t.draws(4), { sub: victim, size: 1.5 });
    sound('slam');
    shake(8);
    buzz(120);
    await wait(420);
  } else if (event.reversed) {
    shout(t.reverse, { sub: victim, size: 0.8 });
    sound('reverse');
    $('dir').classList.toggle('back', game.dir < 0);
    await wait(260);
  } else if (event.skipped !== null) {
    shout(t.skip, { sub: victim, size: 0.8 });
    sound('skip');
    await wait(260);
  } else if (card.kind === 'wild') sound('wild');
}

async function showDraw(event, mine, name) {
  $('log').textContent = t.logDraw(name, event.n);
  const from = $('deck').getBoundingClientRect();
  if (event.why === 'stack') {
    shout(t.draws(event.n), {
      sub: name,
      size: 1 + event.n / 8,
      near: mine ? null : playerBox(event.p),
    });
    sound('slam');
    if (mine) {
      shake(event.n);
      buzz([80, 40, 80]);
    }
    $('stack').hidden = true;
  }
  const flights = [];
  const shown = Math.min(event.n, 10);
  for (let i = 0; i < shown; i++) {
    const el = event.cards ? cardEl(event.cards[i]) : cardBack();
    flights.push(fly(el, from, playerBox(event.p), { ms: 300 }));
    sound('draw');
    bump(event.p, i === shown - 1 ? event.n - shown + 1 : 1);
    if (!calm()) await wait(80);
  }
  await Promise.all(flights);
}

async function showWin(event, mine, name) {
  if (view.game?.me >= 0) {
    const streak = mine ? stats.streak + 1 : 0;
    stats = {
      played: stats.played + 1,
      won: stats.won + (mine ? 1 : 0),
      streak,
      best: Math.max(stats.best, streak),
    };
    host.storage.set('stats', stats);
  }
  lastPoints = event.points;
  shout(mine ? t.youWin : t.wins(name), {
    sub: mine && stats.streak > 1 ? t.streak(stats.streak) : '',
    size: 0.75,
  });
  sound(mine ? 'win' : 'lose');
  if (mine) {
    confetti([...COLOURS, '#ffd23f']);
    buzz([60, 40, 60, 40, 200]);
  }
  await wait(calm() ? 600 : 1300);
}
let lastPoints = null;

function dropOnPile(card, rot) {
  if (pile.at(-1)?.card.id === card.id) return;
  pile = [...pile.slice(-3), { card, rot }];
  renderPile();
}

// ---- drawing the table ----

function renderPile() {
  for (const old of $('pile').querySelectorAll('.card')) old.remove();
  $('pile').append(
    ...pile.map(({ card, rot }) => {
      const el = cardEl(card);
      el.style.transform = `rotate(${rot}deg)`;
      return el;
    }),
  );
}

function render(state) {
  const before = view;
  view = state.view;
  const { game } = view;
  if (!game || game.winner !== null) return renderLobby(state.code);
  show('table');
  $('room-code').textContent = state.code ?? '';
  paintTable(game.color, before?.game != null);
  if (pile.at(-1)?.card.id !== game.top.id) pile = [{ card: game.top, rot: -4 }];
  renderPile();

  const n = game.players.length;
  const others =
    game.me < 0
      ? game.players.map((_, i) => i)
      : Array.from({ length: n - 1 }, (_, k) => (game.me + 1 + k) % n);
  $('rivals-row').replaceChildren(...others.map((p) => playerEl(game, p)));
  $('dir').classList.toggle('back', game.dir < 0);
  $('stack').hidden = game.stack === 0;
  $('stack').textContent = t.draws(game.stack);

  const myTurn = game.turn === game.me;
  if (myTurn && !(before?.game?.turn === game.me && before.game.winner === null)) {
    sound('turn');
    buzz(30);
  }
  $('table').classList.toggle('my-turn', myTurn);
  $('status').textContent = statusText(game, myTurn);
  $('deck').disabled = !myTurn || game.drawn !== null;
  $('deck').classList.toggle('hint', myTurn && game.playable.length === 0);
  $('keep').hidden = !(myTurn && game.drawn !== null);
  renderTime(game, myTurn);

  const mine = game.players[game.me];
  const call = $('call');
  const about = mine?.count === 2 && myTurn && game.playable.length > 0;
  call.hidden = !mine || mine.called || !(about || mine.exposed);
  call.classList.toggle('urgent', mine?.exposed ?? false);
  $('react').hidden = game.me < 0;
  if (choosing !== null && !(myTurn && game.playable.includes(choosing))) closePicker();
  renderHand(game, myTurn);
}

function statusText(game, myTurn) {
  if (game.me < 0) return t.watching;
  if (!myTurn) return t.turnOf(game.players[game.turn].name);
  if (game.stack > 0) {
    return game.playable.length > 0 ? t.canStack(game.stack) : t.mustTake(game.stack);
  }
  if (game.drawn !== null) return t.drawn;
  return game.playable.length > 0 ? t.yourTurn : t.noCard;
}

function timeBar(el, game) {
  const bar = el.firstElementChild ?? el.appendChild(element('span'));
  const share = game.left / game.turnMs;
  bar.getAnimations().forEach((a) => a.cancel());
  bar.animate([{ transform: `scaleX(${share})` }, { transform: 'scaleX(0)' }], {
    duration: game.left,
    fill: 'forwards',
  });
}

function renderTime(game, myTurn) {
  $('time').hidden = !(myTurn && game.left !== null);
  if (!$('time').hidden) timeBar($('time'), game);
}

function playerEl(game, p) {
  const player = game.players[p];
  const el = element('div', 'player');
  el.dataset.p = String(p);
  el.classList.toggle('turn', game.turn === p);
  el.classList.toggle('away', player.away);
  el.append(element('span', 'who', player.name));
  const cards = element('span', 'cards');
  cards.append(element('b', 'count', String(player.count)));
  el.append(cards);
  if (player.count === 1 && player.called) el.append(element('span', 'said', t.call));
  if (game.turn === p && game.left !== null) {
    const time = element('div', 'time');
    el.append(time);
    timeBar(time, game);
  }
  if (player.exposed && game.me >= 0) {
    const b = element('button', 'btn catch', t.catchIt);
    b.type = 'button';
    b.addEventListener('click', () => session.send({ type: 'catch', p }));
    el.append(b);
    if (!view.alarmed) sound('alarm');
    view.alarmed = true;
  }
  return el;
}

const order = (c) => (c.color ?? 9) * 100 + (c.kind === 'num' ? c.value : 20 + c.kind.length);

function renderHand(game, myTurn) {
  const hand = $('hand');
  const cards = game.hand.slice().sort((a, b) => order(a) - order(b) || a.id - b.id);
  const perRow = cards.length > 9 ? Math.ceil(cards.length / (cards.length > 20 ? 3 : 2)) : 9;
  const rows = [];
  for (let i = 0; i < cards.length; i += perRow) rows.push(cards.slice(i, i + perRow));
  hand.classList.toggle('crowded', rows.length > 1);
  hand.replaceChildren(
    ...rows.map((row) => {
      const line = element('div', 'fan');
      line.style.setProperty('--n', String(row.length));
      line.append(
        ...row.map((card, i) => {
          const el = cardEl(card, 'button');
          const off = i - (row.length - 1) / 2;
          el.dataset.card = String(card.id);
          el.style.setProperty('--off', String(off));
          const fits = game.playable.includes(card.id);
          el.classList.toggle('fits', fits);
          el.classList.toggle('dull', myTurn && !fits);
          el.classList.toggle('chosen', card.id === choosing);
          el.addEventListener('click', () => tapCard(card, fits, el));
          return el;
        }),
      );
      return line;
    }),
  );
}

// ---- playing ----

function tapCard(card, fits, el) {
  if (view.game.turn !== view.game.me || working) return;
  if (!fits) {
    sound('no');
    el.animate(
      [0, -5, 5, -3, 0].map((x) => ({ translate: `${x}px` })),
      { duration: 220 },
    );
    toast(t.noFit);
    return;
  }
  if (card.color === null) return openPicker(card);
  closePicker();
  session.send({ type: 'play', card: card.id });
}

function openPicker(card) {
  choosing = card.id;
  $('picker').hidden = false;
  for (const el of document.querySelectorAll('[data-card]')) {
    el.classList.toggle('chosen', el.dataset.card === String(card.id));
  }
  $('swatches').firstElementChild.focus({ preventScroll: true });
}

function closePicker() {
  choosing = null;
  $('picker').hidden = true;
  document.querySelector('.card.chosen')?.classList.remove('chosen');
}

$('swatches').append(
  ...t.colours.map((name, colour) => {
    const b = element('button', 'swatch');
    b.type = 'button';
    b.style.background = COLOURS[colour];
    b.setAttribute('aria-label', name);
    b.append(svg(SHAPES[colour], 'shape'));
    b.addEventListener('click', () => {
      const card = choosing;
      closePicker();
      if (card !== null) session.send({ type: 'play', card, color: colour });
    });
    return b;
  }),
);
$('picker-cancel').addEventListener('click', closePicker);
$('deck').addEventListener('click', () => {
  if (!working) session.send({ type: 'draw' });
});
$('keep').addEventListener('click', () => session.send({ type: 'pass' }));
$('call').addEventListener('click', () => session.send({ type: 'call' }));

function toggleReactions(open) {
  $('reactions').hidden = !open;
  $('react').setAttribute('aria-expanded', String(open));
}
$('react').addEventListener('click', () => toggleReactions($('reactions').hidden));
$('reactions').append(
  ...REACTIONS.map((emoji, r) => {
    const b = element('button', 'icon-btn', emoji);
    b.type = 'button';
    b.addEventListener('click', () => {
      toggleReactions(false);
      if (Date.now() - reactedAt < 1000) return;
      reactedAt = Date.now();
      session.send({ type: 'react', r });
    });
    return b;
  }),
);

// ---- the room between rounds ----

function renderLobby(code) {
  const { game, seats, host: hostSeat, you } = view;
  const over = game !== null;
  const iAmHost = hostSeat === you;
  show('lobby');
  closePicker();
  const winner = over ? game.players[game.winner].name : '';
  $('lobby-title').textContent = !over
    ? t.lobby
    : game.winner === game.me
      ? t.youWin
      : t.wins(winner);
  $('lobby-note').textContent = !over
    ? t.lobbyNote
    : lastPoints === null
      ? ''
      : t.points(lastPoints);
  $('invite').hidden = code === null;
  $('invite').classList.toggle('small', over);
  $('big-code').textContent = code ?? '';
  $('seats').replaceChildren(
    ...seats
      .slice()
      .sort((a, b) => (over ? b.wins - a.wins : 0))
      .map((seat) => {
        const li = element('li');
        li.append(element('b', '', seat.name));
        const notes = [seat.id === you && t.you, seat.bot && t.bot, seat.away && t.away];
        li.append(element('span', 'quiet', notes.filter(Boolean).join(', ')));
        if (over) li.append(element('strong', 'wins', String(seat.wins)));
        if (iAmHost && code !== null && seat.id !== you) {
          const b = element('button', 'icon-btn', '×');
          b.type = 'button';
          b.setAttribute('aria-label', t.remove(seat.name));
          b.addEventListener('click', () => session.send({ type: 'remove', seat: seat.id }));
          li.append(b);
        }
        return li;
      }),
  );
  const ready = seats.filter((s) => !s.away).length;
  $('add-bot').hidden = !(iAmHost && code !== null && seats.length < 6);
  $('start').hidden = !iAmHost;
  $('start').disabled = ready < 2;
  $('start').textContent = over ? t.again : t.start;
  const hostName = seats.find((s) => s.id === hostSeat)?.name ?? '';
  $('waiting').textContent = !iAmHost ? t.waitHost(hostName) : ready < 2 ? t.needTwo : '';
  $('lobby-leave').textContent = code === null ? t.exitSolo : t.exit;
}

$('add-bot').addEventListener('click', () => session.send({ type: 'addBot' }));
$('start').addEventListener('click', () => {
  unlockAudio();
  session.send({ type: 'start' });
});
$('share').addEventListener('click', async () => {
  const link = inviteLink(session.code);
  try {
    if (navigator.share)
      await navigator.share({ title: 'Last Card', text: t.inviteText, url: link });
    else {
      await navigator.clipboard.writeText(link);
      $('share-note').textContent = t.copied;
    }
  } catch (error) {
    if (error.name !== 'AbortError') $('share-note').textContent = t.copyThis(link);
  }
});

function exit() {
  if (session?.code) forgetRoom();
  goHome();
}
$('lobby-leave').addEventListener('click', exit);

// confirm() does nothing in the launcher: leaving a room takes a second tap. A game against bots is kept.
let leaveAsked = 0;
$('leave').addEventListener('click', () => {
  if (session?.code && Date.now() - leaveAsked > 3000) {
    leaveAsked = Date.now();
    toast(t.leaveAgain);
    return;
  }
  exit();
});

function renderSound() {
  $('sound').replaceChildren(svg(ICONS[settings.sound ? 'sound' : 'mute'], 'line'));
  $('sound').setAttribute('aria-label', settings.sound ? t.soundOn : t.soundOff);
}
$('sound').addEventListener('click', () => {
  settings.sound = !settings.sound;
  setMuted(!settings.sound);
  unlockAudio();
  saveSettings();
  renderSound();
});

// ---- start ----

for (const el of document.querySelectorAll('[data-t]')) el.textContent = t[el.dataset.t];
$('rules').append(...t.rules.map((rule) => element('li', '', rule)));
$('name').placeholder = t.player;
$('code').placeholder = t.codeHint;
$('code').setAttribute('aria-label', t.codeLabel);
$('deck').setAttribute('aria-label', t.deck);
$('react').setAttribute('aria-label', t.react);
$('leave').setAttribute('aria-label', t.leave);
$('leave').append(svg(ICONS.back, 'line'));
renderSound();
$('hero').append(
  ...[
    { color: 0, kind: 'num', value: 7 },
    { color: 1, kind: 'draw2' },
    { color: 3, kind: 'draw2' },
    { color: null, kind: 'wild4' },
  ].map((card) => cardEl(card)),
);

$('solo').addEventListener('click', playSolo);
$('create').addEventListener('click', () => playRoom(null));
$('resume').addEventListener('click', () => playRoom(lastRoom.code));
$('join').addEventListener('submit', (event) => {
  event.preventDefault();
  const code = $('code').value.trim().toUpperCase();
  if (code.length === 5) playRoom(code);
  else toast(t.errors.code);
});

const back = () => session?.wake?.();
host.on('resume', back);
document.addEventListener('visibilitychange', () => document.hidden || back());

goHome();
const invited = new URLSearchParams(location.search).get('room');
if (invited) $('code').value = invited.slice(0, 5).toUpperCase();
