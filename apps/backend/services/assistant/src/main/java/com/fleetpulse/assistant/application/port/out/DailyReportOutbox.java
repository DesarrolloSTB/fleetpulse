package com.fleetpulse.assistant.application.port.out;

import java.time.LocalDate;

public interface DailyReportOutbox {
    void enqueue(DailyReportFacts.Account account, LocalDate date, String text);
}
