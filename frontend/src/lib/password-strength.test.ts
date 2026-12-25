import { describe, expect, it } from 'vitest';
import { passwordStrength } from './password-strength';

describe('passwordStrength', () => {
  it('shows nothing for an empty password', () => {
    expect(passwordStrength('')).toEqual({ level: 0, label: '' });
  });

  it('calls a password that breaks the rule too weak', () => {
    for (const password of ['abc', 'abcdefgh', '12345678', 'a'.repeat(73) + '1']) {
      expect(passwordStrength(password)).toEqual({ level: 1, label: 'Too weak' });
    }
  });

  it('rates a password that follows the rule as fair, and a longer or more varied one higher', () => {
    expect(passwordStrength('secret123')).toEqual({ level: 2, label: 'Fair' });
    expect(passwordStrength('Secret123')).toEqual({ level: 3, label: 'Good' });
    expect(passwordStrength('secretsecret12')).toEqual({ level: 3, label: 'Good' });
    expect(passwordStrength('Secret1234567')).toEqual({ level: 4, label: 'Strong' });
    expect(passwordStrength('secret123!')).toEqual({ level: 3, label: 'Good' });
  });
});