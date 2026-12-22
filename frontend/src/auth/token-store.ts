const REFRESH_KEY = 'refresh-token';

type Listener = () => void;

// the short-lived access token only ever lives in memory
let accessToken: string | null = null;
// used only when the browser refuses to give us storage (private mode)
let memoryRefreshToken: string | null = null;

const changeListeners = new Set<Listener>();
const endedListeners = new Set<Listener>();

function notify(listeners: Set<Listener>): void {
  listeners.forEach((listener) => listener());
}

function readRefreshToken(): string | null {
  try {
    return localStorage.getItem(REFRESH_KEY);
  } catch {
    return memoryRefreshToken;
  }
}

function writeRefreshToken(value: string | null): void {
  memoryRefreshToken = value;
  try {
    if (value === null) {
      localStorage.removeItem(REFRESH_KEY);
    } else {
      localStorage.setItem(REFRESH_KEY, value);
    }
  } catch {
    /* kept in memory only: the session will not survive a reload */
  }
}

// another tab signed out: this one is signed out too
if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    const removed = (event.key === REFRESH_KEY && event.newValue === null) || event.key === null;
    if (removed && accessToken !== null) {
      accessToken = null;
      memoryRefreshToken = null;
      notify(changeListeners);
      notify(endedListeners);
    }
  });
}

/** The one place that knows where the tokens live. */
export const tokenStore = {
  getAccessToken: (): string | null => accessToken,

  getRefreshToken: (): string | null => readRefreshToken(),

  /** A refresh token means there is a session that can be revived, even when the access token is gone. */
  hasSession: (): boolean => readRefreshToken() !== null,

  setTokens(tokens: { accessToken: string; refreshToken: string }): void {
    accessToken = tokens.accessToken;
    writeRefreshToken(tokens.refreshToken);
    notify(changeListeners);
  },

  setAccessToken(token: string | null): void {
    accessToken = token;
    notify(changeListeners);
  },

  /** Forgets everything: a voluntary sign-out. */
  clear(): void {
    accessToken = null;
    writeRefreshToken(null);
    notify(changeListeners);
  },

  /** The session was ended by the server (or another tab): forget everything and tell the application. */
  endSession(): void {
    accessToken = null;
    writeRefreshToken(null);
    notify(changeListeners);
    notify(endedListeners);
  },

  /** Called after any change; usable with useSyncExternalStore. */
  subscribe(listener: Listener): () => void {
    changeListeners.add(listener);
    return () => {
      changeListeners.delete(listener);
    };
  },

  /** Called only when the session ended without the user asking for it. */
  onSessionEnded(listener: Listener): () => void {
    endedListeners.add(listener);
    return () => {
      endedListeners.delete(listener);
    };
  },
};