package com.fleetpulse.gpsgateway.domain.position;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class PositionTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

    @Test
    void convertsKnotsToKmhAndUnixSecondsToInstant() {
        Position position = Position.fromOsmand(" 356938035643809 ", -0.22, -78.49,
                NOW.getEpochSecond(), 10.0, 90.0, NOW);

        assertThat(position.imei()).isEqualTo("356938035643809");
        assertThat(position.recordedAt()).isEqualTo(NOW);
        assertThat(position.speedKmh()).isEqualTo(18.52);
        assertThat(position.bearing()).isEqualTo(90.0);
    }

    @Test
    void speedAndBearingAreOptional() {
        Position position = Position.fromOsmand("1", 0, 0, NOW.getEpochSecond(), null, null, NOW);
        assertThat(position.speedKmh()).isNull();
        assertThat(position.bearing()).isNull();
    }

    @Test
    void acceptsTheCoordinateLimits() {
        Position position = Position.fromOsmand("1", 90, -180, NOW.getEpochSecond(), null, null, NOW);
        assertThat(position.lat()).isEqualTo(90);
    }

    @Test
    void rejectsCoordinatesOutOfRange() {
        assertThatThrownBy(() -> Position.fromOsmand("1", 90.1, 0, NOW.getEpochSecond(), null, null, NOW))
                .isInstanceOf(InvalidPositionException.class);
        assertThatThrownBy(() -> Position.fromOsmand("1", 0, -180.1, NOW.getEpochSecond(), null, null, NOW))
                .isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void allowsFiveMinutesOfClockSkewButNotMore() {
        long fiveMinutesAhead = NOW.plusSeconds(300).getEpochSecond();
        assertThat(Position.fromOsmand("1", 0, 0, fiveMinutesAhead, null, null, NOW).recordedAt())
                .isEqualTo(NOW.plusSeconds(300));
        assertThatThrownBy(() -> Position.fromOsmand("1", 0, 0, fiveMinutesAhead + 1, null, null, NOW))
                .isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void rejectsMillisecondsAndZeroTimestamps() {
        assertThatThrownBy(() -> Position.fromOsmand("1", 0, 0, NOW.toEpochMilli(), null, null, NOW))
                .isInstanceOf(InvalidPositionException.class).hasMessageContaining("seconds");
        assertThatThrownBy(() -> Position.fromOsmand("1", 0, 0, 0, null, null, NOW))
                .isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void rejectsABlankImei() {
        assertThatThrownBy(() -> Position.fromOsmand(" ", 0, 0, NOW.getEpochSecond(), null, null, NOW))
                .isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void rejectsControlCharactersInImeiWithoutRepeatingTheValue() {
        for (String invalid : new String[] {
                "\0", "123\0abc", "'\"\0<scrIpt>test", "123\nabc", "123\u001fabc", "123\u007fabc"}) {
            assertThatThrownBy(() -> Position.fromOsmand(invalid, 0, 0, NOW.getEpochSecond(), null, null, NOW))
                    .isInstanceOf(InvalidPositionException.class)
                    .satisfies(error -> {
                        assertThat(error.getMessage()).doesNotContain(invalid);
                        assertThat(error.getMessage()).doesNotContain("scrIpt");
                        assertThat(error.getMessage()).doesNotContain("123");
                    });
        }
    }
}
