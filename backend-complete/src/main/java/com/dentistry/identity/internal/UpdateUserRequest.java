package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** The username can't be changed: it is the login name, and people know each other by it. */
record UpdateUserRequest(@NotBlank @Size(max = 120) String fullName,
                         @NotNull Language language,
                         @NotEmpty Set<@NotNull Role> roles,
                         Set<@NotNull Permission> permissions,
                         @NotNull Boolean active) {}
