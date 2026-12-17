package com.fleetpulse.gpsgateway.adapters.in.tcp;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/** TCP entry of the GS10G trackers. It answers the login; FTW-171 reads the other packets. */
@Component
class Gt06Server implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(Gt06Server.class);
    private static final int LOGIN_TIMEOUT_MS = 30_000;
    /** A parked truck sends its position every 30 minutes. */
    private static final int IDLE_TIMEOUT_MS = 35 * 60_000;

    private final int port;
    private ServerSocket server;
    private ExecutorService connections;

    Gt06Server(@Value("${gps.tcp.port}") int port) {
        this.port = port;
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
                connections.execute(() -> serve(tracker));
            } catch (IOException e) {
                if (!listener.isClosed()) {
                    log.warn("GPS connection not accepted", e);
                }
            }
        }
    }

    private void serve(Socket tracker) {
        try (tracker) {
            tracker.setSoTimeout(LOGIN_TIMEOUT_MS);
            var in = new DataInputStream(new BufferedInputStream(tracker.getInputStream()));
            while (isRunning()) {
                Optional<Gt06Frame> login = Gt06Frame.read(in).filter(frame -> frame.type() == Gt06Frame.LOGIN);
                if (login.isPresent()) {
                    String imei = login.get().imei();
                    tracker.getOutputStream().write(login.get().ack());
                    tracker.setSoTimeout(IDLE_TIMEOUT_MS);
                    log.info("GPS tracker connected, IMEI ending in {}", imei.substring(imei.length() - 4));
                }
            }
        } catch (IOException e) {
            log.info("GPS connection closed: {}", e.toString());
        }
    }
}
