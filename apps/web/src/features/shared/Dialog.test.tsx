import { StrictMode } from "react";
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Dialog } from "./Dialog";

afterEach(cleanup);

function open(onSubmit?: () => void) {
  const onClose = vi.fn();
  render(
    <StrictMode>
      <Dialog title="New customer" onClose={onClose} onSubmit={onSubmit} actions={<button type="submit">Save</button>}>
        <input aria-label="Name" />
      </Dialog>
    </StrictMode>,
  );
  return onClose;
}

const dialog = () => screen.getByRole<HTMLDialogElement>("dialog");
// jsdom has no Escape for <dialog>: a browser answers to that key with close().
const pressEscape = () => act(async () => dialog().close());
const tapOutside = () => act(async () => void fireEvent.click(dialog()));
const write = () => fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Ana" } });

describe("Dialog", () => {
  it.each([
    ["Escape", pressEscape],
    ["a tap outside", tapOutside],
  ])("closes with %s when nothing is written", async (_, leave) => {
    const onClose = open(vi.fn());
    await act(async () => {});
    expect(onClose).not.toHaveBeenCalled();

    await leave();

    expect(onClose).toHaveBeenCalledOnce();
  });

  it("stays open with a tap inside", async () => {
    const onClose = open();

    await act(async () => void fireEvent.click(screen.getByLabelText("Name")));

    expect(dialog().open).toBe(true);
    expect(onClose).not.toHaveBeenCalled();
  });

  it.each([
    ["Escape", pressEscape],
    ["a tap outside", tapOutside],
  ])("asks before %s loses the text, and keeps it", async (_, leave) => {
    const onClose = open(vi.fn());
    write();

    await leave();
    expect(screen.getByRole("dialog", { name: "Discard changes?" })).toBeTruthy();
    expect(onClose).not.toHaveBeenCalled();

    await act(async () => void fireEvent.click(screen.getByRole("button", { name: "Keep editing" })));
    expect(dialog().getAttribute("aria-label")).toBe("New customer");
    expect(screen.getByLabelText<HTMLInputElement>("Name").value).toBe("Ana");
  });

  it("closes when the user discards the text", async () => {
    const onClose = open(vi.fn());
    write();
    await pressEscape();

    await act(async () => void fireEvent.click(screen.getByRole("button", { name: "Discard" })));

    expect(onClose).toHaveBeenCalledOnce();
  });
});
