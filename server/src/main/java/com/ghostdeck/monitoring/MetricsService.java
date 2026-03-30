package com.ghostdeck.monitoring;

import com.ghostdeck.websocket.WebSocketSessionRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Registers and updates custom GhostDeck metrics for Prometheus scraping.
 *
 * Metrics:
 *   ghostdeck_active_sessions         (gauge)
 *   ghostdeck_ws_connections{role}    (gauge — agent / client)
 *   ghostdeck_frame_relay_bytes_total (counter)
 *   ghostdeck_frame_drop_total        (counter)
 *   ghostdeck_reconnect_total{result} (counter — success / failure)
 */
@Service
@RequiredArgsConstructor
public class MetricsService {

    private final MeterRegistry registry;
    private final WebSocketSessionRegistry wsRegistry;

    private final AtomicInteger activeSessions = new AtomicInteger(0);

    private Counter frameRelayBytes;
    private Counter frameDrops;
    private Counter reconnectSuccess;
    private Counter reconnectFailure;

    @PostConstruct
    public void init() {
        Gauge.builder("ghostdeck_active_sessions", activeSessions, AtomicInteger::get)
                .description("Number of currently active remote sessions")
                .register(registry);

        Gauge.builder("ghostdeck_ws_connections", wsRegistry, r -> r.agentCount())
                .tag("role", "agent")
                .description("Number of connected PC agents")
                .register(registry);

        Gauge.builder("ghostdeck_ws_connections", wsRegistry, r -> r.clientCount())
                .tag("role", "client")
                .description("Number of connected browser clients")
                .register(registry);

        frameRelayBytes = Counter.builder("ghostdeck_frame_relay_bytes_total")
                .description("Total bytes of screen frames relayed")
                .register(registry);

        frameDrops = Counter.builder("ghostdeck_frame_drop_total")
                .description("Number of frames dropped due to backpressure")
                .register(registry);

        reconnectSuccess = Counter.builder("ghostdeck_reconnect_total")
                .tag("result", "success")
                .description("Successful reconnections")
                .register(registry);

        reconnectFailure = Counter.builder("ghostdeck_reconnect_total")
                .tag("result", "failure")
                .description("Failed reconnections")
                .register(registry);
    }

    public void sessionCreated()      { activeSessions.incrementAndGet(); }
    public void sessionClosed()       { activeSessions.decrementAndGet(); }
    public void frameRelayed(long b)  { frameRelayBytes.increment(b); }
    public void frameDrop()           { frameDrops.increment(); }
    public void reconnectSuccess()    { reconnectSuccess.increment(); }
    public void reconnectFailure()    { reconnectFailure.increment(); }
    public void agentConnected()      { /* reflected via wsRegistry gauge */ }
    public void agentDisconnected()   { /* reflected via wsRegistry gauge */ }
    public void clientConnected()     { /* reflected via wsRegistry gauge */ }
    public void clientDisconnected()  { /* reflected via wsRegistry gauge */ }
}
