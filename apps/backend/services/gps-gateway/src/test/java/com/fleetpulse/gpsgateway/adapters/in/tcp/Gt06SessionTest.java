package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Signal;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.io.IOException;
import java.net.ProtocolException;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

class Gt06SessionTest {
    private final RecordedTracker tracker = new RecordedTracker();
    private final Gt06Session session = new Gt06Session(tracker.useCase, tracker.panicButton);

    @Test
    void theIgnitionIsUnknownUntilTheFirstStatus() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.LOCATION, Gt06Packets.ENGINE_ON, Gt06Packets.LOCATION,
                Gt06Packets.ENGINE_OFF, Gt06Packets.LOCATION);

        assertThat(tracker.positions).extracting(Position::ignition).containsExactly(null, true, false);
        assertThat(tracker.positions).extracting(Position::imei).containsOnly(Gt06Packets.IMEI);
        assertThat(tracker.statuses).containsExactly(
                new DeviceStatus(true, 100, true, Signal.GOOD, null), new DeviceStatus(false, 100, true, Signal.GOOD, null));
    }

    @Test
    void anAlarmHasTheIgnitionAndThePosition() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.ALARM);

        assertThat(tracker.statuses).containsExactly(new DeviceStatus(true, 100, true, Signal.WEAK, null));
        assertThat(tracker.positions).extracting(Position::ignition).containsExactly(true);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void theCodeOfAnAlarmIsInTheLogWithoutTheImei(CapturedOutput log) throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.ALARM);

        assertThat(log).contains("GPS alarm 0x4C, flags 0x46, IMEI ending in 0099").doesNotContain(Gt06Packets.IMEI);
    }

    @Test
    void onlyThePanicButtonAsksForHelp() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.ALARM);
        assertThat(tracker.panics).isEmpty();

        receive(Gt06Packets.PANIC_BUTTON);
        assertThat(tracker.panics).containsExactly(Optional.of(tracker.positions.getLast()));
    }

    @Test
    void thePanicButtonWorksWithoutGpsFix() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.PANIC_BUTTON_WITHOUT_FIX);
        assertThat(tracker.panics).containsExactly(Optional.empty());
    }

    @Test
    void anAlarmWithoutCodeDoesNotFail() {
        var shortAlarm = new Gt06Frame(Gt06Frame.ALARM, ByteBuffer.allocate(29), 1);

        assertThat(shortAlarm.alarmCode()).isEqualTo("without code");
        assertThat(shortAlarm.isPanicButton()).isFalse();
    }

    @Test
    void aPositionWithoutGpsFixIsRejectedAndTheSessionGoesOn() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.LOCATION_WITHOUT_FIX, Gt06Packets.LOCATION);

        assertThat(tracker.positions).extracting(Position::satellites).containsExactly(13);
        assertThat(tracker.statuses).isEmpty();
    }

    @Test
    void aConnectedTrackerWithoutGpsFixTellsThatItSeesNoSatellites() throws IOException {
        receive(Gt06Packets.LOGIN, Gt06Packets.ENGINE_ON, Gt06Packets.LOCATION_WITHOUT_FIX);

        assertThat(tracker.positions).isEmpty();
        assertThat(tracker.statuses).last().isEqualTo(new DeviceStatus(true, null, null, null, Signal.NONE));
    }

    @Test
    void anUnknownImeiClosesTheConnectionAndIsNotInTheMessage() {
        assertThatThrownBy(() -> receive(Gt06Packets.UNKNOWN_LOGIN)).isInstanceOf(ProtocolException.class)
                .hasMessageEndingWith(" 0088").hasMessageNotContaining("350000000000088");
    }

    @Test
    void aPacketBeforeTheLoginClosesTheConnection() {
        assertThatThrownBy(() -> receive(Gt06Packets.LOCATION)).isInstanceOf(ProtocolException.class);
        assertThat(tracker.positions).isEmpty();
    }

    private void receive(String... packets) throws IOException {
        for (String packet : packets) {
            session.handle(Gt06Packets.read(packet).orElseThrow());
        }
    }
}
