import { describe, expect, it } from 'vitest';
import { slugify } from '@/lib/slug';
import { initials } from '@/lib/text';
import { detectTimeZone, isValidTimeZone, normalizeTimeZone } from '@/lib/timezone';
import { safeNext } from './redirect';

describe('safeNext', () => {
  it('accepts a path inside the application, query and fragment included', () => {
    expect(safeNext('/rooms')).toBe('/rooms');
    expect(safeNext('/bookings?status=PENDING#top')).toBe('/bookings?status=PENDING#top');
    expect(safeNext('/login-help')).toBe('/login-help');
  });

  it('falls back to the dashboard for anything that could lead elsewhere', () => {
    for (const value of [null, '', 'rooms', '//evil.example', 'https://evil.example', '/\\evil.example']) {
      expect(safeNext(value)).toBe('/');
    }
  });

  it('never sends somebody back to the sign-in pages', () => {
    for (const value of ['/login', '/login?next=%2Frooms', '/register', '/register/']) {
      expect(safeNext(value)).toBe('/');
    }
  });
});

describe('slugify', () => {
  it('turns a name into an organization ID', () => {
    expect(slugify('Acme Corp')).toBe('acme-corp');
    expect(slugify('  Café   Déjà vu!! ')).toBe('cafe-deja-vu');
    expect(slugify('A & B (Yangon)')).toBe('a-b-yangon');
  });

  it('gives nothing for a name without latin letters or digits', () => {
    expect(slugify('မြန်မာ')).toBe('');
  });

  it('never exceeds 100 characters or ends with a hyphen', () => {
    const slug = slugify(`${'a'.repeat(99)} b`);
    expect(slug.length).toBeLessThanOrEqual(100);
    expect(slug.endsWith('-')).toBe(false);
  });
});

describe('initials', () => {
  it('uses the first letters of the first two words', () => {
    expect(initials('Aye Aye')).toBe('AA');
    expect(initials('mg mg win')).toBe('MM');
    expect(initials('kyaw')).toBe('K');
  });

  it('shows a question mark when there is no name', () => {
    expect(initials('   ')).toBe('?');
    expect(initials('')).toBe('?');
  });
});

describe('time zones', () => {
  it('knows valid and invalid zones', () => {
    expect(isValidTimeZone('Asia/Yangon')).toBe(true);
    expect(isValidTimeZone('UTC')).toBe(true);
    expect(isValidTimeZone('Mars/Base')).toBe(false);
    expect(isValidTimeZone('')).toBe(false);
  });

  it('replaces the old names a browser may report', () => {
    expect(normalizeTimeZone('Asia/Rangoon')).toBe('Asia/Yangon');
    expect(normalizeTimeZone('Europe/London')).toBe('Europe/London');
  });

  it('detects a zone the backend can use', () => {
    expect(isValidTimeZone(detectTimeZone())).toBe(true);
  });
});