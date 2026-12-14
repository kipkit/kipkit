import { describe, expect, it } from 'vitest';
import {
  balances,
  csv,
  formatMoney,
  parseAmount,
  settle,
  splitEqual,
  summaryText,
} from '../split/logic.js';

const people = [
  { id: 'a', name: 'Ana' },
  { id: 'b', name: 'Ben' },
  { id: 'c', name: 'Cleo' },
];

describe('shared expenses', () => {
  it('reads amounts in cents and refuses nonsense', () => {
    expect(parseAmount('48.5')).toBe(4850);
    expect(parseAmount('12,05')).toBe(1205);
    expect(parseAmount(' 1 200 ')).toBe(120000);
    for (const bad of ['', '0', '-3', '1.234', 'abc', '1e3']) expect(parseAmount(bad)).toBeNull();
  });

  it('formats money', () => {
    expect(formatMoney(4850, '$')).toBe('$48.50');
    expect(formatMoney(-5, '')).toBe('-0.05');
  });

  it('splits without losing a cent', () => {
    expect(splitEqual(1000, ['a', 'b', 'c'])).toEqual({ a: 334, b: 333, c: 333 });
    expect(Object.values(splitEqual(1, ['a', 'b', 'c'])).reduce((x, y) => x + y)).toBe(1);
  });

  it('computes who is owed and who owes', () => {
    const expenses = [
      { payerId: 'a', amount: 9000, participants: ['a', 'b', 'c'] },
      { payerId: 'b', amount: 3000, participants: ['b', 'c'] },
    ];
    expect(balances(people, expenses)).toEqual({ a: 6000, b: -1500, c: -4500 });
    expect(Object.values(balances(people, expenses)).reduce((x, y) => x + y)).toBe(0);
  });

  it('settles with the fewest transfers and ends at zero', () => {
    const net = { a: 6000, b: -1500, c: -4500 };
    expect(settle(net)).toEqual([
      { from: 'c', to: 'a', amount: 4500 },
      { from: 'b', to: 'a', amount: 1500 },
    ]);
    const owed = { a: 5000, b: 5000, c: -4000, d: -6000 };
    const transfers = settle(owed);
    expect(transfers.length).toBeLessThanOrEqual(3);
    const after = { ...owed };
    for (const t of transfers) {
      after[t.from] += t.amount;
      after[t.to] -= t.amount;
    }
    expect(Object.values(after).every((value) => value === 0)).toBe(true);
  });

  it('counts a payment as money moved between two people', () => {
    const expenses = [
      { payerId: 'a', amount: 3000, participants: ['a', 'b', 'c'] },
      { type: 'payment', from: 'b', to: 'a', amount: 1000 },
    ];
    expect(balances(people, expenses)).toEqual({ a: 1000, b: 0, c: -1000 });
    expect(settle(balances(people, expenses))).toEqual([{ from: 'c', to: 'a', amount: 1000 }]);
  });

  it('exports a readable summary and a CSV with quoted cells', () => {
    const expenses = [
      {
        what: 'Dinner, "late"',
        amount: 3000,
        payerId: 'a',
        participants: ['a', 'b'],
        date: '2026-12-15',
      },
    ];
    expect(summaryText(people, expenses, '$')).toContain('Ben pays Ana $15.00');
    const lines = csv(people, expenses).split('\n');
    expect(lines[0]).toBe('date,what,amount,paid_by,person,share');
    expect(lines[1]).toBe('2026-12-15,"Dinner, ""late""",30.00,Ana,Ana,15.00');
    expect(lines).toHaveLength(3);
  });
});
