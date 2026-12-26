import { describe, expect, it } from 'vitest';
import { isValidDate, isValidTime, zonedToUtc } from './zoned-time';

describe('zonedToUtc', () => {
  it('reads a time on the clocks of Yangon (UTC+6:30)', () => {
    expect(zonedToUtc('2030-06-03', '09:00', 'Asia/Yangon').toISOString()).toBe('2030-06-03T02:30:00.000Z');
  });

  it('leaves UTC as it is', () => {
    expect(zonedToUtc('2030-06-03', '09:00', 'UTC').toISOString()).toBe('2030-06-03T09:00:00.000Z');
  });

  it('follows daylight saving time', () => {
    expect(zonedToUtc('2030-01-15', '09:00', 'America/New_York').toISOString()).toBe('2030-01-15T14:00:00.000Z');
    expect(zonedToUtc('2030-07-15', '09:00', 'America/New_York').toISOString()).toBe('2030-07-15T13:00:00.000Z');
  });

  it('moves to the day before when the zone is ahead of UTC', () => {
    expect(zonedToUtc('2030-06-04', '00:30', 'Asia/Yangon').toISOString()).toBe('2030-06-03T18:00:00.000Z');
  });
});

describe('isValidDate and isValidTime', () => {
  it('accepts real dates and refuses impossible ones', () => {
    expect(isValidDate('2030-06-03')).toBe(true);
    expect(isValidDate('2028-02-29')).toBe(true);
    for (const date of ['2030-02-29', '2030-02-30', '2030-13-01', '2030-6-3', 'tomorrow', '']) {
      expect(isValidDate(date)).toBe(false);
    }
  });

  it('accepts times of the day in the form HH:mm', () => {
    expect(isValidTime('00:00')).toBe(true);
    expect(isValidTime('23:59')).toBe(true);
    for (const time of ['24:00', '9:00', '09:60', '09:00:00', '', 'noon']) {
      expect(isValidTime(time)).toBe(false);
    }
  });
});