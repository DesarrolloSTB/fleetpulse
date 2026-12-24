package com.fleetpulse.assistant.application.port.out;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface DailyReportFacts {
    record Account(UUID id, List<String> recipients, Map<String, Long> counts) {}
    List<Account> read(LocalDate date, ZoneId zone);
}
