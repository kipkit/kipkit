// Background task: every ~30 minutes ask Open-Meteo about tomorrow and, in the evening, notify when rain is likely.
// One self-contained file (tasks cannot import other files). `decide` is exported so tests can run it without Kipkit.

const EVENING_HOUR = 18;

/**
 * daily: Open-Meteo `daily` object for today (index 0) and tomorrow (index 1), in the place's time zone.
 * Returns { alert, day, probability, millimetres } about tomorrow. `alert` is true when tomorrow's chance reaches the
 * threshold (percent), it is evening at the place, and tomorrow was not already announced (`lastAlertDay`, one alert
 * per forecast day however often the task runs).
 */
export function decide({ daily, threshold, now, utcOffsetSeconds = 0, lastAlertDay }) {
  const day = daily?.time?.[1] ?? null;
  const probability = daily?.precipitation_probability_max?.[1];
  const millimetres = daily?.precipitation_sum?.[1];
  const hasChance = Number.isFinite(probability);
  const localHour = new Date(now + utcOffsetSeconds * 1000).getUTCHours();
  return {
    alert:
      day !== null &&
      hasChance &&
      probability >= threshold &&
      localHour >= EVENING_HOUR &&
      lastAlertDay !== day,
    day,
    probability: hasChance ? probability : null,
    millimetres: Number.isFinite(millimetres) ? millimetres : null,
  };
}

export function messageFor(placeName, probability, millimetres) {
  const amount = millimetres === null ? '' : `, ${millimetres.toFixed(1)} mm expected`;
  return {
    title: `Rain tomorrow in ${placeName}`,
    body: `${probability}% chance${amount}. Take an umbrella.`,
  };
}

export default async function run(ctx) {
  const place = await ctx.storage.get('place');
  const settings = (await ctx.storage.get('settings')) ?? {};
  if (!place || settings.enabled === false) return;

  const url =
    `https://api.open-meteo.com/v1/forecast?latitude=${encodeURIComponent(place.latitude)}&longitude=${encodeURIComponent(place.longitude)}` +
    '&daily=precipitation_probability_max,precipitation_sum&forecast_days=2&timezone=auto';
  let response;
  try {
    response = await ctx.fetch(url);
  } catch (error) {
    // Offline or the server is down: remember it and try again next time; failing here 5 times would switch the task off.
    await ctx.storage.set('lastCheck', { at: ctx.now, error: error.code ?? 'network' });
    return;
  }
  if (!response.ok) {
    await ctx.storage.set('lastCheck', { at: ctx.now, error: `HTTP ${response.status}` });
    return;
  }
  const { daily, utc_offset_seconds: utcOffsetSeconds } = await response.json();
  const lastAlertDay = await ctx.storage.get('lastAlertDay');
  const verdict = decide({
    daily,
    threshold: settings.threshold ?? 50,
    now: ctx.now,
    utcOffsetSeconds,
    lastAlertDay,
  });
  await ctx.storage.set('lastCheck', { at: ctx.now, tomorrow: verdict.probability });
  if (!verdict.alert) return;

  await ctx.notify({
    ...messageFor(place.name, verdict.probability, verdict.millimetres),
    tag: 'rain',
  });
  await ctx.storage.set('lastAlertDay', verdict.day);
  await ctx.storage.set('lastAlertAt', ctx.now);
}
