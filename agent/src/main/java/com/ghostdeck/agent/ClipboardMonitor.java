package com.ghostdeck.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.*;
import java.awt.datatransfer.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Monitors local clipboard for text changes and sends CLIPBOARD messages to the server.
 * Also accepts incoming CLIPBOARD messages to set the local clipboard.
 */
public class ClipboardMonitor extends Thread implements ClipboardOwner {

    private static final Logger log = LoggerFactory.getLogger(ClipboardMonitor.class);
    private static final int POLL_INTERVAL_MS = 500;
    private static final int MAX_CLIPBOARD_BYTES = 10 * 1024; // 10 KB

    private final AgentWebSocketClient wsClient;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private String lastContent = "";

    public ClipboardMonitor(AgentWebSocketClient wsClient) {
        super("clipboard-monitor");
        setDaemon(true);
        this.wsClient = wsClient;
    }

    @Override
    public void run() {
        running.set(true);
        Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();

        while (running.get()) {
            try {
                Thread.sleep(POLL_INTERVAL_MS);
                Transferable content = clipboard.getContents(null);
                if (content != null && content.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                    String text = (String) content.getTransferData(DataFlavor.stringFlavor);
                    if (!text.equals(lastContent) && text.length() <= MAX_CLIPBOARD_BYTES) {
                        lastContent = text;
                        String msg = String.format("{\"type\":\"CLIPBOARD\",\"text\":%s}",
                                escapeJson(text));
                        wsClient.sendText(msg);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.debug("Clipboard read error: {}", e.getMessage());
            }
        }
    }

    /** Called when a remote CLIPBOARD message is received. */
    public void setRemoteClipboard(String text) {
        try {
            StringSelection selection = new StringSelection(text);
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, this);
            lastContent = text; // suppress echo
        } catch (Exception e) {
            log.warn("Failed to set clipboard: {}", e.getMessage());
        }
    }

    public void stopMonitor() {
        running.set(false);
        interrupt();
    }

    @Override
    public void lostOwnership(Clipboard clipboard, Transferable contents) {
        // Another app took clipboard ownership — that's fine
    }

    private String escapeJson(String s) {
        return "\"" + s.replace("\\", "\\\\")
                       .replace("\"", "\\\"")
                       .replace("\n", "\\n")
                       .replace("\r", "\\r")
                       .replace("\t", "\\t") + "\"";
    }
}
