package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.ALARM;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.ENGINE_OFF;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.ENGINE_ON;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.ENGINE_ON_ACK;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.LOGIN;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.LOGIN_ACK;
import static com.fleetpulse.gpsgateway.adapters.in.tcp.Gt06Packets.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Signal;
import java.io.IOException;
import java.net.ProtocolException;
import java.nio.ByteBuffer;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Gt06FrameTest {

    @Test
    void readsTheImeiOfALogin() throws IOException {
        Gt06Frame login = read(LOGIN).orElseThrow();

        assertThat(login.type()).isEqualTo(Gt06Frame.LOGIN);
        assertThat(login.serial()).isEqualTo(1);
        assertThat(login.imei()).isEqualTo("350000000000099");
    }

    @Test
    void theAckRepeatsTheTypeAndTheSerial() throws IOException {
        assertThat(read(LOGIN).orElseThrow().ack()).isEqualTo(HexFormat.of().parseHex(LOGIN_ACK));
        assertThat(read(ENGINE_ON).orElseThrow().ack()).isEqualTo(HexFormat.of().parseHex(ENGINE_ON_ACK));
    }

    @Test
    void readsALongPacket() throws IOException {
        Gt06Frame frame = read("79790006940a0002005c0d0a").orElseThrow();

        assertThat(frame.type()).isEqualTo(0x94);
        assertThat(frame.content().capacity()).isEqualTo(1);
        assertThat(frame.serial()).isEqualTo(2);
    }

    @Test
    void aPacketWithAWrongCrcIsEmpty() throws IOException {
        assertThat(read(LOGIN.replace("d6f0", "d6f1"))).isEmpty();
    }

    @Test
    void dataThatIsNotGt06IsRejected() {
        assertThatThrownBy(() -> read("474554202f20")).isInstanceOf(ProtocolException.class);
        assertThatThrownBy(() -> read("787804010001")).isInstanceOf(ProtocolException.class);
        assertThatThrownBy(() -> read(LOGIN.replace("0d0a", "0000"))).isInstanceOf(ProtocolException.class);
    }

    @Test
    void aLoginWithoutImeiIsRejected() throws IOException {
        Gt06Frame frame = read(LOGIN_ACK).orElseThrow();

        assertThatThrownBy(frame::imei).isInstanceOf(ProtocolException.class);
    }

    @Test
    void theStatusAndTheAlarmTellTheEngineTheBatteryAndThePower() throws IOException {
        assertThat(read(ENGINE_ON).orElseThrow().deviceStatus())
                .isEqualTo(new DeviceStatus(true, 100, true, Signal.GOOD, null));
        assertThat(read(ENGINE_OFF).orElseThrow().deviceStatus())
                .isEqualTo(new DeviceStatus(false, 100, true, Signal.GOOD, null));
        assertThat(read(ALARM).orElseThrow().deviceStatus())
                .isEqualTo(new DeviceStatus(true, 100, true, Signal.WEAK, null));
        assertThatThrownBy(read(LOGIN_ACK).orElseThrow()::deviceStatus).isInstanceOf(ProtocolException.class);
    }

    @Test
    void readsATrackerWithoutPowerAndAnUnknownBatteryLevel() throws IOException {
        assertThat(status(0b010, 2)).isEqualTo(new DeviceStatus(true, 15, false));
        assertThat(status(0b100, 0)).isEqualTo(new DeviceStatus(false, 0, true));
        assertThat(status(0b100, 7)).isEqualTo(new DeviceStatus(false, null, true));
    }

    @ParameterizedTest
    @CsvSource({"0, NONE", "1, WEAK", "2, WEAK", "3, GOOD", "4, GOOD", "9,"})
    void readsTheLevelOfTheMobileSignal(int level, @Nullable Signal expected) throws IOException {
        var frame = new Gt06Frame(Gt06Frame.STATUS, ByteBuffer.wrap(new byte[] {0, 6, (byte) level}), 1);

        assertThat(frame.deviceStatus().mobileSignal()).isEqualTo(expected);
    }

    private static DeviceStatus status(int flags, int level) throws IOException {
        return new Gt06Frame(Gt06Frame.STATUS, ByteBuffer.wrap(new byte[] {(byte) flags, (byte) level}), 1).deviceStatus();
    }
}
