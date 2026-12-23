package com.fleetpulse.assistant.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DailyReportTextTest {
    private final Map<String, Long> counts = Map.of("SOS", 2L);

    @Test
    void rendersOnlyGroupedFactsAndSummary() {
        var text = new DailyReportText(messages -> {
            assertThat(messages).hasSize(2);
            assertThat(messages.getLast().text()).isEqualTo("SOS: 2");
            return "SOS activity was recorded.";
        });
        assertThat(text.render(counts)).isEqualTo("SOS activity was recorded.\n\nSOS: 2");
    }

    @Test
    void skipsModelOnEmptyDay() {
        var text = new DailyReportText(messages -> { throw new AssertionError(); });
        assertThat(text.render(Map.of())).isEqualTo("No events yesterday\n\nTotal events: 0");
    }

    @Test
    void keepsCountsWhenSummaryIsUnusable() {
        String expected = "Summary not available\n\nSOS: 2";
        for (String reply : new String[]{" ", "event ".repeat(121), "99 alerts"}) {
            assertThat(new DailyReportText(messages -> reply).render(counts)).isEqualTo(expected);
        }
        assertThat(new DailyReportText(messages -> "two alerts").render(counts))
                .isEqualTo("two alerts\n\nSOS: 2");
        var unavailable = new DailyReportText(messages -> { throw new IllegalStateException(); });
        assertThat(unavailable.render(counts)).isEqualTo(expected);
    }
}
