package com.hardysaint.skylla.rune.tree;

/**
 * Pure, frame-rate-independent pan/zoom camera for the infinite constellation canvas.
 *
 * <p>Stores the world coordinate at the viewport center ({@link #x()}, {@link #y()}) and current
 * {@link #zoom()}. Wheel zoom anchors on the cursor, drag panning is 1:1 immediate with release inertia,
 * and a radial soft boundary gently pulls back toward the constellation so users can never get lost.</p>
 *
 * <p>No {@code net.minecraft.client.*} dependencies; fully testable on a dedicated server.</p>
 */
public final class TreeCamera {
    public static final double MIN_ZOOM = 0.06D;
    public static final double MAX_ZOOM = 2.40D;
    /** Soft pull starts outside the X Eternal ring (v0.3.1: nine rings reach ~3,780 units). */
    public static final double SOFT_RADIUS = 4600.0D;
    public static final double HARD_RADIUS = 7200.0D;
    public static final double WHEEL_ZOOM_FACTOR = 1.12D;
    public static final double BUTTON_ZOOM_FACTOR = 1.25D;

    private static final double SMOOTH_RATE = 14.0D;
    private static final double INERTIA_DECAY = 8.5D;
    private static final double SPRING_RATE = 9.0D;
    private static final double VELOCITY_EPSILON = 4.0D;

    private double x;
    private double y;
    private double zoom = 1.0D;
    private double targetX;
    private double targetY;
    private double targetZoom = 1.0D;
    private double velocityX;
    private double velocityY;
    private boolean dragging;

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double zoom() {
        return zoom;
    }

    public double targetX() {
        return targetX;
    }

    public double targetY() {
        return targetY;
    }

    public double targetZoom() {
        return targetZoom;
    }

    public boolean isDragging() {
        return dragging;
    }

    public boolean isSettled() {
        return !dragging
                && Math.abs(targetX - x) * zoom < 0.05D
                && Math.abs(targetY - y) * zoom < 0.05D
                && Math.abs(targetZoom - zoom) < 1.0E-4D
                && Math.hypot(velocityX, velocityY) < VELOCITY_EPSILON;
    }

    public double worldToScreenX(final double worldX, final double viewportCenterX) {
        return viewportCenterX + (worldX - x) * zoom;
    }

    public double worldToScreenY(final double worldY, final double viewportCenterY) {
        return viewportCenterY + (worldY - y) * zoom;
    }

    public double screenToWorldX(final double screenX, final double viewportCenterX) {
        return x + (screenX - viewportCenterX) / zoom;
    }

    public double screenToWorldY(final double screenY, final double viewportCenterY) {
        return y + (screenY - viewportCenterY) / zoom;
    }

    public static double clampZoom(final double value) {
        if (Double.isNaN(value) || value <= MIN_ZOOM) {
            return MIN_ZOOM;
        }
        return Math.min(MAX_ZOOM, value);
    }

    /** Immediately snaps camera position/zoom without animation (used on first open / reset). */
    public void snapTo(final double worldX, final double worldY, final double newZoom) {
        double z = clampZoom(newZoom);
        this.x = sanitize(worldX);
        this.y = sanitize(worldY);
        this.zoom = z;
        this.targetX = this.x;
        this.targetY = this.y;
        this.targetZoom = z;
        this.velocityX = 0.0D;
        this.velocityY = 0.0D;
        clampToHardBounds();
    }

    public void centerOn(final double worldX, final double worldY) {
        this.targetX = sanitize(worldX);
        this.targetY = sanitize(worldY);
        this.velocityX = 0.0D;
        this.velocityY = 0.0D;
    }

    /** Smoothly centers on a node and guarantees a comfortable minimum inspection zoom. */
    public void focusNode(final double worldX, final double worldY, final double minZoom) {
        centerOn(worldX, worldY);
        if (targetZoom < minZoom) {
            targetZoom = clampZoom(minZoom);
        }
    }

    /** Fits world bounds inside a viewport with symmetric padding, never exceeding zoom limits. */
    public void fit(
            final SkillTreeGraph.Bounds bounds,
            final double viewportW,
            final double viewportH,
            final double padding) {
        double usableW = Math.max(16.0D, viewportW - 2.0D * padding);
        double usableH = Math.max(16.0D, viewportH - 2.0D * padding);
        double fitZoom = Math.min(usableW / bounds.width(), usableH / bounds.height());
        this.targetX = sanitize(bounds.centerX());
        this.targetY = sanitize(bounds.centerY());
        this.targetZoom = clampZoom(fitZoom);
        this.velocityX = 0.0D;
        this.velocityY = 0.0D;
    }

    public void snapFit(
            final SkillTreeGraph.Bounds bounds,
            final double viewportW,
            final double viewportH,
            final double padding) {
        fit(bounds, viewportW, viewportH, padding);
        snapTo(targetX, targetY, targetZoom);
    }

    /**
     * Zooms by {@code factor} around a screen point so the world coordinate beneath the cursor stays fixed.
     */
    public void zoomAt(
            final double screenX,
            final double screenY,
            final double viewportCenterX,
            final double viewportCenterY,
            final double factor) {
        if (!(factor > 0.0D) || Double.isNaN(factor) || Double.isInfinite(factor)) {
            return;
        }
        double oldZ = targetZoom;
        double newZ = clampZoom(oldZ * factor);
        if (Math.abs(newZ - oldZ) < 1.0E-9D) {
            return;
        }
        // Keep the target world point under (screenX, screenY) invariant in target space.
        double anchorWorldX = targetX + (screenX - viewportCenterX) / oldZ;
        double anchorWorldY = targetY + (screenY - viewportCenterY) / oldZ;
        targetX = anchorWorldX - (screenX - viewportCenterX) / newZ;
        targetY = anchorWorldY - (screenY - viewportCenterY) / newZ;
        targetZoom = newZ;
        velocityX = 0.0D;
        velocityY = 0.0D;
    }

    public void beginDrag() {
        dragging = true;
        velocityX = 0.0D;
        velocityY = 0.0D;
        targetX = x;
        targetY = y;
    }

    /** Applies an immediate 1:1 screen-space drag delta and records world velocity for release inertia. */
    public void dragBy(final double deltaScreenX, final double deltaScreenY, final double dtSeconds) {
        if (!dragging) {
            beginDrag();
        }
        double worldDx = -deltaScreenX / zoom;
        double worldDy = -deltaScreenY / zoom;
        x = clampAxis(x + worldDx);
        y = clampAxis(y + worldDy);
        targetX = x;
        targetY = y;
        clampToHardBounds();
        targetX = x;
        targetY = y;
        if (dtSeconds > 1.0E-4D) {
            // Blend instantaneous drag velocity to avoid jittery release flings from a single frame.
            double instX = worldDx / dtSeconds;
            double instY = worldDy / dtSeconds;
            velocityX = clamp(velocityX * 0.35D + instX * 0.65D, -2600.0D, 2600.0D);
            velocityY = clamp(velocityY * 0.35D + instY * 0.65D, -2600.0D, 2600.0D);
        }
    }

    public void endDrag(final boolean applyInertia) {
        dragging = false;
        targetX = x;
        targetY = y;
        if (!applyInertia) {
            velocityX = 0.0D;
            velocityY = 0.0D;
        }
    }

    public void stopMotion() {
        velocityX = 0.0D;
        velocityY = 0.0D;
        targetX = x;
        targetY = y;
        targetZoom = zoom;
    }

    /**
     * Advances inertia, soft-boundary spring, and exponential smoothing by {@code dtSeconds}.
     * Exponential forms are used so 30 Hz, 60 Hz, and 240 Hz converge identically.
     */
    public void step(final double rawDtSeconds, final boolean reducedMotion) {
        double dt = Math.max(0.0D, Math.min(0.1D, rawDtSeconds));
        if (dt <= 0.0D) {
            return;
        }
        if (reducedMotion) {
            velocityX = 0.0D;
            velocityY = 0.0D;
            applySpring(1.0D);
            x = targetX;
            y = targetY;
            zoom = targetZoom;
            clampToHardBounds();
            targetX = x;
            targetY = y;
            return;
        }

        if (!dragging) {
            x += velocityX * dt;
            y += velocityY * dt;
            // Project onto the rim and cancel outward radial velocity at the exact sub-step crossing:
            // with a wide soft band, applySpring + smoothing below can otherwise pull x back inside
            // HARD_RADIUS before clampToHardBounds() runs, leaving outward fling velocity alive.
            double inertiaR = Math.hypot(x, y);
            if (inertiaR > HARD_RADIUS) {
                double nx = x / inertiaR;
                double ny = y / inertiaR;
                double outward = velocityX * nx + velocityY * ny;
                if (outward > 0.0D) {
                    velocityX -= outward * nx;
                    velocityY -= outward * ny;
                }
                x = nx * HARD_RADIUS;
                y = ny * HARD_RADIUS;
            }
            double decay = Math.exp(-INERTIA_DECAY * dt);
            velocityX *= decay;
            velocityY *= decay;
            if (Math.hypot(velocityX, velocityY) < VELOCITY_EPSILON) {
                velocityX = 0.0D;
                velocityY = 0.0D;
            } else {
                // Inertia moves current AND target together so smoothing does not fight the fling.
                targetX = x;
                targetY = y;
            }
            applySpring(dt);
        }

        double alpha = 1.0D - Math.exp(-SMOOTH_RATE * dt);
        x += (targetX - x) * alpha;
        y += (targetY - y) * alpha;
        // Zoom in log space for perceptually uniform wheel/button zoom speed at every scale.
        double logZoom = Math.log(zoom) + (Math.log(targetZoom) - Math.log(zoom)) * alpha;
        zoom = clampZoom(Math.exp(logZoom));

        clampToHardBounds();
        if (Math.abs(targetX - x) * zoom < 0.01D) {
            x = targetX;
        }
        if (Math.abs(targetY - y) * zoom < 0.01D) {
            y = targetY;
        }
        if (Math.abs(targetZoom - zoom) < 1.0E-4D) {
            zoom = targetZoom;
        }
    }

    /** Pans in screen pixels per second (keyboard WASD / held navigation). */
    public void panKeyboard(final double screenDxPerSec, final double screenDyPerSec, final double dtSeconds) {
        double dt = Math.max(0.0D, Math.min(0.1D, dtSeconds));
        velocityX = 0.0D;
        velocityY = 0.0D;
        targetX -= screenDxPerSec * dt / targetZoom;
        targetY -= screenDyPerSec * dt / targetZoom;
        double tr = Math.hypot(targetX, targetY);
        if (tr > HARD_RADIUS) {
            targetX = targetX / tr * HARD_RADIUS;
            targetY = targetY / tr * HARD_RADIUS;
        }
    }

    private void applySpring(final double dt) {
        double r = Math.hypot(targetX, targetY);
        if (r <= SOFT_RADIUS) {
            return;
        }
        double pull = 1.0D - Math.exp(-SPRING_RATE * dt);
        double desired = SOFT_RADIUS + (r - SOFT_RADIUS) * 0.25D;
        double newR = r + (desired - r) * pull;
        double scale = newR / r;
        targetX *= scale;
        targetY *= scale;
    }

    private void clampToHardBounds() {
        double r = Math.hypot(x, y);
        if (r > HARD_RADIUS) {
            x = x / r * HARD_RADIUS;
            y = y / r * HARD_RADIUS;
            // Cancel outward fling velocity against the hard wall so reversing direction responds
            // immediately instead of fighting outward inertia pinned at the boundary.
            double dot = (x * velocityX + y * velocityY) / (HARD_RADIUS * HARD_RADIUS);
            if (dot > 0.0D) {
                velocityX -= dot * x;
                velocityY -= dot * y;
            }
        }
        // Keep the smoothing target inside the hard wall too; an unclamped target built up "pan debt"
        // that made the camera ignore reverse WASD/zoom input until the target walked back in bounds.
        double tr = Math.hypot(targetX, targetY);
        if (tr > HARD_RADIUS) {
            targetX = targetX / tr * HARD_RADIUS;
            targetY = targetY / tr * HARD_RADIUS;
        }
    }

    private static double clampAxis(final double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0D;
        }
        return Math.max(-HARD_RADIUS * 2.0D, Math.min(HARD_RADIUS * 2.0D, value));
    }

    private static double sanitize(final double value) {
        return Double.isNaN(value) || Double.isInfinite(value) ? 0.0D : value;
    }

    private static double clamp(final double value, final double min, final double max) {
        return Math.max(min, Math.min(max, value));
    }
}
