import { createRequire } from 'node:module';
import { describe, expect, it } from 'vitest';
import { equal, ucs2length } from '../src/validator-runtime.ts';

const require = createRequire(import.meta.url);
const ajvUcs2length = (require('ajv/dist/runtime/ucs2length') as { default: (s: string) => number })
  .default;
const ajvEqual = (
  require('ajv/dist/runtime/equal') as { default: (a: unknown, b: unknown) => boolean }
).default;

describe('validator runtime', () => {
  it('counts code points like ajv, lone surrogates included', () => {
    for (const text of ['', 'abc', 'a😀b', '😀😀', '\ud83d', '\ud83dx', '\ude00\ud83d']) {
      expect(ucs2length(text)).toBe(ajvUcs2length(text));
    }
  });

  it('compares JSON values like ajv', () => {
    const values = [
      1,
      '1',
      null,
      [],
      {},
      [1, 2],
      [2, 1],
      { a: 1 },
      { a: 1, b: [2] },
      { b: [2], a: 1 },
      { a: undefined },
    ];
    for (const left of values) {
      for (const right of values) expect(equal(left, right)).toBe(ajvEqual(left, right));
    }
  });
});
