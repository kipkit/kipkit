import {
  closePicker,
  render,
  resetBoard,
  setUpBoard,
  settle,
  showEvents,
  translateBoard,
} from './board.js';
import { buzz, calm, confetti, setMuted, shout, sound, unlockAudio, wait } from './fx.js';
import { host } from './kipkit-sdk/index.js';
import { COLOURS, avatar, cardEl, element, icon } from './pieces.js';
import { stateQueue } from './queue.js';
import { inviteLink, roomSession, soloSession } from './session.js';
import { cleanName, isValidTable } from './table.js';
import { lang, setLang, t } from './text.js';

const $ = (id) => document.getElementById(id);
const settings = {
  name: '',
  rivals: 3,
  sound: true,
  lang: null,
  ...(await host.storage.get('settings')),
};
let stats = { played: 0, won: 0, streak: 0, best: 0, ...(await host.storage.get('stats')) };
let savedTable = await host.storage.get('solo');
let lastRoom = await host.storage.get('room');
let session = null;
let lastPoints = null;

const saveSettings = () => host.storage.set('settings', settings);
const queue = stateQueue({ show: showEvents, render: renderState, onIdle: settle });

function show(screen) {
  for (const id of ['home', 'table', 'lobby']) $(id).hidden = id !== screen;
}

let toastTimer = 0;
function toast(text, sticky = false) {
  clearTimeout(toastTimer);
  $('toast').hidden = !text;
  $('toast').textContent = text ?? '';
  if (text && !sticky) toastTimer = setTimeout(() => toast(null), 2600);
}

function renderState(state) {
  if (!session) return;
  if (!state.view.game || state.view.game.winner !== null) {
    renderLobby(state);
    return;
  }
  showTable();
  render(state);
}

function showTable() {
  show('table');
  $('room-code').textContent = session?.code ?? '';
}

async function celebrate(event, mine, name) {
  const streak = mine ? stats.streak + 1 : 0;
  stats = {
    played: stats.played + 1,
    won: stats.won + (mine ? 1 : 0),
    streak,
    best: Math.max(stats.best, streak),
  };
  host.storage.set('stats', stats);
  lastPoints = event.points;
  shout(mine ? t.youWin : t.wins(name), {
    sub: mine && streak > 1 ? t.streak(streak) : '',
    size: 0.75,
  });
  sound(mine ? 'win' : 'lose');
  if (mine) {
    confetti(COLOURS);
    buzz([60, 40, 60, 40, 200]);
  }
  await wait(calm() ? 600 : 1500);
}

function goHome(message) {
  session?.leave();
  session = null;
  queue.clear();
  closePicker();
  show('home');
  toast(message ?? null);
  $('name').value = settings.name;
  $('solo').textContent = isValidTable(savedTable) ? t.continueBots : t.playBots;
  $('resume').hidden = !lastRoom;
  if (lastRoom) $('resume').textContent = t.back(lastRoom.code);
  $('stats').textContent = stats.played > 0 ? t.stats(stats) : '';
  for (const b of $('rivals').children) {
    b.setAttribute('aria-checked', String(Number(b.textContent) === settings.rivals));
  }
}

function chooseRivals(n) {
  settings.rivals = n;
  savedTable = null;
  host.storage.delete('solo');
  saveSettings();
  goHome();
}

function startSession(create) {
  settings.name = cleanName($('name').value);
  saveSettings();
  session?.leave();
  queue.clear();
  resetBoard();
  const mine = create(settings.name || t.player, (state) => {
    if (session === null || session === mine) queue.push(state);
  });
  session = mine;
}

function playSolo() {
  startSession((name, onState) =>
    soloSession({
      saved: savedTable,
      name,
      bots: settings.rivals,
      onState,
      save(table) {
        savedTable = table;
        if (table) host.storage.set('solo', table);
        else host.storage.delete('solo');
      },
    }),
  );
  showTable();
  session.begin();
}

function forgetRoom() {
  lastRoom = null;
  host.storage.delete('room');
}

function playRoom(code) {
  toast(t.connecting, true);
  startSession((name, onState) =>
    roomSession({
      code,
      token: lastRoom?.code === code ? lastRoom.token : null,
      name,
      onState,
      onJoined(room) {
        lastRoom = room;
        host.storage.set('room', room);
      },
      onLink: (isUp) => (isUp ? toast(null) : toast(t.reconnecting, true)),
      onNo(reason) {
        if (reason === 'too-late') toast(t.errors[reason]);
      },
      onEnd(reason) {
        session = null;
        if (reason !== 'offline' && reason !== 'elsewhere') forgetRoom();
        goHome(t.errors[reason] ?? t.errors.offline);
      },
    }),
  );
}

function renderLobby({ view }) {
  const { game, seats, host: hostSeat, you } = view;
  const { code } = session;
  const isOver = game !== null;
  const iAmHost = hostSeat === you;
  show('lobby');
  closePicker();
  $('lobby-title').textContent = isOver ? winnerText(game) : t.lobby;
  $('lobby-note').textContent = isOver
    ? lastPoints === null
      ? ''
      : t.points(lastPoints)
    : t.lobbyNote;
  $('invite').hidden = code === null;
  $('invite').classList.toggle('small', isOver);
  $('big-code').textContent = code ?? '';
  const canRemove = iAmHost && code !== null;
  const ranked = isOver ? seats.slice().sort((a, b) => b.wins - a.wins) : seats;
  $('seats').replaceChildren(...ranked.map((seat) => lobbySeat(seat, { you, isOver, canRemove })));

  const ready = seats.filter((s) => !s.away).length;
  $('add-bot').hidden = !(canRemove && seats.length < 6);
  $('start').hidden = !iAmHost;
  $('start').disabled = ready < 2;
  $('start').textContent = isOver ? t.again : t.start;
  const hostName = seats.find((s) => s.id === hostSeat)?.name ?? '';
  const needs = ready < 2 ? t.needTwo : '';
  $('waiting').textContent = iAmHost ? needs : t.waitHost(hostName);
  $('lobby-leave').textContent = code === null ? t.exitSolo : t.exit;
}

const winnerText = (game) =>
  game.winner === game.me ? t.youWin : t.wins(game.players[game.winner].name);

function lobbySeat(seat, { you, isOver, canRemove }) {
  const li = element('li');
  const notes = [seat.id === you && t.you, seat.bot && t.bot, seat.away && t.away].filter(Boolean);
  li.append(
    avatar(seat.id),
    element('b', '', seat.name),
    element('span', 'quiet', notes.join(', ')),
  );
  if (isOver) li.append(element('strong', 'wins', String(seat.wins)));
  if (canRemove && seat.id !== you) {
    const b = element('button', 'icon-btn', '×');
    b.setAttribute('aria-label', t.remove(seat.name));
    b.addEventListener('click', () => session.send({ type: 'remove', seat: seat.id }));
    li.append(b);
  }
  return li;
}

async function invite() {
  const link = inviteLink(session.code);
  try {
    if (navigator.share) await navigator.share({ title: t.title, text: t.inviteText, url: link });
    else {
      await navigator.clipboard.writeText(link);
      $('share-note').textContent = t.copied;
    }
  } catch (error) {
    if (error.name !== 'AbortError') $('share-note').textContent = t.copyThis(link);
  }
}

function exit() {
  if (session?.code) forgetRoom();
  goHome();
}

// confirm() does nothing in the launcher: leaving a room takes a second tap. A game against bots is kept.
let leaveAskedAt = 0;
function askToLeave() {
  if (session?.code && Date.now() - leaveAskedAt > 3000) {
    leaveAskedAt = Date.now();
    toast(t.leaveAgain);
    return;
  }
  exit();
}

function renderSound() {
  $('sound').replaceChildren(icon(settings.sound ? 'sound' : 'mute'));
  $('sound').setAttribute('aria-label', settings.sound ? t.soundOn : t.soundOff);
}

function translate() {
  document.title = t.title;
  for (const el of document.querySelectorAll('[data-t]')) el.textContent = t[el.dataset.t];
  $('rules').replaceChildren(...t.rules.map((rule) => element('li', '', rule)));
  $('name').placeholder = t.player;
  $('code').placeholder = t.codeHint;
  $('code').setAttribute('aria-label', t.codeLabel);
  $('leave').setAttribute('aria-label', t.leave);
  for (const b of $('lang').children) b.setAttribute('aria-checked', String(b.lang === lang));
  renderSound();
  translateBoard();
}

function buildHome() {
  $('leave').append(icon('back'));
  $('bulbs').append(...Array.from({ length: 13 }, () => element('i')));
  $('hero').append(
    ...[
      { color: 0, kind: 'num', value: 7 },
      { color: 1, kind: 'rev' },
      { color: 2, kind: 'draw2' },
      { color: 3, kind: 'num', value: 4 },
      { color: null, kind: 'wild4' },
    ].map((card) => cardEl(card)),
  );
  $('rivals').append(
    ...[1, 2, 3, 4, 5].map((n) => {
      const b = element('button', '', String(n));
      b.setAttribute('role', 'radio');
      b.addEventListener('click', () => chooseRivals(n));
      return b;
    }),
  );
}

function listen() {
  $('solo').addEventListener('click', playSolo);
  $('create').addEventListener('click', () => playRoom(null));
  $('resume').addEventListener('click', () => playRoom(lastRoom.code));
  $('join').addEventListener('submit', (event) => {
    event.preventDefault();
    const code = $('code').value.trim().toUpperCase();
    if (code.length === 5) playRoom(code);
    else toast(t.errors.code);
  });
  for (const b of $('lang').children) {
    b.addEventListener('click', () => {
      settings.lang = b.lang;
      settings.name = $('name').value;
      saveSettings();
      setLang(b.lang);
      translate();
      goHome();
    });
  }
  $('add-bot').addEventListener('click', () => session.send({ type: 'addBot' }));
  $('start').addEventListener('click', () => session.send({ type: 'start' }));
  $('share').addEventListener('click', invite);
  $('lobby-leave').addEventListener('click', exit);
  $('leave').addEventListener('click', askToLeave);
  $('sound').addEventListener('click', () => {
    settings.sound = !settings.sound;
    setMuted(!settings.sound);
    saveSettings();
    renderSound();
  });
  document.addEventListener('pointerup', unlockAudio);
  const comeBack = () => document.hidden || session?.check?.();
  for (const event of ['visibilitychange', 'focus', 'online', 'pageshow']) {
    (event === 'visibilitychange' ? document : window).addEventListener(event, comeBack);
  }
  host.on('resume', comeBack);
}

setLang(settings.lang);
setMuted(!settings.sound);
setUpBoard({
  send: (action) => session?.send(action),
  toast,
  isBusy: () => queue.busy,
  onWin: celebrate,
});
buildHome();
translate();
listen();
goHome();
const invited = new URLSearchParams(location.search).get('room');
if (invited) $('code').value = invited.slice(0, 5).toUpperCase();
