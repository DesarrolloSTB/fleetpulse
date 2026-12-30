import type { AskResult } from "../model/assistant";
import { apiPost } from "./apiClient";

/** POST /assistant/ask (FTW-78): only the account admin with the Business plan. The conversation id continues the same talk. */
export function askAssistant(accessToken: string, question: string, conversationId?: string): Promise<AskResult> {
  return apiPost<AskResult>("/assistant/ask", accessToken, { question, conversationId });
}
