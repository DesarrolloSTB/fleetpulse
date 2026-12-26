import { vi } from "vitest";

// Parts of a browser that jsdom does not have. The tests that need another answer stub it again.
// Not a stub: the glass uses it in every page, and unstubAllGlobals() would take it away.
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} };
vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener() {}, removeEventListener() {} }));
// jsdom does not open or close a <dialog> (FTW-285).
HTMLDialogElement.prototype.showModal = function () { this.open = true; };
HTMLDialogElement.prototype.close = function () {
  if (!this.open) return;
  this.open = false;
  queueMicrotask(() => this.dispatchEvent(new Event("close")));
};

// jsdom does not scroll.
Element.prototype.scrollIntoView = () => {};
