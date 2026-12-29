/**
 * Receipts and payments: from what was done to money in the drawer.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "catalog", "patients", "scheduling", "treatments", "shared"})
package com.dentistry.billing;

import org.springframework.modulith.ApplicationModule;
