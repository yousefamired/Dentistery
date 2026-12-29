/**
 * Salaries of receptionists and assistants.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "shared"})
package com.dentistry.payroll;

import org.springframework.modulith.ApplicationModule;
