package com.geo.studiodemo;

import java.util.Locale;

/** Pure helpers; no network access or device-specific assumptions. */
final class WifiDetails {
    private WifiDetails() {}

    static String band(int mhz) {
        if (mhz >= 2400 && mhz <= 2500) return "2.4 GHz";
        if (mhz >= 4900 && mhz < 5925) return "5 GHz";
        if (mhz >= 5925 && mhz <= 7125) return "6 GHz";
        if (mhz >= 57000 && mhz <= 71000) return "60 GHz";
        return "Other";
    }

    static int channel(int mhz) {
        if (mhz == 2484) return 14;
        if (mhz >= 2412 && mhz <= 2472 && (mhz - 2407) % 5 == 0) return (mhz - 2407) / 5;
        if (mhz >= 4910 && mhz <= 4980 && (mhz - 4000) % 5 == 0) return (mhz - 4000) / 5;
        if (mhz >= 5005 && mhz < 5925 && (mhz - 5000) % 5 == 0) return (mhz - 5000) / 5;
        if (mhz == 5935) return 2;
        if (mhz >= 5955 && mhz <= 7115 && (mhz - 5950) % 5 == 0) return (mhz - 5950) / 5;
        if (mhz >= 58320 && mhz <= 69120 && (mhz - 56160) % 2160 == 0) return (mhz - 56160) / 2160;
        return -1;
    }

    static int signalPercent(int dbm) {
        return Math.max(0, Math.min(100, 2 * (dbm + 100)));
    }

    static String quality(int dbm) {
        if (dbm >= -50) return "Excellent";
        if (dbm >= -60) return "Very good";
        if (dbm >= -70) return "Good";
        if (dbm >= -80) return "Fair";
        return "Weak";
    }

    static String width(int value) {
        switch (value) {
            case 0: return "20 MHz";
            case 1: return "40 MHz";
            case 2: return "80 MHz";
            case 3: return "160 MHz";
            case 4: return "80 + 80 MHz";
            case 5: return "320 MHz";
            default: return "Unknown";
        }
    }

    static String standard(int value) {
        switch (value) {
            case 1: return "Legacy (802.11a/b/g)";
            case 4: return "Wi-Fi 4 / 802.11n";
            case 5: return "Wi-Fi 5 / 802.11ac";
            case 6: return "Wi-Fi 6 / 802.11ax";
            case 7: return "WiGig / 802.11ad";
            case 8: return "Wi-Fi 7 / 802.11be";
            default: return "Unknown";
        }
    }

    /** Human-readable advertised capability summary (not a security audit). */
    static String security(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Unknown";
        String c = raw.toUpperCase(Locale.ROOT);
        if (c.contains("WAPI")) return "WAPI";
        if (c.contains("WEP")) return "WEP";
        if (c.contains("OWE_TRANSITION")) return "Enhanced Open / open transition";
        if (c.contains("OWE")) return "Enhanced Open (OWE)";
        if (c.contains("SAE") && c.contains("PSK")) return "WPA2 / WPA3 Personal";
        if (c.contains("SAE")) return "WPA3 Personal";
        if (c.contains("SUITE_B_192")) return "WPA3 Enterprise 192-bit";
        if (c.contains("EAP")) return "Enterprise (EAP)";
        if (c.contains("PSK")) {
            if (c.contains("WPA2") || c.contains("RSN")) return c.contains("[WPA-PSK") ? "WPA / WPA2 Personal" : "WPA2 Personal";
            if (c.contains("WPA")) return "WPA Personal";
            return "Personal (PSK)";
        }
        if (c.contains("DPP")) return "DPP";
        if (c.contains("WPA") || c.contains("RSN") || c.contains("PRIVACY")) return "Protected / unspecified";
        if (c.contains("ESS") || c.contains("IBSS")) return "Open (advertised)";
        return "Unknown";
    }
}
