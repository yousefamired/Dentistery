/**
 * What was done in a visit, treatment plans, and the history of a patient. The drawing in docs/architecture has this
 * inside "patients". It became a module of its own, because it needs visits, and visits need patients: a circle.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "catalog", "patients", "scheduling", "shared"})
package com.dentistry.treatments;

import org.springframework.modulith.ApplicationModule;
