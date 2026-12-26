package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.io.IOException;
import java.net.ProtocolException;
import java.nio.ByteBuffer;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Gt06LocationTest {

    @ParameterizedTest
    @ValueSource(strings = {Gt06Packets.LOCATION, Gt06Packets.ALARM})
    void readsTheLocationOfQuito(String packet) throws IOException {
        Gt06Location location = Gt06Location.of(content(packet));

        assertThat(location.recordedAt()).isEqualTo(Instant.parse("2026-12-15T03:35:00Z"));
        assertThat(location.lat()).isCloseTo(-0.180653, within(0.000001));
        assertThat(location.lon()).isCloseTo(-78.467834, within(0.000001));
        assertThat(location.speedKmh()).isEqualTo(36);
        assertThat(location.course()).isEqualTo(49);
        assertThat(location.satellites()).isEqualTo(13);
    }

    @Test
    void northAndEastArePositive() throws IOException {
        ByteBuffer content = content(Gt06Packets.LOCATION).putShort(16, (short) 0x1431);

        assertThat(Gt06Location.of(content).lat()).isPositive();
        assertThat(Gt06Location.of(content).lon()).isPositive();
    }

    @Test
    void aLocationWithoutGpsFixIsInvalid() {
        assertThatThrownBy(() -> Gt06Location.of(content(Gt06Packets.LOCATION_WITHOUT_FIX)))
                .isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void anImpossibleDateIsInvalid() throws IOException {
        ByteBuffer content = content(Gt06Packets.LOCATION).put(1, (byte) 13);

        assertThatThrownBy(() -> Gt06Location.of(content)).isInstanceOf(InvalidPositionException.class);
    }

    @Test
    void aShortPacketIsRejected() {
        assertThatThrownBy(() -> Gt06Location.of(ByteBuffer.allocate(17))).isInstanceOf(ProtocolException.class);
    }

    private static ByteBuffer content(String packet) throws IOException {
        return Gt06Packets.read(packet).orElseThrow().content();
    }
}
