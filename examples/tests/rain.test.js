import { describe, expect, it } from 'vitest';
import run, { decide, messageFor } from '../rain/tasks/rain.js';

const EVENING = Date.UTC(2026, 11, 15, 19);
const MORNING = Date.UTC(2026, 11, 15, 10);

function context(store, responses, notified = [], now = EVENING) {
  return {
    now,
    storage: {
      get: (key) => Promise.resolve(store[key]),
      set: (key, value) => {
        store[key] = value;
        return Promise.resolve();
      },
    },
    notify: (message) => {
      notified.push(message);
      return Promise.resolve();
    },
    fetch: (url) => {
      const reply = responses(url);
      return reply instanceof Error ? Promise.reject(reply) : Promise.resolve(reply);
    },
  };
}

const daily = (probability, millimetres = 4.2) => ({
  time: ['2026-12-15', '2026-12-16'],
  precipitation_probability_max: [10, probability],
  precipitation_sum: [0, millimetres],
});

const forecast = (probability, millimetres, utcOffsetSeconds = 0) => ({
  ok: true,
  status: 200,
  json: () =>
    Promise.resolve({
      utc_offset_seconds: utcOffsetSeconds,
      daily: daily(probability, millimetres),
    }),
});

describe('rain alert decision', () => {
  it('alerts in the evening when tomorrow reaches the threshold', () => {
    expect(decide({ daily: daily(80), threshold: 50, now: EVENING })).toEqual({
      alert: true,
      day: '2026-12-16',
      probability: 80,
      millimetres: 4.2,
    });
    expect(decide({ daily: daily(40), threshold: 50, now: EVENING }).alert).toBe(false);
  });

  it('waits for the evening at the place, not in UTC', () => {
    expect(decide({ daily: daily(90), threshold: 50, now: MORNING }).alert).toBe(false);
    // 10:00 UTC is 19:00 in Tokyo (UTC+9) and 05:00 in New York (UTC-5)
    expect(
      decide({ daily: daily(90), threshold: 50, now: MORNING, utcOffsetSeconds: 32_400 }).alert,
    ).toBe(true);
    expect(
      decide({ daily: daily(90), threshold: 50, now: EVENING, utcOffsetSeconds: -18_000 }).alert,
    ).toBe(false);
  });

  it('announces each forecast day once', () => {
    const args = { daily: daily(90), threshold: 50, now: EVENING };
    expect(decide({ ...args, lastAlertDay: '2026-12-16' }).alert).toBe(false);
    expect(decide({ ...args, lastAlertDay: '2026-12-15' }).alert).toBe(true);
  });

  it('copes with missing data', () => {
    expect(decide({ daily: {}, threshold: 50, now: EVENING })).toEqual({
      alert: false,
      day: null,
      probability: null,
      millimetres: null,
    });
    expect(
      decide({
        daily: { time: ['a', 'b'], precipitation_probability_max: [null, null] },
        threshold: 50,
        now: EVENING,
      }).alert,
    ).toBe(false);
  });

  it('words the message with the place, the chance and the amount', () => {
    expect(messageFor('Madrid', 80, 4.25)).toEqual({
      title: 'Rain tomorrow in Madrid',
      body: '80% chance, 4.3 mm expected. Take an umbrella.',
    });
    expect(messageFor('Madrid', 80, null).body).toBe('80% chance. Take an umbrella.');
  });
});

describe('rain alert task', () => {
  const place = { name: 'Madrid', latitude: 40.416, longitude: -3.703 };

  it('does nothing without a place or when switched off', async () => {
    const calls = [];
    await run(context({}, (url) => calls.push(url)));
    await run(context({ place, settings: { enabled: false } }, (url) => calls.push(url)));
    expect(calls).toEqual([]);
  });

  it('asks only the declared forecast host for tomorrow, notifies and remembers the day', async () => {
    const store = { place, settings: { threshold: 50 } };
    const notified = [];
    const urls = [];
    await run(context(store, (url) => (urls.push(url), forecast(70, 3.04)), notified));
    expect(new URL(urls[0]).host).toBe('api.open-meteo.com');
    expect(new URL(urls[0]).searchParams.get('forecast_days')).toBe('2');
    expect(notified).toEqual([
      {
        title: 'Rain tomorrow in Madrid',
        body: '70% chance, 3.0 mm expected. Take an umbrella.',
        tag: 'rain',
      },
    ]);
    expect(store.lastAlertDay).toBe('2026-12-16');
    expect(store.lastAlertAt).toBe(EVENING);
    expect(store.lastCheck).toEqual({ at: EVENING, tomorrow: 70 });
  });

  it('does not repeat the alert on later checks of the same evening, but alerts for the next day', async () => {
    const store = { place };
    const notified = [];
    const later = EVENING + 30 * 60_000;
    await run(context(store, () => forecast(90), notified));
    await run(context(store, () => forecast(90), notified, later));
    expect(notified).toHaveLength(1);
    const nextDay = {
      ...forecast(90),
      json: () =>
        Promise.resolve({
          utc_offset_seconds: 0,
          daily: { ...daily(90), time: ['2026-12-16', '2026-12-17'] },
        }),
    };
    await run(context(store, () => nextDay, notified, EVENING + 24 * 3_600_000));
    expect(notified).toHaveLength(2);
  });

  it('records the check but stays quiet before the evening', async () => {
    const store = { place };
    const notified = [];
    await run(context(store, () => forecast(90), notified, MORNING));
    expect(notified).toEqual([]);
    expect(store.lastCheck).toEqual({ at: MORNING, tomorrow: 90 });
  });

  it('records a failed check instead of failing the run (five failures would switch the task off)', async () => {
    const store = { place };
    await run(context(store, () => Object.assign(new Error('offline'), { code: 'E_INTERNAL' })));
    expect(store.lastCheck).toEqual({ at: EVENING, error: 'E_INTERNAL' });
    await run(context(store, () => ({ ok: false, status: 503 })));
    expect(store.lastCheck).toEqual({ at: EVENING, error: 'HTTP 503' });
  });
});
