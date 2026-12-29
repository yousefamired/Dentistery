package com.dentistry.identity.internal;

import jakarta.validation.constraints.NotBlank;

record ResetPasswordRequest(@NotBlank String newPassword) {}
