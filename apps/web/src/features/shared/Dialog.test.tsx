import { StrictMode } from "react";
import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { Dialog } from "./Dialog";

afterEach(cleanup);

function open() {
  const onClose = vi.fn();
  render(
    <StrictMode>
      <Dialog title="New customer" onClose={onClose} actions={<button type="submit">Save</button>}>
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

describe("Dialog", () => {
  it.each([
    ["Escape", pressEscape],
    ["a tap outside", tapOutside],
  ])("closes with %s", async (_, leave) => {
    const onClose = open();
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
});
