import { useEffect, useRef, useState, type FormEvent } from "react";
import { Button } from "@fleetpulse/ui";
import sparklesIcon from "../../assets/sparkles.svg";
import type { AskResult } from "../../model/assistant";
import { ApiError } from "../../services/apiClient";
import { askAssistant } from "../../services/assistantService";
import { SHELL_TEXTS } from "../../shell/texts";
import { TopBar } from "../../shell/TopBar";
import { useTexts } from "../shared/language";
import { EmptyState } from "../shared/ListStates";
import { ASSISTANT_TEXTS } from "./texts";

/** One question. Without a result and without an error, its answer is on the way. */
export interface Turn {
  question: string;
  result?: AskResult;
  error?: unknown;
}

export interface AssistantPageProps {
  accessToken: string;
  /** The questions of this visit. The app keeps them, so they are still here after another section. */
  turns: Turn[];
  onTurns: (turns: Turn[]) => void;
}

const statusOf = (error: unknown) => (error instanceof ApiError ? error.status : undefined);

// View: "16 AI assistant" of the Figma operator app, without the search and the email (FTW-235).
export function AssistantPage({ accessToken, turns, onTurns }: AssistantPageProps) {
  const t = useTexts(ASSISTANT_TEXTS);
  const { assistant: title } = useTexts(SHELL_TEXTS);
  const [question, setQuestion] = useState("");
  const lastTurn = useRef<HTMLDivElement>(null);
  const last = turns.at(-1);
  const waiting = last !== undefined && !last.result && !last.error;

  // With braces: new browsers return a promise here, and React would use it as the cleanup.
  useEffect(() => {
    lastTurn.current?.scrollIntoView?.({ block: "start" });
  }, [turns]);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const text = question.trim();
    if (!text || waiting) return;
    const finish = (end: Partial<Turn>) => onTurns([...turns, { question: text, ...end }]);
    finish({});
    setQuestion("");
    try {
      const conversation = turns.filter(({ result }) => result).at(-1)?.result?.conversationId;
      finish({ result: await askAssistant(accessToken, text, conversation) });
    } catch (error) {
      finish({ error });
      // To send it again without writing it again.
      setQuestion((current) => current || text);
    }
  }

  function answerOf({ result, error }: Turn) {
    if (result?.answer) return result.answer;
    if (!result && !error) return t.waiting;
    if (statusOf(error) === 503) return t.unavailable;
    return statusOf(error) === 403 ? t.notAllowed : t.failed;
  }

  return (
    <>
      <TopBar title={title} />
      <div className="fp-content fp-assistant">
        {turns.length === 0 && (
          <EmptyState icon={sparklesIcon} title={t.empty}>
            {t.emptyText}
          </EmptyState>
        )}
        <div className="fp-assistant__log" role="log" aria-label={t.conversation}>
          {turns.map((turn, index) => (
            <div key={index} ref={turn === last ? lastTurn : undefined}>
              <p className="fp-assistant__question">{turn.question}</p>
              <p className="fp-assistant__answer">
                <span className="fp-icon" style={{ maskImage: `url("${sparklesIcon}")` }} aria-hidden="true" />
                {/* React writes it as text: the HTML of an answer never runs. */}
                <span>{answerOf(turn)}</span>
              </p>
            </div>
          ))}
        </div>
        <form className="fp-assistant__form" onSubmit={(event) => void submit(event)}>
          <input
            aria-label={t.question}
            placeholder={t.placeholder}
            maxLength={500}
            autoComplete="off"
            value={question}
            onChange={(event) => setQuestion(event.target.value)}
          />
          <Button type="submit" disabled={waiting || !question.trim()}>
            {t.send}
          </Button>
        </form>
      </div>
    </>
  );
}
