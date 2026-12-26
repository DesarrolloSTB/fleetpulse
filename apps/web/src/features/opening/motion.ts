/** The part of a step of an animation that is done, from 0 to 1. */
export const partOf = (now: number, from: number, to: number) => Math.min(1, Math.max(0, (now - from) / (to - from)));
/** Starts and ends softly. */
export const soft = (part: number) => part * part * (3 - 2 * part);

/** The user asked their device for less movement. */
export const calm = () => window.matchMedia("(prefers-reduced-motion: reduce)").matches;
