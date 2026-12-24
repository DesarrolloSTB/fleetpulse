// jsdom does not have it, and the glass uses it.
globalThis.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} };

export {};
