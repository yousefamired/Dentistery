package com.dentistry.scheduling.internal;

import jakarta.validation.constraints.NotNull;

record AutoAcceptRequest(@NotNull Boolean autoAccept) {}
