import { afterEach, expect, it, vi } from "vitest";
import { saveFile } from "./saveFile";

const app = vi.hoisted(() => ({ isTauri: vi.fn(), save: vi.fn(), writeFile: vi.fn() }));
vi.mock("@tauri-apps/api/core", () => ({ isTauri: app.isTauri }));
vi.mock("@tauri-apps/plugin-dialog", () => ({ save: app.save }));
vi.mock("@tauri-apps/plugin-fs", () => ({ writeFile: app.writeFile }));
// The Blob of jsdom has no arrayBuffer().
const file = { arrayBuffer: () => Promise.resolve(new Uint8Array([1, 2]).buffer) } as Blob;

afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals(); });

it("downloads the file in the browser", async () => {
  vi.stubGlobal("URL", { createObjectURL: () => "blob:file", revokeObjectURL: vi.fn() });
  let link: HTMLAnchorElement | undefined;
  vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function (this: HTMLAnchorElement) { link = this; });
  expect(await saveFile(file, "history.xlsx")).toBe(true);
  expect([link?.href, link?.download]).toEqual(["blob:file", "history.xlsx"]);
  expect(app.save).not.toHaveBeenCalled();
});

it("writes the file where the user of the app chooses, or nothing when the user cancels", async () => {
  app.isTauri.mockReturnValue(true);
  app.save.mockResolvedValueOnce(null).mockResolvedValueOnce("content://documents/1");
  expect(await saveFile(file, "history.xlsx")).toBe(false);
  expect(app.writeFile).not.toHaveBeenCalled();
  expect(await saveFile(file, "history.xlsx")).toBe(true);
  expect(app.writeFile).toHaveBeenCalledWith("content://documents/1", new Uint8Array([1, 2]));
});
