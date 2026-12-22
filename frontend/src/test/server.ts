import { setupServer } from 'msw/node';

/** A pretend backend: each test says how it answers. */
export const server = setupServer();