package com.ghostdeck.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.nio.ByteBuffer;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Maintains the WebSocket connection to the GhostDeck server.
 *
 * Reconnection: exponential back-off (1s → 2s → 4s → … → 30s max).
 * Heartbeat: sends HEARTBEAT every 5 seconds with CPU/mem stats.
 */
public class AgentWebSocketClient extends WebSocketClient {

    private static final Logger log = LoggerFactory.getLogger(AgentWebSocketClient.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final int[] BACKOFF_SECONDS = {1, 2, 4, 8, 16, 30};

    private final String deviceToken;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicInteger reconnectAttempts = new AtomicInteger(0);

    private InputInjector inputInjector;
    private ScreenCaptureThread captureThread;
    private ClipboardMonitor clipboardMonitor;

    private String sessionId;
    private Long deviceId;

    public AgentWebSocketClient(String serverUrl, String deviceToken) throws Exception {
        super(new URI(serverUrl + "/ws/agent?token=" + deviceToken));
        this.deviceToken = deviceToken;
    }

    @Override
    public void onOpen(ServerHandshake handshake) {
        log.info("Connected to server");
        reconnectAttempts.set(0);
        startHeartbeat();
        sendReady();
    }

    @Override
    public void onMessage(String message) {
        try {
            JsonNode node = JSON.readTree(message);
            String type = node.get("type").asText();
            switch (type) {
                case "SESSION_START"  -> handleSessionStart(node);
                case "SESSION_END"   -> handleSessionEnd(node);
                case "QUALITY_CHANGE" -> handleQualityChange(node);
                case "CLIPBOARD"     -> handleClipboard(node);
                default              -> log.debug("Unknown message type: {}", type);
            }
        } catch (Exception e) {
            log.warn("Failed to parse server message: {}", e.getMessage());
        }
    }

    @Override
    public void onMessage(ByteBuffer bytes) {
        // Server doesn't send binary to agent in v1
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        log.warn("Disconnected from server (code={}, reason={})", code, reason);
        if (captureThread != null) captureThread.pauseCapture();
        scheduleReconnect();
    }

    @Override
    public void onError(Exception ex) {
        log.error("WebSocket error: {}", ex.getMessage());
    }

    public void sendBinaryFrame(byte[] frame) {
        if (isOpen()) {
            send(frame);
        }
    }

    public void sendText(String message) {
        if (isOpen()) {
            send(message);
        }
    }

    public void disconnect() {
        scheduler.shutdownNow();
        close();
    }

    public void setInputInjector(InputInjector injector) { this.inputInjector = injector; }
    public void setCaptureThread(ScreenCaptureThread thread) { this.captureThread = thread; }
    public void setClipboardMonitor(ClipboardMonitor monitor) { this.clipboardMonitor = monitor; }

    private void sendReady() {
        java.awt.Dimension size = captureThread != null
                ? captureThread.getScreenSize()
                : new java.awt.Dimension(1920, 1080);
        String msg = String.format(
                "{\"type\":\"AGENT_READY\",\"screenWidth\":%d,\"screenHeight\":%d}",
                (int) size.getWidth(), (int) size.getHeight());
        sendText(msg);
    }

    private void startHeartbeat() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                double cpu = getCpuLoad();
                double mem = getMemUsage();
                sendText(String.format(
                        "{\"type\":\"HEARTBEAT\",\"cpu\":%.1f,\"mem\":%.1f}", cpu, mem));
            } catch (Exception e) {
                log.debug("Heartbeat error: {}", e.getMessage());
            }
        }, 5, 5, TimeUnit.SECONDS);
    }

    private void scheduleReconnect() {
        int attempt = reconnectAttempts.getAndIncrement();
        int delaySeconds = BACKOFF_SECONDS[Math.min(attempt, BACKOFF_SECONDS.length - 1)];
        log.info("Reconnecting in {}s (attempt {})", delaySeconds, attempt + 1);
        scheduler.schedule(() -> {
            try { reconnect(); } catch (Exception e) { log.error("Reconnect failed: {}", e.getMessage()); }
        }, delaySeconds, TimeUnit.SECONDS);
    }

    private void handleSessionStart(JsonNode node) {
        sessionId = node.get("sessionId").asText();
        int quality = node.has("quality") ? node.get("quality").asInt(70) : 70;
        log.info("Session started: {}", sessionId);
        if (captureThread != null) {
            captureThread.setQuality(20, quality);
            captureThread.startCapture();
        }
    }

    private void handleSessionEnd(JsonNode node) {
        log.info("Session ended: {}", sessionId);
        sessionId = null;
        if (captureThread != null) captureThread.pauseCapture();
    }

    private void handleQualityChange(JsonNode node) {
        int fps     = node.has("fps")         ? node.get("fps").asInt(20)         : 20;
        int quality = node.has("jpegQuality") ? node.get("jpegQuality").asInt(70) : 70;
        if (captureThread != null) captureThread.setQuality(fps, quality);
    }

    private void handleClipboard(JsonNode node) {
        String text = node.has("text") ? node.get("text").asText() : "";
        if (clipboardMonitor != null) clipboardMonitor.setRemoteClipboard(text);
    }

    // ── Input dispatch (called from onMessage for input events) ──────────────

    private void dispatchInput(JsonNode node) {
        if (inputInjector == null) return;
        String type = node.get("type").asText();
        switch (type) {
            case "MOUSE_MOVE"  -> inputInjector.mouseMove(node.get("x").asInt(), node.get("y").asInt());
            case "MOUSE_CLICK" -> inputInjector.mouseClick(node.get("x").asInt(), node.get("y").asInt(), node.get("button").asInt(1));
            case "KEY_DOWN"    -> inputInjector.keyDown(node.get("keyCode").asInt());
            case "KEY_UP"      -> inputInjector.keyUp(node.get("keyCode").asInt());
            case "SCROLL"      -> inputInjector.scroll(node.get("deltaY").asInt());
        }
    }

    private double getCpuLoad() {
        com.sun.management.OperatingSystemMXBean os =
                (com.sun.management.OperatingSystemMXBean)
                java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        double load = os.getCpuLoad();
        return load < 0 ? 0 : load * 100;
    }

    private double getMemUsage() {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory();
        long free  = rt.freeMemory();
        return ((double)(total - free) / total) * 100;
    }
}
