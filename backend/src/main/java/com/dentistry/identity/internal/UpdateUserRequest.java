package com.dentistry.identity.internal;

import com.dentistry.identity.Language;
import com.dentistry.identity.Permission;
import com.dentistry.identity.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** The username can't be changed: it is the login name and the key sessions are indexed by. */
record UpdateUserRequest(@NotBlank @Size(max = 120) String fullName,
                         @NotNull Language language,
                         @NotEmpty Set<Role> roles,
                         Set<Permission> permissions,
                         boolean active) {}
