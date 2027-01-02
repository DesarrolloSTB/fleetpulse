package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.application.usecase.PressPanicButtonUseCase;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/** TCP entry of the GS10G trackers: one virtual thread and one {@link Gt06Session} per connection. */
@Component
class Gt06Server implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(Gt06Server.class);
    private static final int LOGIN_TIMEOUT_MS = 30_000;
    /** A parked truck sends its position every 30 minutes. */
    private static final int IDLE_TIMEOUT_MS = 35 * 60_000;

    private final int port;
    private final int maxConnections;
    private final int maxConnectionsPerAddress;
    private final IngestTrackerDataUseCase ingest;
    private final PressPanicButtonUseCase panicButton;
    private ServerSocket server;
    private ExecutorService connections;
    /** One slot per open connection, counted in total and per remote IP address. */
    private final AtomicInteger openConnections = new AtomicInteger();
    private final ConcurrentHashMap<String, Integer> connectionsPerAddress = new ConcurrentHashMap<>();

    Gt06Server(@Value("${gps.tcp.port}") int port,
               @Value("${gps.tcp.max-connections}") int maxConnections,
               @Value("${gps.tcp.max-connections-per-address}") int maxConnectionsPerAddress,
               IngestTrackerDataUseCase ingest,
               PressPanicButtonUseCase panicButton) {
        this.port = port;
        this.maxConnections = maxConnections;
        this.maxConnectionsPerAddress = maxConnectionsPerAddress;
        this.ingest = ingest;
        this.panicButton = panicButton;
    }

    @Override
    public void start() {
        try {
            server = new ServerSocket(port);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot listen on the GPS TCP port " + port, e);
        }
        connections = Executors.newVirtualThreadPerTaskExecutor();
        ServerSocket listener = server;
        connections.execute(() -> accept(listener));
        log.info("Listening for GPS trackers on TCP port {}", localPort());
    }

    @Override
    public void stop() {
        try {
            server.close();
        } catch (IOException e) {
            log.warn("GPS TCP port not closed", e);
        }
        // The interrupt closes the sockets that the virtual threads are reading.
        connections.shutdownNow();
    }

    @Override
    public boolean isRunning() {
        return server != null && !server.isClosed();
    }

    int localPort() {
        return server.getLocalPort();
    }

    private void accept(ServerSocket listener) {
        while (!listener.isClosed()) {
            try {
                Socket tracker = listener.accept();
                try {
                    connections.execute(() -> serve(tracker));
                } catch (RejectedExecutionException e) {
                    // The server is shutting down: no slot was taken, nothing to release.
                    log.warn("GPS connection not served: executor shut down");
                    closeQuietly(tracker);
                }
            } catch (IOException e) {
                if (!listener.isClosed()) {
                    log.warn("GPS connection not accepted", e);
                }
            }
        }
    }

    private void serve(Socket tracker) {
        String address = tracker.getInetAddress().getHostAddress();
        if (!acquireSlot(address)) {
            closeQuietly(tracker);
            return;
        }
        try (tracker) {
            tracker.setSoTimeout(LOGIN_TIMEOUT_MS);
            var in = new DataInputStream(new BufferedInputStream(tracker.getInputStream()));
            var session = new Gt06Session(ingest, panicButton);
            while (isRunning()) {
                Optional<Gt06Frame> frame = Gt06Frame.read(in);
                if (frame.isPresent()) {
                    session.handle(frame.get());
                    tracker.setSoTimeout(IDLE_TIMEOUT_MS);
                    if (frame.get().needsAck()) {
                        tracker.getOutputStream().write(frame.get().ack());
                    }
                }
            }
        } catch (IOException e) {
            log.info("GPS connection closed: {}", e.toString());
        } catch (RuntimeException e) {
            // For example, the database does not answer: the tracker connects again by itself.
            log.error("GPS connection closed by an error", e);
        } finally {
            releaseSlot(address);
        }
    }

    /** Takes one slot. Over a limit it gives the slot back and returns false. */
    private boolean acquireSlot(String address) {
        int total = openConnections.incrementAndGet();
        int fromAddress = connectionsPerAddress.merge(address, 1, Integer::sum);
        if (total <= maxConnections && fromAddress <= maxConnectionsPerAddress) {
            return true;
        }
        releaseSlot(address);
        log.warn("GPS connection rejected, too many open: total={} from {}={}", total, address, fromAddress);
        return false;
    }

    /** Removes the address with its last connection, so the map does not grow forever. */
    private void releaseSlot(String address) {
        openConnections.decrementAndGet();
        connectionsPerAddress.computeIfPresent(address, (key, count) -> count == 1 ? null : count - 1);
    }

    /** Closes a rejected connection without failing the accept loop. */
    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    int openConnections() {
        return openConnections.get();
    }

    int connectionsFrom(String address) {
        return connectionsPerAddress.getOrDefault(address, 0);
    }
}
