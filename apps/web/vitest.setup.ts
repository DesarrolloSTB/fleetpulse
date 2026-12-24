import { vi } from "vitest";

// Parts of a browser that jsdom does not have. The tests that need another answer stub it again.
vi.stubGlobal("ResizeObserver", class { observe() {} unobserve() {} disconnect() {} });
vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener() {}, removeEventListener() {} }));
