import { host } from './kipkit-sdk/index.js';
import {
  DEFAULT_SETTINGS,
  clampMinutes,
  dateKey,
  dayStreak,
  formatClock,
  logEntry,
  minutesByDay,
  progress,
  remaining,
  startBreak,
  startFocus,
  trimHistory,
} from './logic.js';

const ENDING_ID = 'focus-end';
const canNotify = host.has('schedule');
const $ = (id) => document.getElementById(id);
let settings = { ...DEFAULT_SETTINGS, ...(await host.storage.get('settings')) };
let history = (await host.storage.get('history')) ?? [];
let running = (await host.storage.get('running')) ?? null;
let round = (await host.storage.get('round')) ?? 1;

const say = (message) => {
  $('status').textContent = message;
};

async function persist() {
  await Promise.all([
    host.storage.set('settings', settings),
    host.storage.set('history', history),
    host.storage.set('running', running),
    host.storage.set('round', round),
  ]);
}

async function scheduleEnd(session) {
  if (!canNotify) return;
  try {
    await host.schedule({
      id: ENDING_ID,
      at: session.endsAt,
      title: session.phase === 'focus' ? 'Focus round done' : 'Break is over',
      body:
        session.phase === 'focus' ? 'Take a break. You earned it.' : 'Ready for the next round?',
    });
  } catch (error) {
    say(`No end notification: ${error.code ?? error.message}`);
  }
}

async function cancelEnd() {
  if (canNotify) await host.cancel(ENDING_ID).catch(() => {});
}

/** A round that ended (while open or while closed) is logged; a finished focus round moves on to its break, which waits for the user. */
async function finishIfDue(now) {
  if (!running || remaining(running, now) > 0) return;
  if (running.phase === 'focus') {
    history = trimHistory([...history, logEntry(running)]);
    round = running.round + 1;
    const finishedRound = running.round;
    running = null;
    $('label').value = '';
    say(`Round ${finishedRound} done. Start your break when you are ready.`);
    pendingBreakAfter = finishedRound;
  } else {
    running = null;
    say('Break over.');
  }
  await persist();
}

let pendingBreakAfter = null;

function renderStats(now) {
  const today = dateKey(new Date(now));
  const days = minutesByDay(history, today);
  const todayEntries = history.filter((entry) => entry.day === today);
  $('today-minutes').textContent = `${days[days.length - 1].minutes} min`;
  $('today-rounds').textContent =
    todayEntries.length === 0
      ? 'No rounds yet'
      : `${todayEntries.length} round${todayEntries.length === 1 ? '' : 's'}`;
  $('day-streak').textContent = String(dayStreak(history, today));
  const peak = Math.max(30, ...days.map((entry) => entry.minutes));
  $('chart').replaceChildren(
    ...days.map((entry) => {
      const column = document.createElement('div');
      const bar = document.createElement('div');
      bar.className = 'col';
      bar.style.height = `${Math.round((entry.minutes / peak) * 80)}px`;
      bar.title = `${entry.day}: ${entry.minutes} min`;
      column.append(
        bar,
        new Date(`${entry.day}T12:00:00`).toLocaleDateString(undefined, { weekday: 'narrow' }),
      );
      return column;
    }),
  );
  $('history').replaceChildren(
    ...(history.length === 0
      ? [
          Object.assign(document.createElement('p'), {
            className: 'empty',
            textContent: 'Finished rounds appear here.',
          }),
        ]
      : [...history]
          .reverse()
          .slice(0, 8)
          .map((entry) => {
            const card = document.createElement('div');
            card.className = 'card row';
            const text = document.createElement('div');
            text.className = 'grow';
            text.textContent = entry.label || 'Focus';
            const detail = document.createElement('span');
            detail.className = 'muted';
            detail.textContent = `${entry.minutes} min - ${new Date(entry.endedAt).toLocaleString(undefined, { weekday: 'short', hour: '2-digit', minute: '2-digit' })}`;
            card.append(text, detail);
            return card;
          })),
  );
}

function render() {
  const now = Date.now();
  if (running && remaining(running, now) > 0) {
    $('phase').textContent =
      running.phase === 'focus'
        ? `Focus - round ${running.round}${running.label ? ` - ${running.label}` : ''}`
        : running.label;
    $('clock').textContent = formatClock(remaining(running, now));
    $('progress').style.width = `${Math.round(progress(running, now) * 100)}%`;
    $('start').textContent = running.phase === 'focus' ? 'Stop' : 'Stop break';
    $('skip').hidden = running.phase === 'focus';
    document.title = `${formatClock(remaining(running, now))} - Focus Timer`;
  } else {
    const upcomingBreak = pendingBreakAfter !== null;
    $('phase').textContent = upcomingBreak
      ? `Round ${pendingBreakAfter} done`
      : `Ready - round ${round}`;
    $('clock').textContent = formatClock(
      (upcomingBreak ? settings.breakMin : settings.focusMin) * 60_000,
    );
    $('progress').style.width = '0%';
    $('start').textContent = upcomingBreak ? 'Start break' : 'Start focus';
    $('skip').hidden = !upcomingBreak;
    document.title = 'Focus Timer';
  }
  renderStats(now);
}

async function tick() {
  await finishIfDue(Date.now());
  render();
}

async function onStart() {
  const now = Date.now();
  if (running) {
    running = null;
    await cancelEnd();
    say('Stopped.');
  } else if (pendingBreakAfter !== null) {
    running = startBreak(now, settings, pendingBreakAfter);
    pendingBreakAfter = null;
    await scheduleEnd(running);
  } else {
    running = startFocus(now, settings, $('label').value, round);
    await scheduleEnd(running);
    say(
      canNotify
        ? 'Running. You can close the app: it will notify you.'
        : 'Running. Keep this page open.',
    );
  }
  await persist();
  render();
}

$('start').addEventListener('click', onStart);
$('skip').addEventListener('click', async () => {
  pendingBreakAfter = null;
  await cancelEnd();
  running = null;
  say('Break skipped.');
  await persist();
  render();
});

function readSettings() {
  settings = {
    ...settings,
    focusMin: clampMinutes($('focus-min').value, DEFAULT_SETTINGS.focusMin, 180),
    breakMin: clampMinutes($('break-min').value, DEFAULT_SETTINGS.breakMin, 60),
    longBreakMin: clampMinutes($('long-min').value, DEFAULT_SETTINGS.longBreakMin, 90),
  };
}

$('settings').addEventListener('change', async () => {
  readSettings();
  await persist();
  render();
});

$('focus-min').value = settings.focusMin;
$('break-min').value = settings.breakMin;
$('long-min').value = settings.longBreakMin;

if (running?.phase === 'focus' && remaining(running, Date.now()) <= 0)
  say('A round finished while the app was closed.');
await finishIfDue(Date.now());
setInterval(tick, 500);
host.on('resume', tick);
render();
