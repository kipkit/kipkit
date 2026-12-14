// Background task: every ~30 minutes ask Open-Meteo about the next hours and notify when rain is likely.
// One self-contained file (tasks cannot import other files). `decide` is exported so tests can run it without Kipkit.

const COOLDOWN_MS = 3 * 60 * 60 * 1000;

/**
 * hourly: Open-Meteo `hourly` object, hour 0 = the current hour.
 * Returns { alert, firstHour, maxProbability }: alert when some hour within `ahead` has a chance >= threshold (percent)
 * and no alert was sent in the last three hours.
 */
export function decide({ hourly, threshold, ahead, now, lastAlertAt }) {
  const chances = (hourly?.precipitation_probability ?? []).slice(0, ahead);
  const finite = chances.filter((value) => Number.isFinite(value));
  const maxProbability = finite.length === 0 ? null : Math.max(...finite);
  const firstHour = chances.findIndex((value) => Number.isFinite(value) && value >= threshold);
  const cooledDown = lastAlertAt === undefined || now - lastAlertAt >= COOLDOWN_MS;
  return {
    alert: firstHour !== -1 && cooledDown,
    firstHour: firstHour === -1 ? null : firstHour,
    maxProbability,
  };
}

export function messageFor(placeName, firstHour, probability) {
  const when =
    firstHour === 0
      ? 'this hour'
      : firstHour === 1
        ? 'in about an hour'
        : `in about ${firstHour} hours`;
  return {
    title: `Rain ${when}`,
    body: `${probability}% chance in ${placeName}. Take an umbrella.`,
  };
}

export default async function run(ctx) {
  const place = await ctx.storage.get('place');
  const settings = (await ctx.storage.get('settings')) ?? {};
  if (!place || settings.enabled === false) return;

  const url =
    `https://api.open-meteo.com/v1/forecast?latitude=${encodeURIComponent(place.latitude)}&longitude=${encodeURIComponent(place.longitude)}` +
    '&hourly=precipitation_probability&forecast_hours=3&timezone=auto';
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
  const { hourly } = await response.json();
  const lastAlertAt = await ctx.storage.get('lastAlertAt');
  const verdict = decide({
    hourly,
    threshold: settings.threshold ?? 50,
    ahead: settings.ahead ?? 2,
    now: ctx.now,
    lastAlertAt,
  });
  await ctx.storage.set('lastCheck', { at: ctx.now, maxProbability: verdict.maxProbability });
  if (!verdict.alert) return;

  const message = messageFor(
    place.name,
    verdict.firstHour,
    hourly.precipitation_probability[verdict.firstHour],
  );
  await ctx.notify({ ...message, tag: 'rain' });
  await ctx.storage.set('lastAlertAt', ctx.now);
}
