package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.HexFormat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** A real TCP client against the server, on a free port. */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(10)
class Gt06ServerTest {
    private static final byte[] ACK = HexFormat.of().parseHex(Gt06Packets.LOGIN_ACK);

    private final RecordedTracker tracker = new RecordedTracker();
    private final Gt06Server server = new Gt06Server(0, tracker.useCase, tracker.panicButton);

    @BeforeEach
    void start() {
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    @Test
    void answersTheLoginAndHidesTheImei(CapturedOutput output) throws IOException {
        try (Socket tracker = connect()) {
            assertThat(answerTo(tracker, Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
        server.stop();
        assertThat(output).doesNotContain("350000000000099");
    }

    @Test
    void ignoresAPacketWithAWrongCrcAndKeepsTheConnection() throws IOException {
        try (Socket tracker = connect()) {
            String wrongCrc = Gt06Packets.LOGIN.replace("d6f0", "d6f1");
            assertThat(answerTo(tracker, wrongCrc + Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
    }

    @Test
    void closesTheConnectionOfAnUnknownImeiWithoutAnswer() throws IOException {
        try (Socket tracker = connect()) {
            assertThat(answerTo(tracker, Gt06Packets.UNKNOWN_LOGIN)).isEmpty();
        }
    }

    @Test
    void closesAConnectionThatIsNotGt06() throws IOException {
        try (Socket client = connect()) {
            assertThat(answerTo(client, "474554202f20")).isEmpty();
        }
    }

    @Test
    void stopClosesTheTrackersAndItCanStartAgain() throws IOException {
        try (Socket tracker = connect()) {
            answerTo(tracker, Gt06Packets.LOGIN);
            server.stop();
            assertThat(tracker.getInputStream().read()).isEqualTo(-1);
        }
        server.start();
        try (Socket tracker = connect()) {
            assertThat(answerTo(tracker, Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
    }

    private Socket connect() throws IOException {
        return new Socket(InetAddress.getLoopbackAddress(), server.localPort());
    }

    private static byte[] answerTo(Socket tracker, String hex) throws IOException {
        tracker.getOutputStream().write(HexFormat.of().parseHex(hex));
        return tracker.getInputStream().readNBytes(ACK.length);
    }
}
