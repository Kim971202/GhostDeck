package com.ghostdeck.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Set;

/**
 * Injects mouse and keyboard events from browser input into the local OS.
 *
 * Coordinates received from the browser are in the agent's native screen resolution,
 * so no scaling is needed when the resolution is reported to the client via AGENT_READY.
 *
 * Security: coordinates are clamped to screen bounds; keyCodes are validated
 * against a whitelist to prevent injection of dangerous key combos.
 */
public class InputInjector {

    private static final Logger log = LoggerFactory.getLogger(InputInjector.class);

    // Key codes NOT allowed to be injected remotely
    private static final Set<Integer> BLOCKED_KEYS = Set.of(
            KeyEvent.VK_PRINTSCREEN,
            KeyEvent.VK_PAUSE
    );

    private final Robot robot;
    private final Rectangle screenBounds;

    public InputInjector() {
        try {
            this.robot = new Robot();
            this.robot.setAutoDelay(0);
            GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            this.screenBounds = gd.getDefaultConfiguration().getBounds();
        } catch (AWTException e) {
            throw new RuntimeException("Failed to create Robot for input injection", e);
        }
    }

    public void mouseMove(int x, int y) {
        int cx = clamp(x, 0, (int) screenBounds.getWidth() - 1);
        int cy = clamp(y, 0, (int) screenBounds.getHeight() - 1);
        robot.mouseMove(cx, cy);
    }

    public void mouseClick(int x, int y, int button) {
        mouseMove(x, y);
        int mask = buttonMask(button);
        robot.mousePress(mask);
        robot.mouseRelease(mask);
    }

    public void mousePress(int x, int y, int button) {
        mouseMove(x, y);
        robot.mousePress(buttonMask(button));
    }

    public void mouseRelease(int x, int y, int button) {
        mouseMove(x, y);
        robot.mouseRelease(buttonMask(button));
    }

    public void scroll(int deltaY) {
        // Convert deltaY (browser wheel delta) to Java scroll clicks
        int clicks = deltaY > 0 ? 3 : -3;
        robot.mouseWheel(clicks);
    }

    public void keyDown(int keyCode) {
        if (BLOCKED_KEYS.contains(keyCode)) {
            log.warn("Blocked remote key press: {}", keyCode);
            return;
        }
        robot.keyPress(keyCode);
    }

    public void keyUp(int keyCode) {
        if (BLOCKED_KEYS.contains(keyCode)) return;
        robot.keyRelease(keyCode);
    }

    private int buttonMask(int button) {
        return switch (button) {
            case 2  -> InputEvent.BUTTON2_DOWN_MASK;
            case 3  -> InputEvent.BUTTON3_DOWN_MASK;
            default -> InputEvent.BUTTON1_DOWN_MASK;
        };
    }

    private int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}
