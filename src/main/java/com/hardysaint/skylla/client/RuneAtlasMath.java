package com.hardysaint.skylla.client;

import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Headless-safe parser & UV math for {@code runes_atlas.index} (no {@code net.minecraft.client.*}
 * imports so dedicated-server GameTests can validate the shipped atlas index directly).
 */
public final class RuneAtlasMath {
    public record Slot(float u0, float v0, float u1, float v1) {
        public boolean wellFormed() {
            return u0 >= 0.0F && v0 >= 0.0F && u1 <= 1.0F && v1 <= 1.0F && u1 > u0 && v1 > v0;
        }

        public float widthUv() {
            return u1 - u0;
        }

        public float heightUv() {
            return v1 - v0;
        }
    }

    public record ParsedIndex(
            int width,
            int height,
            int cell,
            int pad,
            int iconSize,
            int cols,
            Map<ResourceLocation, Slot> slots) {
    }

    private RuneAtlasMath() {
    }

    /** Computes UV bounds for cell ({@code col}, {@code row}) inside its padded gutter. */
    public static Slot computeSlot(
            final int col, final int row,
            final int width, final int height,
            final int cell, final int pad, final int iconSize) {
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        int c = Math.max(1, cell);
        int p = Math.max(0, Math.min(pad, Math.max(0, c - 1)));
        int s = Math.max(1, Math.min(iconSize, c));
        float u0 = (col * c + p) / (float) w;
        float v0 = (row * c + p) / (float) h;
        float u1 = (col * c + p + s) / (float) w;
        float v1 = (row * c + p + s) / (float) h;
        return new Slot(u0, v0, u1, v1);
    }

    /**
     * Parses the atlas index: optional {@code # width=W height=H cell=C pad=P icon=I} header followed
     * by one texture {@code namespace:path} per line in row-major slot order. Invalid lines fail
     * loudly so corrupt/mismatched atlas indexes never silently misalign icons.
     */
    public static ParsedIndex parse(final BufferedReader reader) throws IOException {
        int width = 576, height = 324, cell = 36, pad = 2, icon = 32;
        boolean headerSeen = false;
        Map<ResourceLocation, ResourceLocation> ordered = new HashMap<>(288);
        java.util.List<ResourceLocation> ids = new java.util.ArrayList<>(272);
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#")) {
                for (String token : trimmed.substring(1).trim().split("\\s+")) {
                    int eq = token.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String key = token.substring(0, eq);
                    int val = Integer.parseInt(token.substring(eq + 1));
                    switch (key) {
                        case "width" -> width = Math.max(1, val);
                        case "height" -> height = Math.max(1, val);
                        case "cell" -> cell = Math.max(1, val);
                        case "pad" -> pad = Math.max(0, val);
                        case "icon" -> icon = Math.max(1, val);
                        default -> {
                        }
                    }
                }
                headerSeen = true;
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(trimmed);
            if (id == null) {
                throw new IOException("Invalid atlas texture id: " + trimmed);
            }
            if (ordered.putIfAbsent(id, id) != null) {
                throw new IOException("Duplicate atlas texture id: " + trimmed);
            }
            ids.add(id);
        }
        if (!headerSeen) {
            throw new IOException("Atlas index missing # header");
        }
        int cols = Math.max(1, width / cell);
        int rows = Math.max(1, height / cell);
        if (ids.size() > cols * rows) {
            throw new IOException("Atlas index has " + ids.size() + " slots but grid holds " + (cols * rows));
        }
        if (pad < 0 || pad * 2 >= cell || icon <= 0 || pad + icon > cell) {
            throw new IOException("Invalid atlas cell/pad/icon geometry: cell=" + cell + " pad=" + pad + " icon=" + icon);
        }
        Map<ResourceLocation, Slot> map = new HashMap<>(Math.max(16, ids.size() * 2));
        for (int i = 0; i < ids.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            Slot slot = computeSlot(col, row, width, height, cell, pad, icon);
            if (!slot.wellFormed()) {
                throw new IOException("Atlas slot out of bounds at index " + i + " for " + ids.get(i));
            }
            map.put(ids.get(i), slot);
        }
        return new ParsedIndex(width, height, cell, pad, icon, cols, Map.copyOf(map));
    }
}
