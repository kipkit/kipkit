// Pure timer maths. A running round is { phase: "focus" | "break", endsAt, startedAt, label, round }; times are epoch ms.

export const DEFAULT_SETTINGS = {
  focusMin: 25,
  breakMin: 5,
  longBreakMin: 15,
  roundsBeforeLong: 4,
};

const MINUTE_MS = 60_000;
const DAY_MS = 86_400_000;

export function clampMinutes(value, fallback, max) {
  const number = Math.round(Number(value));
  return Number.isFinite(number) && number >= 1 ? Math.min(number, max) : fallback;
}

export function dateKey(date) {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

export function addDays(key, days) {
  const [year, month, day] = key.split('-').map(Number);
  return dateKey(new Date(new Date(year, month - 1, day, 12).getTime() + days * DAY_MS));
}

/** "25:00"; rounds up, so the display never shows 00:00 while time is left. */
export function formatClock(ms) {
  const seconds = Math.max(0, Math.ceil(ms / 1000));
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
}

export function startFocus(now, settings, label, round) {
  return {
    phase: 'focus',
    startedAt: now,
    endsAt: now + settings.focusMin * MINUTE_MS,
    label: label.trim().slice(0, 40),
    round,
  };
}

/** After a focus round: a break, long every [roundsBeforeLong] rounds. After a break: the next round starts when the user says so. */
export function startBreak(now, settings, finishedRound) {
  const long = finishedRound % settings.roundsBeforeLong === 0;
  const minutes = long ? settings.longBreakMin : settings.breakMin;
  return {
    phase: 'break',
    startedAt: now,
    endsAt: now + minutes * MINUTE_MS,
    label: long ? 'Long break' : 'Break',
    round: finishedRound,
  };
}

export function remaining(running, now) {
  return Math.max(0, running.endsAt - now);
}

export function progress(running, now) {
  const total = running.endsAt - running.startedAt;
  return total <= 0 ? 1 : Math.min(1, Math.max(0, (now - running.startedAt) / total));
}

/** The history entry of a finished focus round. */
export function logEntry(running) {
  return {
    day: dateKey(new Date(running.endsAt)),
    minutes: Math.round((running.endsAt - running.startedAt) / MINUTE_MS),
    label: running.label,
    endedAt: running.endsAt,
  };
}

/** Minutes of focus for each of the last [count] days, oldest first. */
export function minutesByDay(history, todayKey, count = 7) {
  return Array.from({ length: count }, (_, index) => {
    const day = addDays(todayKey, index - count + 1);
    return {
      day,
      minutes: history
        .filter((entry) => entry.day === day)
        .reduce((sum, entry) => sum + entry.minutes, 0),
    };
  });
}

/** Consecutive days with at least one round, ending today (or yesterday if today has none yet). */
export function dayStreak(history, todayKey) {
  const days = new Set(history.map((entry) => entry.day));
  let cursor = days.has(todayKey) ? todayKey : addDays(todayKey, -1);
  let streak = 0;
  while (days.has(cursor)) {
    streak += 1;
    cursor = addDays(cursor, -1);
  }
  return streak;
}

/** Keeps the history bounded: the newest [limit] rounds. */
export function trimHistory(history, limit = 500) {
  return history.length > limit ? history.slice(history.length - limit) : history;
}
