/**
 * What the clinic pays every month: rent, electricity, and one-off costs.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "shared"})
package com.dentistry.expenses;

import org.springframework.modulith.ApplicationModule;
