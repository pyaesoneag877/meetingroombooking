import { setupServer } from 'msw/node';
import { defaultHandlers } from './default-handlers';

/** A pretend backend: it answers with the defaults, and each test says how else it should answer. */
export const server = setupServer(...defaultHandlers);