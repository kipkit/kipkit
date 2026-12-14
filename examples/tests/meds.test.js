import { describe, expect, it } from 'vitest';
import {
  cleanTimes,
  dosesFor,
  markTaken,
  markUntaken,
  recentDays,
  reminderFor,
  statusOf,
} from '../meds/logic.js';

const vitD = {
  id: 'vd',
  name: 'Vitamin D',
  dose: '1 tablet',
  times: ['20:00', '08:00'],
  createdAt: '2026-12-10',
};
const at = (time, day = '2026-12-15') => new Date(`${day}T${time}:00`);

describe('pill reminders', () => {
  it('cleans times: valid only, unique, sorted', () => {
    expect(cleanTimes(['20:00', '08:00', '8:00', '25:00', '08:00'])).toEqual(['08:00', '20:00']);
  });

  it('lists the doses of a day by time, and none before the medication existed', () => {
    const times = (day) => dosesFor([vitD], day).map((dose) => dose.time);
    expect(times('2026-12-15')).toEqual(['08:00', '20:00']);
    expect(times('2026-12-09')).toEqual([]);
  });

  it('knows upcoming, due, missed and taken', () => {
    const [morning] = dosesFor([vitD], '2026-12-15');
    const status = (log, now) => statusOf(morning, log, '2026-12-15', now);
    expect(status({}, at('07:00'))).toBe('upcoming');
    expect(status({}, at('08:10'))).toBe('due');
    expect(status({}, at('10:00'))).toBe('missed');
    expect(status(markTaken({}, '2026-12-15', morning.key, at('08:05')), at('10:00'))).toBe(
      'taken',
    );
    expect(statusOf(morning, {}, '2026-12-14', at('07:00'))).toBe('missed');
  });

  it('undoes a taken dose without touching others', () => {
    const [morning, evening] = dosesFor([vitD], '2026-12-15');
    let log = markTaken({}, '2026-12-15', morning.key, at('08:00'));
    log = markTaken(log, '2026-12-15', evening.key, at('20:00'));
    expect(Object.keys(markUntaken(log, '2026-12-15', morning.key)['2026-12-15'])).toEqual([
      evening.key,
    ]);
  });

  it('counts the last days, ignoring doses still to come today', () => {
    const [morning] = dosesFor([vitD], '2026-12-14');
    const log = markTaken({}, '2026-12-14', morning.key, at('08:00', '2026-12-14'));
    const days = recentDays([vitD], log, at('09:00'), 3);
    expect(days).toEqual([
      { day: '2026-12-13', due: 2, taken: 0 },
      { day: '2026-12-14', due: 2, taken: 1 },
      { day: '2026-12-15', due: 1, taken: 0 },
    ]);
  });

  it('builds one daily reminder per time with ids host.schedule accepts', () => {
    const call = reminderFor(vitD, '08:00', '2026-12-15');
    expect(call).toMatchObject({
      id: 'med-vd-0800',
      at: '2026-12-15T08:00:00',
      repeat: 'daily',
      title: 'Take Vitamin D',
    });
    expect(call.id).toMatch(/^[a-z0-9-]{1,64}$/);
  });
});
