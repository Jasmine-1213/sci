package com.example.cia.parser.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Represents an HTTP service entry point discovered from source analysis or configuration.
 */
public final class HttpServiceEndpoint {

    private final String tradeCode;
    private final String urlPattern;
    private final List<String> httpMethods;
    private final String handlerClass;
    private final String handlerMethod;
    private final boolean unifiedEntry;
    private final HttpServiceSource source;
    private final HttpServiceResolution resolution;
    private final String resolutionMessage;
    private final Integer lineNumber;
    private final String moduleName;

    private HttpServiceEndpoint(final Builder builder) {
        this.tradeCode = builder.tradeCode;
        this.urlPattern = builder.urlPattern;
        this.httpMethods = Collections.unmodifiableList(new ArrayList<>(builder.httpMethods));
        this.handlerClass = builder.handlerClass;
        this.handlerMethod = builder.handlerMethod;
        this.unifiedEntry = builder.unifiedEntry;
        this.source = builder.source;
        this.resolution = builder.resolution;
        this.resolutionMessage = builder.resolutionMessage;
        this.lineNumber = builder.lineNumber;
        this.moduleName = builder.moduleName;
    }

    public String getTradeCode() {
        return tradeCode;
    }

    public String getUrlPattern() {
        return urlPattern;
    }

    public List<String> getHttpMethods() {
        return httpMethods;
    }

    public String getHandlerClass() {
        return handlerClass;
    }

    public String getHandlerMethod() {
        return handlerMethod;
    }

    public boolean isUnifiedEntry() {
        return unifiedEntry;
    }

    public HttpServiceSource getSource() {
        return source;
    }

    public HttpServiceResolution getResolution() {
        return resolution;
    }

    public String getResolutionMessage() {
        return resolutionMessage;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public String getModuleName() {
        return moduleName;
    }

    /**
     * Creates a fresh builder initialized with the current instance state.
     */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /**
     * Starts building a {@link HttpServiceEndpoint} instance.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for {@link HttpServiceEndpoint}.
     */
    public static final class Builder {

        private String tradeCode;
        private String urlPattern;
        private List<String> httpMethods = new ArrayList<>();
        private String handlerClass;
        private String handlerMethod;
        private boolean unifiedEntry;
        private HttpServiceSource source = HttpServiceSource.ANNOTATION;
        private HttpServiceResolution resolution = HttpServiceResolution.RESOLVED;
        private String resolutionMessage;
        private Integer lineNumber;
        private String moduleName;

        public Builder() {
        }

        private Builder(final HttpServiceEndpoint endpoint) {
            this.tradeCode = endpoint.tradeCode;
            this.urlPattern = endpoint.urlPattern;
            this.httpMethods = new ArrayList<>(endpoint.httpMethods);
            this.handlerClass = endpoint.handlerClass;
            this.handlerMethod = endpoint.handlerMethod;
            this.unifiedEntry = endpoint.unifiedEntry;
            this.source = endpoint.source;
            this.resolution = endpoint.resolution;
            this.resolutionMessage = endpoint.resolutionMessage;
            this.lineNumber = endpoint.lineNumber;
            this.moduleName = endpoint.moduleName;
        }

        public Builder tradeCode(final String tradeCode) {
            this.tradeCode = tradeCode;
            return this;
        }

        public Builder urlPattern(final String urlPattern) {
            this.urlPattern = urlPattern;
            return this;
        }

        public Builder httpMethods(final List<String> httpMethods) {
            this.httpMethods = new ArrayList<>(Objects.requireNonNull(httpMethods, "httpMethods"));
            return this;
        }

        public Builder addHttpMethod(final String httpMethod) {
            if (httpMethod != null && !httpMethod.trim().isEmpty()) {
                this.httpMethods.add(httpMethod.trim().toUpperCase());
            }
            return this;
        }

        public Builder handlerClass(final String handlerClass) {
            this.handlerClass = handlerClass;
            return this;
        }

        public Builder handlerMethod(final String handlerMethod) {
            this.handlerMethod = handlerMethod;
            return this;
        }

        public Builder unifiedEntry(final boolean unifiedEntry) {
            this.unifiedEntry = unifiedEntry;
            return this;
        }

        public Builder source(final HttpServiceSource source) {
            this.source = source == null ? HttpServiceSource.ANNOTATION : source;
            return this;
        }

        public Builder resolution(final HttpServiceResolution resolution) {
            this.resolution = resolution == null ? HttpServiceResolution.RESOLVED : resolution;
            return this;
        }

        public Builder resolutionMessage(final String resolutionMessage) {
            this.resolutionMessage = resolutionMessage;
            return this;
        }

        public Builder lineNumber(final Integer lineNumber) {
            this.lineNumber = lineNumber;
            return this;
        }

        public Builder moduleName(final String moduleName) {
            this.moduleName = moduleName;
            return this;
        }

        public HttpServiceEndpoint build() {
            if (source == HttpServiceSource.ANNOTATION && handlerMethod == null) {
                throw new IllegalStateException("Annotation based HTTP service requires handler method FQN");
            }
            return new HttpServiceEndpoint(this);
        }
    }
}
