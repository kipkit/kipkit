import { describe, expect, it } from 'vitest';
import { createBrowserHost, createLocalStorage } from '../src/polyfill.ts';

function memoryStorage(): Storage {
  const values = new Map<string, string>();
  return {
    get length() {
      return values.size;
    },
    key: (index) => [...values.keys()][index] ?? null,
    getItem: (key) => values.get(key) ?? null,
    setItem: (key, value) => values.set(key, value),
    removeItem: (key) => values.delete(key),
    clear: () => {
      values.clear();
    },
  };
}

describe('browser storage polyfill', () => {
  it('keeps apps apart through the id prefix', async () => {
    const storage = memoryStorage();
    await createLocalStorage(storage, 'app.a').set('count', 1);
    expect(await createLocalStorage(storage, 'app.b').get('count')).toBeUndefined();
    expect(await createLocalStorage(storage, 'app.a').keys()).toEqual(['count']);
  });

  it('rejects values over 256 KiB with E_QUOTA_EXCEEDED', async () => {
    const storage = createLocalStorage(memoryStorage(), 'app.a');
    await expect(storage.set('big', 'x'.repeat(256 * 1024))).rejects.toMatchObject({
      code: 'E_QUOTA_EXCEEDED',
    });
  });

  it('rejects keys over 256 bytes with E_INVALID_ARGUMENT', async () => {
    const storage = createLocalStorage(memoryStorage(), 'app.a');
    await expect(storage.set('k'.repeat(257), 1)).rejects.toMatchObject({
      code: 'E_INVALID_ARGUMENT',
    });
  });

  it('enforces the 10 MiB total per app', async () => {
    const storage = createLocalStorage(memoryStorage(), 'app.a');
    const chunk = 'x'.repeat(200 * 1024);
    for (let index = 0; index < 51; index++) await storage.set(`k${String(index)}`, chunk);
    await expect(storage.set('one-more', chunk)).rejects.toMatchObject({
      code: 'E_QUOTA_EXCEEDED',
    });
  });
});

describe('browser host auth', () => {
  const host = createBrowserHost({
    localStorage: memoryStorage(),
    location: { hostname: 'app.test' },
    document: { title: 'App' },
  });

  it('has no auth capability and rejects auth.open with E_NOT_SUPPORTED', async () => {
    expect(host.has('auth')).toBe(false);
    await expect(host.auth.open({ url: 'https://accounts.example.com/a' })).rejects.toMatchObject({
      code: 'E_NOT_SUPPORTED',
    });
  });
});

describe('browser host events', () => {
  it('maps page visibility to resume and pause', () => {
    let listener: (() => void) | undefined;
    const document = {
      title: 'App',
      visibilityState: 'visible',
      addEventListener: (_type: 'visibilitychange', callback: () => void) => {
        listener = callback;
      },
    };
    const host = createBrowserHost({
      localStorage: memoryStorage(),
      location: { hostname: 'app.test' },
      document,
    });
    const seen: string[] = [];
    host.on('resume', () => seen.push('resume'));
    host.on('pause', () => seen.push('pause'));
    document.visibilityState = 'hidden';
    listener?.();
    document.visibilityState = 'visible';
    listener?.();
    expect(seen).toEqual(['pause', 'resume']);
  });
});
