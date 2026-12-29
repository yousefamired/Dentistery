/**
 * Everything that differs between clinics: name, logo, currency, limits, time zone. Also the clinic's own clock.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "shared"})
package com.dentistry.settings;

import org.springframework.modulith.ApplicationModule;
