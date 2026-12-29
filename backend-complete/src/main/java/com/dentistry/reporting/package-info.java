/**
 * Reports that put the numbers of several modules together. It has no tables of its own.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "catalog", "scheduling", "treatments", "billing", "shared"})
package com.dentistry.reporting;

import org.springframework.modulith.ApplicationModule;
