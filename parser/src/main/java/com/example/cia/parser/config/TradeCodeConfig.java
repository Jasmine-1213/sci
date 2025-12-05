package com.example.cia.parser.config;

/**
 * Parser runtime configuration for trade code extraction.
 */
public class TradeCodeConfig {

    private boolean detectionEnabled = true;
    private UnifiedEntryConfig unifiedEntry = new UnifiedEntryConfig();

    public boolean isDetectionEnabled() {
        return detectionEnabled;
    }

    public void setDetectionEnabled(final boolean detectionEnabled) {
        this.detectionEnabled = detectionEnabled;
    }

    public UnifiedEntryConfig getUnifiedEntry() {
        return unifiedEntry;
    }

    public void setUnifiedEntry(final UnifiedEntryConfig unifiedEntry) {
        this.unifiedEntry = unifiedEntry == null ? new UnifiedEntryConfig() : unifiedEntry;
    }

    /**
     * Configuration block for unified HTTP entry routing.
     */
    public static class UnifiedEntryConfig {

        private boolean enabled;
        private String routes;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(final boolean enabled) {
            this.enabled = enabled;
        }

        public String getRoutes() {
            return routes;
        }

        public void setRoutes(final String routes) {
            this.routes = routes;
        }
    }
}
