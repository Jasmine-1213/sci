package com.example.cia.parser.engine;

import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.model.ParsingSummary;

/**
 * Abstraction of a project parser entrypoint for the default engine.
 */
public interface ProjectParser {
    ParsingSummary parseProject(ParsingOptions options);
}


