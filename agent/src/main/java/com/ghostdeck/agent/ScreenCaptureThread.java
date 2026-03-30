package com.ghostdeck.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Captures the primary screen at the configured FPS, encodes as JPEG,
 * and sends binary frames to the server.
 *
 * Binary frame layout:
 *   Bytes 0-3:  frameNumber (uint32 big-endian)
 *   Bytes 4-7:  timestamp ms since session start (uint32 big-endian)
 *   Bytes 8+:   JPEG payload
 */
public class ScreenCaptureThread extends Thread {

    private static final Logger log = LoggerFactory.getLogger(ScreenCaptureThread.class);

    private final AgentWebSocketClient wsClient;
    private final AtomicBoolean running    = new AtomicBoolean(false);
    private final AtomicBoolean capturing  = new AtomicBoolean(false);
    private final AtomicInteger fps        = new AtomicInteger(20);
    private final AtomicInteger jpegQuality = new AtomicInteger(70);

    private Robot robot;
    private Rectangle screenBounds;
    private int frameNumber = 0;
    private long sessionStartMs = 0;

    public ScreenCaptureThread(AgentWebSocketClient wsClient) {
        super("screen-capture");
        setDaemon(true);
        this.wsClient = wsClient;
    }

    @Override
    public void run() {
        try {
            robot = new Robot();
            GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            screenBounds = gd.getDefaultConfiguration().getBounds();
            log.info("Screen capture ready: {}x{}", (int) screenBounds.getWidth(), (int) screenBounds.getHeight());
        } catch (AWTException e) {
            log.error("Failed to initialize Robot: {}", e.getMessage());
            return;
        }

        running.set(true);
        while (running.get()) {
            if (!capturing.get()) {
                sleep(50);
                continue;
            }

            long frameStart = System.currentTimeMillis();
            try {
                byte[] frame = captureFrame();
                wsClient.sendBinaryFrame(frame);
            } catch (Exception e) {
                log.warn("Frame capture error: {}", e.getMessage());
            }

            long elapsed = System.currentTimeMillis() - frameStart;
            long delay = (1000L / fps.get()) - elapsed;
            if (delay > 0) sleep(delay);
        }
    }

    private byte[] captureFrame() throws Exception {
        BufferedImage image = robot.createScreenCapture(screenBounds);

        ByteArrayOutputStream jpegOut = new ByteArrayOutputStream(64 * 1024);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(jpegQuality.get() / 100f);
        writer.setOutput(ImageIO.createImageOutputStream(jpegOut));
        writer.write(null, new javax.imageio.IIOImage(image, null, null), param);
        writer.dispose();

        byte[] jpeg = jpegOut.toByteArray();
        long ts = System.currentTimeMillis() - sessionStartMs;

        ByteBuffer buf = ByteBuffer.allocate(8 + jpeg.length);
        buf.putInt(++frameNumber);
        buf.putInt((int) (ts & 0xFFFFFFFFL));
        buf.put(jpeg);
        return buf.array();
    }

    public void startCapture() {
        sessionStartMs = System.currentTimeMillis();
        frameNumber = 0;
        capturing.set(true);
        log.info("Screen capture started");
    }

    public void pauseCapture() {
        capturing.set(false);
        log.info("Screen capture paused");
    }

    public void stopCapture() {
        running.set(false);
        capturing.set(false);
    }

    public void setQuality(int newFps, int newJpegQuality) {
        this.fps.set(Math.max(1, Math.min(30, newFps)));
        this.jpegQuality.set(Math.max(10, Math.min(95, newJpegQuality)));
        log.debug("Quality changed: fps={}, jpegQuality={}", this.fps.get(), this.jpegQuality.get());
    }

    public Dimension getScreenSize() {
        return screenBounds != null ? screenBounds.getSize() : new Dimension(1920, 1080);
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
