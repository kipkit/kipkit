import { describe, expect, it } from 'vitest';
import { createLocalStorage } from '../src/polyfill.ts';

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
