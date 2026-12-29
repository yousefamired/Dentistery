/**
 * Who the patients are, how to reach them, and their medical alerts.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "shared"})
package com.dentistry.patients;

import org.springframework.modulith.ApplicationModule;
