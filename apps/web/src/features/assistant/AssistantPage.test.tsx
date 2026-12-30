import { useState } from "react";
import { afterEach, expect, it, vi } from "vitest";
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { ApiError } from "../../services/apiClient";
import { askAssistant } from "../../services/assistantService";
import { AssistantPage, type Turn } from "./AssistantPage";

vi.mock("../../services/assistantService", () => ({ askAssistant: vi.fn() }));

function Page() {
  const [turns, setTurns] = useState<Turn[]>([]);
  return <AssistantPage accessToken="t" turns={turns} onTurns={setTurns} />;
}

const box = () => screen.getByLabelText<HTMLInputElement>("Your question");
function send(question: string) {
  fireEvent.change(box(), { target: { value: question } });
  fireEvent.click(screen.getByRole("button", { name: "Send" }));
}

// As the new browsers do.
Element.prototype.scrollIntoView = vi.fn(() => Promise.resolve()) as never;

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

it("answers as plain text and continues the conversation", async () => {
  vi.mocked(askAssistant).mockResolvedValue({ answer: "Two <b>alerts</b>", conversationId: "c1", sources: [] });
  render(<Page />);
  expect(box().maxLength).toBe(500);
  send("  Which alerts did PBA-1234 have?  ");
  expect(screen.getByText("Looking for the answer…")).toBeTruthy();
  // One question at a time.
  fireEvent.change(box(), { target: { value: "And yesterday?" } });
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Send" }).disabled).toBe(true);
  expect(await screen.findByText("Two <b>alerts</b>")).toBeTruthy();
  send("And yesterday?");
  await screen.findAllByText("Two <b>alerts</b>");
  expect(vi.mocked(askAssistant).mock.calls).toEqual([
    ["t", "Which alerts did PBA-1234 have?", undefined],
    ["t", "And yesterday?", "c1"],
  ]);
  expect(screen.getByText("Which alerts did PBA-1234 have?")).toBeTruthy();
});

it.each([
  ["the model is off", new ApiError(503, "ASSISTANT_UNAVAILABLE"), "The assistant is not available now. Try again later."],
  ["the account cannot use it", new ApiError(403, "ACCOUNT_NOT_ACTIVE"), /Your account cannot use the assistant/],
  ["there is no connection", new TypeError("Failed to fetch"), "Could not get an answer. Try again."],
])("says it when %s and keeps the question to send it again", async (_, error, message) => {
  vi.mocked(askAssistant).mockRejectedValue(error);
  render(<Page />);
  send("Any alert?");
  expect(await screen.findByText(message)).toBeTruthy();
  expect(box().value).toBe("Any alert?");
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Send" }).disabled).toBe(false);
});
