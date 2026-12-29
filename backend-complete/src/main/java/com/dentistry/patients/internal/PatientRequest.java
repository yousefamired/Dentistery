package com.dentistry.patients.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** {@code alerts} only counts when a patient is added. Later they have an address of their own. */
record PatientRequest(@NotBlank @Size(max = 120) String fullName,
                      @NotBlank @Size(max = 40) String phone,
                      LocalDate birthDate,
                      @Size(max = 2000) String notes,
                      @Size(max = 50) List<@NotNull @Size(max = 1000) String> alerts) {}
