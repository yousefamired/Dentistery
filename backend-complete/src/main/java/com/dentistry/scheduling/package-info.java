/**
 * Working hours, bookings, and the steps of a visit. The heart of the app.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "catalog", "patients", "shared"})
package com.dentistry.scheduling;

import org.springframework.modulith.ApplicationModule;
