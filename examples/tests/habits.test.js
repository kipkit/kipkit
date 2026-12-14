import { describe, expect, it } from 'vitest';
import {
  addDays,
  bestStreak,
  completionRate,
  currentStreak,
  lastDays,
  reminderFor,
  toggleDone,
} from '../habits/logic.js';

describe('habit streaks', () => {
  it('counts consecutive days ending today', () => {
    expect(currentStreak(['2026-12-13', '2026-12-14', '2026-12-15'], '2026-12-15')).toBe(3);
  });

  it('keeps the streak alive until the day ends, then it is lost', () => {
    expect(currentStreak(['2026-12-13', '2026-12-14'], '2026-12-15')).toBe(2);
    expect(currentStreak(['2026-12-12', '2026-12-13'], '2026-12-15')).toBe(0);
  });

  it('crosses month and year ends and the clock change', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01');
    expect(addDays('2026-03-29', -1)).toBe('2026-03-28');
    expect(currentStreak(['2026-03-28', '2026-03-29', '2026-03-30'], '2026-03-30')).toBe(3);
  });

  it('finds the best streak anywhere in the history', () => {
    expect(bestStreak(['2026-12-01', '2026-12-02', '2026-12-03', '2026-12-10', '2026-12-11'])).toBe(
      3,
    );
    expect(bestStreak([])).toBe(0);
  });

  it('scores only the days since the habit existed', () => {
    expect(completionRate(['2026-12-14', '2026-12-15'], '2026-12-15', '2026-12-14')).toBe(1);
    expect(completionRate(['2026-12-15'], '2026-12-15', '2026-12-10')).toBeCloseTo(1 / 6);
  });

  it('toggles a day and keeps the list sorted', () => {
    expect(toggleDone(['2026-12-15'], '2026-12-14')).toEqual(['2026-12-14', '2026-12-15']);
    expect(toggleDone(['2026-12-14', '2026-12-15'], '2026-12-15')).toEqual(['2026-12-14']);
    expect(lastDays('2026-12-15', 3)).toEqual(['2026-12-13', '2026-12-14', '2026-12-15']);
  });

  it('builds a daily reminder with a stable id that host.schedule accepts', () => {
    const call = reminderFor({ id: 'abc12', name: 'Read', reminder: '07:30' }, '2026-12-15');
    expect(call).toMatchObject({ id: 'habit-abc12', at: '2026-12-15T07:30:00', repeat: 'daily' });
    expect(call.id).toMatch(/^[a-z0-9-]{1,64}$/);
  });
});
