package com.example.cia.parser.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BytecodeConfig {
    private List<String> allowedGroupPrefixes = new ArrayList<>();
    private List<String> deniedGroupPrefixes = new ArrayList<>();
    private int allowedMaxBytecodeDepth = 5;

    public List<String> getAllowedGroupPrefixes() { return Collections.unmodifiableList(allowedGroupPrefixes); }
    public void setAllowedGroupPrefixes(final List<String> allowedGroupPrefixes) {
        this.allowedGroupPrefixes = allowedGroupPrefixes == null ? new ArrayList<>() : new ArrayList<>(allowedGroupPrefixes);
    }

    public List<String> getDeniedGroupPrefixes() { return Collections.unmodifiableList(deniedGroupPrefixes); }
    public void setDeniedGroupPrefixes(final List<String> deniedGroupPrefixes) {
        this.deniedGroupPrefixes = deniedGroupPrefixes == null ? new ArrayList<>() : new ArrayList<>(deniedGroupPrefixes);
    }

    public int getAllowedMaxBytecodeDepth() { return allowedMaxBytecodeDepth; }
    public void setAllowedMaxBytecodeDepth(final int allowedMaxBytecodeDepth) {
        this.allowedMaxBytecodeDepth = allowedMaxBytecodeDepth <= 0 ? 1 : allowedMaxBytecodeDepth;
    }
}
