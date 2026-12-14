// Pure habit maths: dates are local "YYYY-MM-DD" keys, so streaks follow the user's own calendar days.

const DAY_MS = 86_400_000;

export function dateKey(date) {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

/** Noon avoids daylight-saving edges when adding whole days. */
function parseKey(key) {
  const [year, month, day] = key.split('-').map(Number);
  return new Date(year, month - 1, day, 12);
}

export function addDays(key, days) {
  return dateKey(new Date(parseKey(key).getTime() + days * DAY_MS));
}

/** Consecutive done days ending today, or yesterday when today is still open (the streak is alive until the day ends). */
export function currentStreak(done, todayKey) {
  const days = new Set(done);
  let cursor = days.has(todayKey) ? todayKey : addDays(todayKey, -1);
  let count = 0;
  while (days.has(cursor)) {
    count += 1;
    cursor = addDays(cursor, -1);
  }
  return count;
}

export function bestStreak(done) {
  const sorted = [...new Set(done)].sort();
  let best = 0;
  let run = 0;
  let previous = null;
  for (const key of sorted) {
    run = previous !== null && addDays(previous, 1) === key ? run + 1 : 1;
    best = Math.max(best, run);
    previous = key;
  }
  return best;
}

/** Share of the last `days` days (not before the habit existed) that were done, from 0 to 1. */
export function completionRate(done, todayKey, createdKey, days = 30) {
  const doneDays = new Set(done);
  let possible = 0;
  let hit = 0;
  for (let back = 0; back < days; back += 1) {
    const key = addDays(todayKey, -back);
    if (key < createdKey) break;
    possible += 1;
    if (doneDays.has(key)) hit += 1;
  }
  return possible === 0 ? 0 : hit / possible;
}

/** The last `count` day keys, oldest first, ending today. */
export function lastDays(todayKey, count) {
  return Array.from({ length: count }, (_, index) => addDays(todayKey, index - count + 1));
}

export function toggleDone(done, key) {
  return done.includes(key) ? done.filter((entry) => entry !== key) : [...done, key].sort();
}

export function newHabit(name, todayKey) {
  const id = `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 5)}`;
  return { id, name: name.trim().slice(0, 60), createdAt: todayKey, reminder: null, done: [] };
}

/** `host.schedule` call for a daily reminder at "HH:MM" local time; the id is stable so it replaces the old one. */
export function reminderFor(habit, todayKey) {
  return {
    id: `habit-${habit.id}`,
    at: `${todayKey}T${habit.reminder}:00`,
    repeat: 'daily',
    title: habit.name,
    body: 'Time for your habit. Keep the streak going.',
  };
}
