package com.dentistry.identity.internal;

import jakarta.validation.constraints.NotBlank;

record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}
