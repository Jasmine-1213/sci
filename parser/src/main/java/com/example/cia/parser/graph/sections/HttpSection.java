package com.example.cia.parser.graph.sections;

import com.example.cia.ingest.model.GraphNodeReference;
import com.example.cia.parser.graph.GraphModelBuilder.GraphAccumulator;
import com.example.cia.parser.graph.GraphUtil;
import com.example.cia.parser.graph.pipeline.GraphBuildContext;
import com.example.cia.parser.graph.pipeline.GraphSection;
import com.example.cia.parser.model.HttpServiceEndpoint;
import com.example.cia.parser.model.ParsingSummary;

import java.util.*;

public final class HttpSection implements GraphSection {
    @Override
    public void build(final ParsingSummary summary, final GraphBuildContext ctx) {
        final GraphAccumulator acc = ctx.getAccumulator();
        final String versionId = ctx.getVersionId();
        for (final HttpServiceEndpoint endpoint : summary.getHttpServices()) {
            final GraphNodeReference serviceRef = new GraphNodeReference("HttpService", "uid",
                    GraphUtil.buildHttpServiceUid(versionId, endpoint));
            final Map<String, Object> serviceProps = new HashMap<>();
            serviceProps.put("uid", serviceRef.getKeyValue());
            serviceProps.put("tradeCode", endpoint.getTradeCode());
            serviceProps.put("urlPattern", endpoint.getUrlPattern());
            serviceProps.put("httpMethods", new ArrayList<>(endpoint.getHttpMethods()));
            serviceProps.put("handlerClass", endpoint.getHandlerClass());
            serviceProps.put("handlerMethod", GraphUtil.norm(endpoint.getHandlerMethod()));
            serviceProps.put("source", endpoint.getSource().name());
            serviceProps.put("resolution", endpoint.getResolution().name());
            serviceProps.put("resolutionMessage", endpoint.getResolutionMessage());
            serviceProps.put("unifiedEntry", endpoint.isUnifiedEntry());
            serviceProps.put("lineNumber", endpoint.getLineNumber());
            serviceProps.put("module", summary.getModuleName());
            serviceProps.put("versionId", versionId);
            serviceProps.put("ownerId", versionId);
            acc.mergeNode(serviceRef, serviceProps);
            acc.mergeRelationship("HAS_HTTP_SERVICE", ctx.getVersionRef(), serviceRef, Collections.emptyMap(), null);
            if (endpoint.getHandlerMethod() != null) {
                final GraphNodeReference methodRef = new GraphNodeReference("Method", "uid", GraphUtil.methodUidForInternal(versionId, GraphUtil.norm(endpoint.getHandlerMethod())));
                final Map<String, Object> relProps = new HashMap<>();
                relProps.put("source", endpoint.getSource().name());
                relProps.put("resolution", endpoint.getResolution().name());
                acc.mergeRelationship("HANDLED_BY_METHOD", serviceRef, methodRef, relProps, endpoint.getLineNumber());
            }
        }
    }
}



