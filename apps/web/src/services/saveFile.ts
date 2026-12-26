import { isTauri } from "@tauri-apps/api/core";

/** Saves a file for the user. False when the user closes the window of the desktop app or the APK that asks where. */
export async function saveFile(file: Blob, name: string): Promise<boolean> {
  if (isTauri()) {
    // The browser of the APK ignores a download, so both apps ask where to save it.
    const [{ save }, { writeFile }] = await Promise.all([import("@tauri-apps/plugin-dialog"), import("@tauri-apps/plugin-fs")]);
    const path = await save({ defaultPath: name, filters: [{ name: "Excel", extensions: ["xlsx"] }] });
    if (path === null) return false;
    await writeFile(path, new Uint8Array(await file.arrayBuffer()));
    return true;
  }
  const link = document.createElement("a");
  link.href = URL.createObjectURL(file);
  link.download = name;
  link.click();
  // Some browsers read the file after the click.
  setTimeout(() => URL.revokeObjectURL(link.href), 60_000);
  return true;
}
