package com.example.cia.parser.config;


/**
 * Immutable trade code related parsing options.
 */
public final class TradeCodeParsingOptions {

    private final boolean detectionEnabled;
    private final UnifiedEntryOptions unifiedEntry;

    private TradeCodeParsingOptions(final Builder builder) {
        this.detectionEnabled = builder.detectionEnabled;
        this.unifiedEntry = builder.unifiedEntry == null
            ? new UnifiedEntryOptions(false, null)
            : builder.unifiedEntry;
    }

    public boolean isDetectionEnabled() {
        return detectionEnabled;
    }

    public UnifiedEntryOptions getUnifiedEntry() {
        return unifiedEntry;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private boolean detectionEnabled = true;
        private UnifiedEntryOptions unifiedEntry;

        public Builder detectionEnabled(final boolean detectionEnabled) {
            this.detectionEnabled = detectionEnabled;
            return this;
        }

        public Builder unifiedEntry(final UnifiedEntryOptions unifiedEntry) {
            this.unifiedEntry = unifiedEntry;
            return this;
        }

        public Builder unifiedEntry(final boolean enabled, final String routesLocation) {
            this.unifiedEntry = new UnifiedEntryOptions(enabled, routesLocation);
            return this;
        }

        public TradeCodeParsingOptions build() {
            return new TradeCodeParsingOptions(this);
        }
    }

    /**
     * Options describing unified entry routing configuration.
     */
    public static final class UnifiedEntryOptions {

        private final boolean enabled;
        private final String routesLocation;

        private UnifiedEntryOptions(final boolean enabled, final String routesLocation) {
            this.enabled = enabled;
            this.routesLocation = routesLocation;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public String getRoutesLocation() {
            return routesLocation;
        }

        public UnifiedEntryOptions withRoutesLocation(final String location) {
            return new UnifiedEntryOptions(this.enabled, location);
        }
    }
}
