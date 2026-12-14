// Pure dose maths. Days are local "YYYY-MM-DD" keys, times are "HH:MM", a dose is one (medication, time) pair per day.

const DAY_MS = 86_400_000;
/** A dose that is this long past its time and not taken is "missed". */
export const MISSED_AFTER_MINUTES = 90;

export function dateKey(date) {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

export function addDays(key, days) {
  const [year, month, day] = key.split('-').map(Number);
  return dateKey(new Date(new Date(year, month - 1, day, 12).getTime() + days * DAY_MS));
}

export function minutesOf(time) {
  const [hours, minutes] = time.split(':').map(Number);
  return hours * 60 + minutes;
}

/** Sorted, de-duplicated, valid "HH:MM" strings only. */
export function cleanTimes(times) {
  return [...new Set(times.filter((time) => /^([01]\d|2[0-3]):[0-5]\d$/.test(time)))].sort();
}

export function newMedication(name, dose, times, todayKey) {
  const id = `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 5)}`;
  return {
    id,
    name: name.trim().slice(0, 40),
    dose: dose.trim().slice(0, 40),
    times: cleanTimes(times),
    createdAt: todayKey,
  };
}

export function doseKey(medicationId, time) {
  return `${medicationId}|${time}`;
}

/** Every dose due on [day] (medications that already existed that day), by time. */
export function dosesFor(medications, day) {
  return medications
    .filter((medication) => medication.createdAt <= day)
    .flatMap((medication) =>
      medication.times.map((time) => ({ medication, time, key: doseKey(medication.id, time) })),
    )
    .sort(
      (a, b) => a.time.localeCompare(b.time) || a.medication.name.localeCompare(b.medication.name),
    );
}

/** "taken", "missed", "due" (its time has come) or "upcoming", for a dose of [day] seen at [now]. */
export function statusOf(dose, log, day, now) {
  if (log[day]?.[dose.key] !== undefined) return 'taken';
  const today = dateKey(now);
  if (day < today) return 'missed';
  if (day > today) return 'upcoming';
  const nowMinutes = now.getHours() * 60 + now.getMinutes();
  const at = minutesOf(dose.time);
  if (nowMinutes >= at + MISSED_AFTER_MINUTES) return 'missed';
  return nowMinutes >= at ? 'due' : 'upcoming';
}

export function markTaken(log, day, key, now) {
  return { ...log, [day]: { ...log[day], [key]: now.getTime() } };
}

export function markUntaken(log, day, key) {
  const { [key]: _removed, ...rest } = log[day] ?? {};
  return { ...log, [day]: rest };
}

/** For the last [count] days (oldest first): doses that were due and how many were taken. Today only counts doses already past. */
export function recentDays(medications, log, now, count = 7) {
  const today = dateKey(now);
  return Array.from({ length: count }, (_, index) => {
    const day = addDays(today, index - count + 1);
    const doses = dosesFor(medications, day).filter(
      (dose) => statusOf(dose, log, day, now) !== 'upcoming',
    );
    const taken = doses.filter((dose) => log[day]?.[dose.key] !== undefined).length;
    return { day, due: doses.length, taken };
  });
}

/** `host.schedule` call for one daily dose reminder; the id is stable, so saving again replaces it. */
export function reminderFor(medication, time, todayKey) {
  return {
    id: `med-${medication.id}-${time.replace(':', '')}`,
    at: `${todayKey}T${time}:00`,
    repeat: 'daily',
    title: `Take ${medication.name}`,
    body: medication.dose ? `${medication.dose} - ${time}` : time,
  };
}

export function reminderIds(medication) {
  return medication.times.map((time) => `med-${medication.id}-${time.replace(':', '')}`);
}
