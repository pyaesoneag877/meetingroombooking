/** jsdom has no matchMedia: pretend to be a desktop-wide or a phone-sized screen. */
export function mockMatchMedia(desktop: boolean): void {
  window.matchMedia = (query: string) =>
    ({
      matches: query.includes('min-width') ? desktop : false,
      media: query,
      onchange: null,
      addEventListener: () => {},
      removeEventListener: () => {},
      addListener: () => {},
      removeListener: () => {},
      dispatchEvent: () => false,
    }) as unknown as MediaQueryList;
}