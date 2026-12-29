/**
 * The services the clinic offers, with their usual price and time.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "shared"})
package com.dentistry.catalog;

import org.springframework.modulith.ApplicationModule;
