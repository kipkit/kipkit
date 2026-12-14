import { describe, expect, it } from 'vitest';
import run, { decide, messageFor } from '../rain/tasks/rain.js';

const HOUR = 3_600_000;
const now = Date.UTC(2026, 11, 15, 10);

function context(store, responses, notified = []) {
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

const forecast = (chances) => ({
  ok: true,
  status: 200,
  json: () => Promise.resolve({ hourly: { precipitation_probability: chances } }),
});

describe('rain alert decision', () => {
  it('alerts when an hour inside the window reaches the threshold', () => {
    const hourly = { precipitation_probability: [10, 20, 80] };
    expect(decide({ hourly, threshold: 50, ahead: 3, now })).toEqual({
      alert: true,
      firstHour: 2,
      maxProbability: 80,
    });
    expect(decide({ hourly, threshold: 50, ahead: 2, now })).toEqual({
      alert: false,
      firstHour: null,
      maxProbability: 20,
    });
  });

  it('does not repeat an alert within three hours', () => {
    const hourly = { precipitation_probability: [90] };
    expect(decide({ hourly, threshold: 50, ahead: 1, now, lastAlertAt: now - HOUR }).alert).toBe(
      false,
    );
    expect(
      decide({ hourly, threshold: 50, ahead: 1, now, lastAlertAt: now - 3 * HOUR }).alert,
    ).toBe(true);
  });

  it('copes with missing data', () => {
    expect(decide({ hourly: {}, threshold: 50, ahead: 2, now })).toEqual({
      alert: false,
      firstHour: null,
      maxProbability: null,
    });
    expect(
      decide({ hourly: { precipitation_probability: [null, null] }, threshold: 50, ahead: 2, now })
        .alert,
    ).toBe(false);
  });

  it('words the message by how soon', () => {
    expect(messageFor('Madrid', 0, 80).title).toBe('Rain this hour');
    expect(messageFor('Madrid', 1, 80).title).toBe('Rain in about an hour');
    expect(messageFor('Madrid', 2, 80).title).toBe('Rain in about 2 hours');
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

  it('asks only the declared forecast host, notifies and remembers when', async () => {
    const store = { place, settings: { threshold: 50, ahead: 2 } };
    const notified = [];
    const urls = [];
    await run(context(store, (url) => (urls.push(url), forecast([20, 70, 10])), notified));
    expect(new URL(urls[0]).host).toBe('api.open-meteo.com');
    expect(notified).toEqual([
      {
        title: 'Rain in about an hour',
        body: '70% chance in Madrid. Take an umbrella.',
        tag: 'rain',
      },
    ]);
    expect(store.lastAlertAt).toBe(now);
    expect(store.lastCheck).toEqual({ at: now, maxProbability: 70 });
  });

  it('records a failed check instead of failing the run (five failures would switch the task off)', async () => {
    const store = { place };
    await run(context(store, () => Object.assign(new Error('offline'), { code: 'E_INTERNAL' })));
    expect(store.lastCheck).toEqual({ at: now, error: 'E_INTERNAL' });
    await run(context(store, () => ({ ok: false, status: 503 })));
    expect(store.lastCheck).toEqual({ at: now, error: 'HTTP 503' });
  });
});
