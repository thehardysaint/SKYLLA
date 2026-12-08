package com.hardysaint.skylla.rune.tree;

/**
 * Pure, deterministic organic growth math for the v0.3.0 giant constellation tree.
 *
 * <p>Instead of rigid clock spokes, categories sit on a harmonically warped crown around the Runic Nexus;
 * each family's lineage grows along a gently meandering vine whose radial step flares quadratically toward
 * the outer keystone shells (Mythical V crown, Relic VI bough-tips, Transcendent VII firmament). All noise
 * uses stable 64-bit avalanche hashing of IDs — never {@link Math#random()} or identity hashes — so client,
 * dedicated server, GameTests, and release-poster renders produce identical coordinates.</p>
 */
public final class OrganicTreeLayout {
    public static final double TAU = Math.PI * 2.0D;
    public static final double GOLDEN_ANGLE = Math.PI * (3.0D - Math.sqrt(5.0D));

    private OrganicTreeLayout() {
    }

    /** Stable 64-bit mix (MurmurHash3 finalizer + FNV-1a stream over UTF-16 chars). */
    public static long stableHash(final String key, final long salt) {
        long h = 0xCBF29CE484222325L ^ mix64(salt + 0x9E3779B97F4A7C15L);
        String s = key == null ? "" : key;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x100000001B3L;
        }
        return mix64(h ^ (h >>> 32));
    }

    public static long mix64(long z) {
        z = (z ^ (z >>> 33)) * 0xFF51AFD7ED558CCDL;
        z = (z ^ (z >>> 33)) * 0xC4CEB9FE1A85EC53L;
        return z ^ (z >>> 33);
    }

    /** Deterministic signed noise in [-1, 1]. */
    public static double signedNoise(final String key, final long salt) {
        long h = stableHash(key, salt);
        return ((h >>> 11) / (double) (1L << 53)) * 2.0D - 1.0D;
    }

    /**
     * Category angle around the Nexus, starting north (-pi/2) and advancing clockwise.
     * Harmonic warp is capped below 18% of half a sector so clockwise ordering can never invert.
     */
    public static double categoryAngle(final int index, final int count) {
        if (count <= 1) {
            return -Math.PI / 2.0D;
        }
        int i = Math.max(0, Math.min(count - 1, index));
        double sector = TAU / count;
        double start = count == 4 ? -3.0D * Math.PI / 4.0D : -Math.PI / 2.0D;
        double base = start + i * sector;
        double warp = Math.sin((i + 1) * GOLDEN_ANGLE) * Math.min(0.032D, sector * 0.16D);
        return base + warp;
    }

    /**
     * Sub-bough angle inside a category sector. Boughs stay within {@code ±sector * 0.34} plus a tiny
     * per-family yaw (≤ 4% of sector), leaving clear organic space between neighboring category crowns.
     */
    public static double familyAngle(
            final double baseAngle, final int familyIndex, final int familyCount,
            final double sectorWidth, final double yawNoise) {
        if (familyCount <= 1) {
            return baseAngle + yawNoise * sectorWidth * 0.04D;
        }
        int fi = Math.max(0, Math.min(familyCount - 1, familyIndex));
        double spread = Math.min(sectorWidth * 0.68D, 0.19D * (familyCount - 1));
        double t = fi / (double) (familyCount - 1) - 0.5D;
        return baseAngle + t * spread + yawNoise * sectorWidth * 0.04D;
    }

    /**
     * Radial distance of tier {@code tierIndex} (0-based) along a bough. Strictly increasing for any
     * jitter in [-1, 1]; ascended tiers VI/VII flare outward into their own firmament shells.
     */
    public static double tierRadius(
            final int tierIndex, final double firstRadius, final double step, final double jitter) {
        int idx = Math.max(0, Math.min(15, tierIndex));
        double j = Math.max(-1.0D, Math.min(1.0D, Double.isNaN(jitter) ? 0.0D : jitter));
        double flare = idx * idx * (step * 0.045D);
        double ascendedLift = idx >= 6 ? step * 0.40D : idx == 5 ? step * 0.18D : 0.0D;
        return firstRadius + idx * step + flare + ascendedLift + j * step * 0.09D;
    }

    /**
     * Tangential vine meander in world units: grows gradually with depth (outer limbs wander more than
     * the rooted base), bounded well inside inter-bough spacing.
     */
    public static double vineSway(final int tierIndex, final double phase, final double noise) {
        int idx = Math.max(0, Math.min(15, tierIndex));
        double amp = 10.0D + idx * 7.5D;
        double wave = Math.sin(idx * 0.92D + phase) * 0.78D + Math.sin(idx * 0.47D + phase * 1.7D) * 0.22D;
        double n = Math.max(-1.0D, Math.min(1.0D, Double.isNaN(noise) ? 0.0D : noise));
        return wave * amp + n * (4.0D + idx * 2.5D);
    }

    /** Bough curl in radians: outer tiers lean slightly along their growth direction like real limbs. */
    public static double boughCurl(final int tierIndex, final int familyIndex, final int familyCount) {
        if (familyCount <= 1) {
            return 0.0D;
        }
        int idx = Math.max(0, Math.min(15, tierIndex));
        double side = familyIndex / (double) (familyCount - 1) - 0.5D;
        return side * idx * 0.011D;
    }

    /** Medallion radius by level: outer keystones grow into prominent stellar monuments. */
    public static int nodeRadiusForLevel(final int level, final int maxLevel) {
        int max = Math.max(5, maxLevel);
        int lvl = Math.max(1, Math.min(max, level));
        if (max <= 5) {
            return switch (lvl) {
                case 1 -> 17;
                case 2 -> 18;
                case 3 -> 20;
                case 4 -> 22;
                default -> 25;
            };
        }
        return switch (lvl) {
            case 1 -> 18;
            case 2 -> 19;
            case 3 -> 21;
            case 4 -> 23;
            case 5 -> 26;
            case 6 -> 29;
            default -> 32;
        };
    }

    /** Stable phase in [0, TAU) for breathing / rotation animations. */
    public static double phaseFor(final String key, final long salt) {
        return (signedNoise(key, salt) * 0.5D + 0.5D) * TAU;
    }
}
