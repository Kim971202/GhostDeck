package com.ghostdeck.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.*;
import java.util.Scanner;

/**
 * GhostDeck PC Agent entry point.
 *
 * Lifecycle:
 *  1. Load device_token from config (or prompt for registration code)
 *  2. Connect to server via WebSocket (AgentWebSocketClient)
 *  3. Start ScreenCaptureThread + ClipboardMonitor
 *  4. Install system tray icon for status/quit
 */
public class AgentMain {

    private static final Logger log = LoggerFactory.getLogger(AgentMain.class);

    public static void main(String[] args) throws Exception {
        log.info("GhostDeck Agent starting…");

        ConfigStore config = new ConfigStore();

        String deviceToken = config.getDeviceToken();
        if (deviceToken == null) {
            deviceToken = registerDevice(config);
        }

        String serverUrl = config.getServerUrl();
        AgentWebSocketClient wsClient = new AgentWebSocketClient(serverUrl, deviceToken);
        InputInjector inputInjector = new InputInjector();
        ScreenCaptureThread captureThread = new ScreenCaptureThread(wsClient);
        ClipboardMonitor clipboardMonitor = new ClipboardMonitor(wsClient);

        wsClient.setInputInjector(inputInjector);
        wsClient.setCaptureThread(captureThread);

        wsClient.connect();
        captureThread.start();
        clipboardMonitor.start();

        installTrayIcon(wsClient, captureThread, clipboardMonitor);
        log.info("Agent ready. Server: {}", serverUrl);
    }

    private static String registerDevice(ConfigStore config) {
        System.out.print("Enter registration code from web dashboard: ");
        Scanner scanner = new Scanner(System.in);
        String code = scanner.nextLine().trim().toUpperCase();

        String osInfo = System.getProperty("os.name") + " " + System.getProperty("os.version");
        String hostname = "unknown";
        try { hostname = java.net.InetAddress.getLocalHost().getHostName(); } catch (Exception ignored) {}

        RegistrationClient client = new RegistrationClient(config.getServerUrl());
        String token = client.register(code, hostname, osInfo);
        config.saveDeviceToken(token);
        log.info("Device registered successfully. Token saved.");
        return token;
    }

    private static void installTrayIcon(AgentWebSocketClient wsClient,
                                        ScreenCaptureThread captureThread,
                                        ClipboardMonitor clipboardMonitor) {
        if (!SystemTray.isSupported()) {
            log.warn("System tray not supported — running headless");
            return;
        }
        try {
            Image icon = Toolkit.getDefaultToolkit().createImage(
                    AgentMain.class.getResource("/icon.png"));
            TrayIcon trayIcon = new TrayIcon(icon, "GhostDeck Agent");
            trayIcon.setImageAutoSize(true);

            PopupMenu menu = new PopupMenu();
            MenuItem statusItem = new MenuItem("Status: Connected");
            MenuItem quitItem  = new MenuItem("Quit GhostDeck");
            quitItem.addActionListener(e -> {
                captureThread.stopCapture();
                clipboardMonitor.stopMonitor();
                wsClient.disconnect();
                SystemTray.getSystemTray().remove(trayIcon);
                System.exit(0);
            });
            menu.add(statusItem);
            menu.addSeparator();
            menu.add(quitItem);
            trayIcon.setPopupMenu(menu);

            SystemTray.getSystemTray().add(trayIcon);
        } catch (Exception e) {
            log.warn("Failed to install tray icon: {}", e.getMessage());
        }
    }
}
