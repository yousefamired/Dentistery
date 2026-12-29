/**
 * Supplies that run out, and instruments that break or need sterilization.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "shared"})
package com.dentistry.inventory;

import org.springframework.modulith.ApplicationModule;
