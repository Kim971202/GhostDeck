package com.ghostdeck.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/**
 * Persists agent configuration in ~/.ghostdeck/agent.properties.
 *
 * Keys:
 *   device.token  — issued by server on first registration
 *   server.url    — WebSocket server URL
 */
public class ConfigStore {

    private static final Logger log = LoggerFactory.getLogger(ConfigStore.class);
    private static final Path CONFIG_DIR  = Path.of(System.getProperty("user.home"), ".ghostdeck");
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("agent.properties");

    private final Properties props = new Properties();

    public ConfigStore() {
        load();
    }

    public String getDeviceToken() {
        return props.getProperty("device.token");
    }

    public void saveDeviceToken(String token) {
        props.setProperty("device.token", token);
        save();
    }

    public String getServerUrl() {
        return props.getProperty("server.url", "ws://localhost:8080");
    }

    public void setServerUrl(String url) {
        props.setProperty("server.url", url);
        save();
    }

    private void load() {
        if (!Files.exists(CONFIG_FILE)) return;
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            props.load(in);
        } catch (IOException e) {
            log.warn("Failed to load config: {}", e.getMessage());
        }
    }

    private void save() {
        try {
            Files.createDirectories(CONFIG_DIR);
            try (OutputStream out = Files.newOutputStream(CONFIG_FILE)) {
                props.store(out, "GhostDeck Agent Config");
            }
        } catch (IOException e) {
            log.error("Failed to save config: {}", e.getMessage());
        }
    }
}
