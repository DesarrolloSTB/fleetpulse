package com.fleetpulse.assistant.application.port.out;

import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.List;

/** Outbound port: sends the full prompt (system message first, user question last) and returns the text. */
public interface ChatModelPort {

    String complete(List<ChatMessage> messages);
}
