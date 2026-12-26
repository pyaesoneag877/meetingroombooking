import { describe, expect, it } from 'vitest';
import {
  availabilityOf,
  buildSearchParams,
  hasActiveFilters,
  parseFilters,
  toSearchParams,
  type RoomFilters,
} from './filters';

const empty: RoomFilters = {
  q: '',
  branchId: '',
  minCapacity: '',
  equipment: [],
  date: '',
  from: '',
  to: '',
  sort: 'roomName,asc',
  page: 0,
};

describe('parseFilters', () => {
  it('reads valid values from the address', () => {
    const params = new URLSearchParams(
      'q=big hall&branchId=b1&minCapacity=8&equipment=wifi&equipment=tv&date=2030-06-03&from=09:00&to=10:00&sort=capacity,desc&page=2',
    );

    expect(parseFilters(params)).toEqual({
      q: 'big hall',
      branchId: 'b1',
      minCapacity: '8',
      equipment: ['tv', 'wifi'],
      date: '2030-06-03',
      from: '09:00',
      to: '10:00',
      sort: 'capacity,desc',
      page: 2,
    });
  });

  it('drops what cannot be right instead of sending it to the server', () => {
    const params = new URLSearchParams(
      'page=-3&minCapacity=abc&date=2030-02-30&from=25:00&to=9:5&equipment=laser&equipment=tv&equipment=tv&sort=hack',
    );

    expect(parseFilters(params)).toEqual({ ...empty, equipment: ['tv'] });
    for (const capacity of ['0', '008', '12345', '-5']) {
      expect(parseFilters(new URLSearchParams({ minCapacity: capacity })).minCapacity).toBe('');
    }
  });
});

describe('toSearchParams', () => {
  it('gives an unfiltered list a clean address', () => {
    expect(toSearchParams(empty).toString()).toBe('');
  });

  it('writes only what differs and reads back the same filters', () => {
    const filters: RoomFilters = {
      q: 'big hall',
      branchId: 'b1',
      minCapacity: '8',
      equipment: ['wifi', 'tv'],
      date: '2030-06-03',
      from: '09:00',
      to: '10:00',
      sort: 'capacity,asc',
      page: 3,
    };

    expect(parseFilters(toSearchParams(filters))).toEqual({ ...filters, equipment: ['tv', 'wifi'] });
  });
});

describe('availabilityOf', () => {
  it('tells whether the three fields ask for the free rooms', () => {
    expect(availabilityOf(empty)).toBe('off');
    expect(availabilityOf({ date: '2030-06-03', from: '', to: '' })).toBe('incomplete');
    expect(availabilityOf({ date: '', from: '09:00', to: '10:00' })).toBe('incomplete');
    expect(availabilityOf({ date: '2030-06-03', from: '10:00', to: '09:00' })).toBe('invalid');
    expect(availabilityOf({ date: '2030-06-03', from: '09:00', to: '09:00' })).toBe('invalid');
    expect(availabilityOf({ date: '2030-06-03', from: '09:00', to: '10:00' })).toBe('ready');
  });
});

describe('buildSearchParams', () => {
  it('asks for the free rooms with the clocks of the organization', () => {
    const params = buildSearchParams(
      { ...empty, q: '  hall ', branchId: 'b1', minCapacity: '8', equipment: ['tv'], date: '2030-06-03', from: '09:00', to: '10:00', page: 1 },
      'Asia/Yangon',
    );

    expect(params).toEqual({
      page: 1,
      size: 12,
      sort: 'roomName,asc',
      q: 'hall',
      branchId: 'b1',
      minCapacity: 8,
      equipment: ['tv'],
      availableFrom: '2030-06-03T02:30:00.000Z',
      availableTo: '2030-06-03T03:30:00.000Z',
    });
  });

  it('sends no times when they are incomplete, or when the time zone is not known yet', () => {
    const incomplete = buildSearchParams({ ...empty, date: '2030-06-03', from: '09:00' }, 'Asia/Yangon');
    const noZone = buildSearchParams({ ...empty, date: '2030-06-03', from: '09:00', to: '10:00' }, null);

    expect(incomplete).toEqual({ page: 0, size: 12, sort: 'roomName,asc' });
    expect(noZone).toEqual({ page: 0, size: 12, sort: 'roomName,asc' });
  });
});

describe('hasActiveFilters', () => {
  it('ignores sorting and paging', () => {
    expect(hasActiveFilters({ ...empty, sort: 'capacity,desc', page: 4 })).toBe(false);
    expect(hasActiveFilters({ ...empty, equipment: ['tv'] })).toBe(true);
    expect(hasActiveFilters({ ...empty, date: '2030-06-03' })).toBe(true);
  });
});