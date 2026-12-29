package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

record CreateUserRequest(@NotBlank @Size(max = 60) String username,
                         @NotBlank @Size(max = 120) String fullName,
                         @NotBlank String password,
                         @NotNull Language language,
                         @NotEmpty Set<@NotNull Role> roles,
                         Set<@NotNull Permission> permissions) {}
