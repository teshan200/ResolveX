import { useSyncExternalStore } from 'react';

const TICK_MS = 1000;

// One clock for every timer on the screen, so they all change at the same moment.
const listeners = new Set<() => void>();
let now = Date.now();
let interval: ReturnType<typeof setInterval> | undefined;

function tick() {
  now = Date.now();
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  if (listeners.size === 1) {
    tick();
    interval = setInterval(tick, TICK_MS);
  }
  return () => {
    listeners.delete(listener);
    if (listeners.size === 0) {
      clearInterval(interval);
    }
  };
}

const subscribeToNothing = () => () => {};

function getNow() {
  // The clock stands still while nothing uses it.
  if (listeners.size === 0 && Date.now() - now >= TICK_MS) {
    now = Date.now();
  }
  return now;
}

/** The time in milliseconds, renewed every second. With `ticking` false it causes no updates. */
export function useNow(ticking = true): number {
  return useSyncExternalStore(ticking ? subscribe : subscribeToNothing, getNow, getNow);
}
