package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import jakarta.validation.constraints.NotNull;

record LanguageRequest(@NotNull Language language) {}
