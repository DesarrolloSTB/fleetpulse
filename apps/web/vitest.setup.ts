// Parts of a browser that jsdom does not have. The tests that need another answer stub it again.
// Not stubs: the glass and the maps use them in every page, and unstubAllGlobals() would take them away.
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} };
globalThis.matchMedia = (() => ({ matches: false, addEventListener() {}, removeEventListener() {} })) as never;
// jsdom does not open or close a <dialog> (FTW-285).
HTMLDialogElement.prototype.showModal = function () { this.open = true; };
HTMLDialogElement.prototype.close = function () {
  if (!this.open) return;
  this.open = false;
  queueMicrotask(() => this.dispatchEvent(new Event("close")));
};

// jsdom does not scroll.
Element.prototype.scrollIntoView = () => {};
