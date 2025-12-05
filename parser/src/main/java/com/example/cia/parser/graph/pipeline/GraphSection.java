package com.example.cia.parser.graph.pipeline;

import com.example.cia.parser.model.ParsingSummary;

/**
 * Contract for a graph build section.
 */
public interface GraphSection {
    void build(ParsingSummary summary, GraphBuildContext ctx);
}


