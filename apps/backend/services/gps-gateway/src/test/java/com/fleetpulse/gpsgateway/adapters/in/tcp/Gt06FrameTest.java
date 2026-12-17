package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.ProtocolException;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The packets are the examples of docs/specs/FTW-190.md, with an invented IMEI. */
class Gt06FrameTest {
    static final String LOGIN = "78780d0103500000000000990001d6f00d0a";
    static final String LOGIN_ACK = "787805010001d9dc0d0a";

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
        assertThat(read("78780a1306060411020004c5de0d0a").orElseThrow().ack())
                .isEqualTo(HexFormat.of().parseHex("787805130004be5c0d0a"));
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

    private static Optional<Gt06Frame> read(String hex) throws IOException {
        return Gt06Frame.read(new DataInputStream(new ByteArrayInputStream(HexFormat.of().parseHex(hex))));
    }
}
