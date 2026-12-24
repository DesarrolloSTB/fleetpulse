import { vi } from "vitest";

// Parts of a browser that jsdom does not have. The tests that need another answer stub it again.
// Not a stub: the glass uses it in every page, and unstubAllGlobals() would take it away.
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} };
vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener() {}, removeEventListener() {} }));
