import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { tokenStore } from '@/auth/token-store';
import { server } from './server';

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));

afterEach(() => {
  cleanup();
  server.resetHandlers();
  tokenStore.clear();
  localStorage.clear();
  document.documentElement.classList.remove('dark');
  document.body.style.overflow = '';
  document.title = '';
});

afterAll(() => server.close());