package com.minijira.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Issue lifecycle statuses and allowed workflow transitions.
 */
public enum IssueStatus {
    BACKLOG,
    TODO,
    IN_PROGRESS,
    IN_REVIEW,
    DONE;

    private static final Map<IssueStatus, Set<IssueStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(IssueStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(BACKLOG, EnumSet.of(TODO));
        ALLOWED_TRANSITIONS.put(TODO, EnumSet.of(BACKLOG, IN_PROGRESS));
        ALLOWED_TRANSITIONS.put(IN_PROGRESS, EnumSet.of(TODO, IN_REVIEW));
        ALLOWED_TRANSITIONS.put(IN_REVIEW, EnumSet.of(TODO, IN_PROGRESS, DONE));
        ALLOWED_TRANSITIONS.put(DONE, EnumSet.of(IN_PROGRESS, TODO));
    }

    public boolean canTransitionTo(IssueStatus target) {
        if (target == null) {
            return false;
        }
        if (this == target) {
            return true;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(IssueStatus.class)).contains(target);
    }
}
