package com.fleetpulse.gpsgateway.adapters.in.tcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.BooleanSupplier;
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
    private static final String LOOPBACK = InetAddress.getLoopbackAddress().getHostAddress();
    private static final int DEFAULT_MAX_CONNECTIONS = 1000;
    private static final int DEFAULT_MAX_CONNECTIONS_PER_ADDRESS = 50;

    private final RecordedTracker tracker = new RecordedTracker();
    private Gt06Server server;

    @BeforeEach
    void start() {
        server = new Gt06Server(0, DEFAULT_MAX_CONNECTIONS, DEFAULT_MAX_CONNECTIONS_PER_ADDRESS,
                tracker.useCase, tracker.panicButton);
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

    @Test
    void rejectsAConnectionOverThePerAddressLimit() throws IOException {
        Gt06Server limited = new Gt06Server(0, DEFAULT_MAX_CONNECTIONS, 1, tracker.useCase, tracker.panicButton);
        limited.start();
        try (Socket first = connect(limited)) {
            assertThat(answerTo(first, Gt06Packets.LOGIN)).isEqualTo(ACK);
            try (Socket second = connect(limited)) {
                assertThat(readByte(second)).isEqualTo(-1); // closed at once
            }
        }
        // After the first connection closes, its slot is released and a new one is accepted.
        assertThat(waitUntil(() -> limited.connectionsFrom(LOOPBACK) == 0)).isTrue();
        try (Socket next = connect(limited)) {
            assertThat(answerTo(next, Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
        limited.stop();
    }

    @Test
    void rejectsAConnectionOverTheTotalLimit() throws IOException {
        Gt06Server limited = new Gt06Server(0, 2, DEFAULT_MAX_CONNECTIONS_PER_ADDRESS, tracker.useCase,
                tracker.panicButton);
        limited.start();
        try (Socket first = connect(limited)) {
            assertThat(answerTo(first, Gt06Packets.LOGIN)).isEqualTo(ACK);
            try (Socket second = connect(limited)) {
                assertThat(answerTo(second, Gt06Packets.LOGIN)).isEqualTo(ACK);
                try (Socket third = connect(limited)) {
                    assertThat(readByte(third)).isEqualTo(-1); // closed at once
                }
            }
            // After the second connection closes, its slot is released.
            assertThat(waitUntil(() -> limited.openConnections() == 1)).isTrue();
        }
        // After the first connection closes, a new one is accepted.
        assertThat(waitUntil(() -> limited.openConnections() == 0)).isTrue();
        try (Socket next = connect(limited)) {
            assertThat(answerTo(next, Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
        limited.stop();
    }

    @Test
    void releasesEverySlotAndRemovesTheAddressWhenTheConnectionCloses() throws IOException {
        try (Socket tracker = connect()) {
            assertThat(answerTo(tracker, Gt06Packets.LOGIN)).isEqualTo(ACK);
        }
        assertThat(waitUntil(() -> server.openConnections() == 0)).isTrue();
        assertThat(waitUntil(() -> server.connectionsFrom(LOOPBACK) == 0)).isTrue();
    }

    @Test
    void countsConcurrentConnectionsAndReleasesThemAll() throws IOException {
        Gt06Server limited = new Gt06Server(0, 100, 100, tracker.useCase, tracker.panicButton);
        limited.start();
        // All open first, so the server counts them at the same time.
        List<Socket> trackers = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            trackers.add(connect(limited));
        }
        assertThat(waitUntil(() -> limited.openConnections() == 40)).isTrue();
        assertThat(waitUntil(() -> limited.connectionsFrom(LOOPBACK) == 40)).isTrue();
        trackers.forEach(tracker -> {
            try {
                tracker.close();
            } catch (IOException ignored) {
            }
        });
        assertThat(waitUntil(() -> limited.openConnections() == 0)).isTrue();
        assertThat(waitUntil(() -> limited.connectionsFrom(LOOPBACK) == 0)).isTrue();
        limited.stop();
    }

    private Socket connect(Gt06Server server) throws IOException {
        return new Socket(InetAddress.getLoopbackAddress(), server.localPort());
    }

    private Socket connect() throws IOException {
        return connect(server);
    }

    private static int readByte(Socket socket) throws IOException {
        return socket.getInputStream().read();
    }

    private static byte[] answerTo(Socket tracker, String hex) throws IOException {
        tracker.getOutputStream().write(HexFormat.of().parseHex(hex));
        return tracker.getInputStream().readNBytes(ACK.length);
    }

    /** Waits for a condition instead of sleeping a fixed time. */
    private static boolean waitUntil(BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }
}
