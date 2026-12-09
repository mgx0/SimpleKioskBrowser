package com.mgtn.kioskbrowser;

import java.net.URI;
import java.net.URISyntaxException;

final class KioskPolicy {
    private KioskPolicy() {}

    static String normalizeDashboardUrl(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty() || value.startsWith("/") || value.startsWith("\\")) return null;
        if (!value.contains("://")) value = "http://" + value;
        try {
            URI uri = new URI(value);
            if ((!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null || uri.getRawAuthority().endsWith(":")
                    || uri.getPort() == 0 || uri.getPort() > 65535) return null;
            return value;
        } catch (URISyntaxException invalid) {
            return null;
        }
    }

    static boolean isDrawerSwipe(float x, float y, float dx, float dy, float height) {
        return isDrawerEdge(x, y, height) && dx >= 56 && dx >= 1.5f * Math.abs(dy);
    }

    static boolean isDrawerEdge(float x, float y, float height) {
        return x >= 0 && x <= 24 && y >= 0 && y < height - 32;
    }
}
