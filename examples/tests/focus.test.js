import { describe, expect, it } from 'vitest';
import {
  DEFAULT_SETTINGS,
  clampMinutes,
  dayStreak,
  formatClock,
  logEntry,
  minutesByDay,
  progress,
  remaining,
  startBreak,
  startFocus,
  trimHistory,
} from '../focus/logic.js';

const now = new Date('2026-12-15T10:00:00').getTime();

describe('focus timer', () => {
  it('runs a focus round for the set minutes and counts down', () => {
    const round = startFocus(now, DEFAULT_SETTINGS, ' Report ', 1);
    expect(round).toMatchObject({ phase: 'focus', label: 'Report', endsAt: now + 25 * 60_000 });
    expect(remaining(round, now + 60_000)).toBe(24 * 60_000);
    expect(remaining(round, now + 99 * 60_000)).toBe(0);
    expect(progress(round, now + 5 * 60_000)).toBeCloseTo(0.2);
  });

  it('takes a long break every fourth round', () => {
    expect(startBreak(now, DEFAULT_SETTINGS, 1).endsAt - now).toBe(5 * 60_000);
    expect(startBreak(now, DEFAULT_SETTINGS, 4)).toMatchObject({
      label: 'Long break',
      endsAt: now + 15 * 60_000,
    });
  });

  it('shows the clock rounded up, never 00:00 early', () => {
    expect(formatClock(25 * 60_000)).toBe('25:00');
    expect(formatClock(1)).toBe('00:01');
    expect(formatClock(-5)).toBe('00:00');
  });

  it('keeps lengths sane', () => {
    expect(clampMinutes('30', 25, 180)).toBe(30);
    expect(clampMinutes('0', 25, 180)).toBe(25);
    expect(clampMinutes('abc', 25, 180)).toBe(25);
    expect(clampMinutes('999', 25, 180)).toBe(180);
  });

  it('logs a finished round on the day it ended, even if the app was closed', () => {
    const round = startFocus(now, DEFAULT_SETTINGS, 'Report', 1);
    expect(logEntry(round)).toMatchObject({ day: '2026-12-15', minutes: 25, label: 'Report' });
  });

  it('adds up minutes per day and finds the day streak', () => {
    const history = [
      { day: '2026-12-13', minutes: 25 },
      { day: '2026-12-14', minutes: 25 },
      { day: '2026-12-14', minutes: 25 },
      { day: '2026-12-15', minutes: 10 },
    ];
    expect(minutesByDay(history, '2026-12-15', 3).map((entry) => entry.minutes)).toEqual([
      25, 50, 10,
    ]);
    expect(dayStreak(history, '2026-12-15')).toBe(3);
    expect(dayStreak(history.slice(0, 2), '2026-12-15')).toBe(2);
    expect(dayStreak([{ day: '2026-12-10', minutes: 25 }], '2026-12-15')).toBe(0);
  });

  it('keeps only the newest rounds', () => {
    const history = Array.from({ length: 600 }, (_, index) => ({ day: 'x', minutes: index }));
    expect(trimHistory(history)).toHaveLength(500);
    expect(trimHistory(history)[0].minutes).toBe(100);
  });
});
