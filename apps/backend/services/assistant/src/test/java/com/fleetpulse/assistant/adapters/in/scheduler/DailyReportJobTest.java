package com.fleetpulse.assistant.adapters.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.assistant.application.port.out.DailyReportFacts;
import com.fleetpulse.assistant.application.port.out.DailyReportFacts.Account;
import com.fleetpulse.assistant.application.usecase.DailyReportText;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FTW-118: one account without recipients or with a failure does not stop the others. */
class DailyReportJobTest {

    @Test
    void queuesYesterdayForEveryAccountThatCanReceiveIt() {
        var failing = new Account(UUID.randomUUID(), List.of("a@example.invalid"), Map.of());
        var silent = new Account(UUID.randomUUID(), List.of(), Map.of());
        var ready = new Account(UUID.randomUUID(), List.of("b@example.invalid"), Map.of());
        var asked = new ArrayList<LocalDate>();
        DailyReportFacts facts = (date, zone) -> {
            asked.add(date);
            return List.of(failing, silent, ready);
        };
        var queued = new ArrayList<Account>();
        var text = new DailyReportText(messages -> { throw new AssertionError(); });

        new DailyReportJob(facts, text, (account, date, report) -> {
            if (account.equals(failing)) throw new IllegalStateException("database down");
            queued.add(account);
        }).run();

        assertThat(queued).containsExactly(ready);
        assertThat(asked).containsExactly(LocalDate.now(ZoneId.of("America/Guayaquil")).minusDays(1));
    }
}
