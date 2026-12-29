/**
 * The change history. It hears every change through RecordChanged, so no other module depends on it.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "shared"})
package com.dentistry.audit;

import org.springframework.modulith.ApplicationModule;
