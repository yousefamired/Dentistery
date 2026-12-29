package com.dentistry.notifications.internal;

import jakarta.validation.constraints.NotNull;

/** {@code upTo} is the newest one on the screen, so one that arrives in this second stays unread. */
record ReadAllRequest(@NotNull Long upTo) {}
