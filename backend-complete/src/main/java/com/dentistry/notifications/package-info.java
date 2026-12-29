/**
 * The bell. It listens to what happens in other modules; none of them knows it exists.
 *
 * <p>It may use only the modules in this list. ModularityTests fails when it uses another one.
 */
@ApplicationModule(allowedDependencies = {"identity", "settings", "patients", "scheduling", "inventory", "shared"})
package com.dentistry.notifications;

import org.springframework.modulith.ApplicationModule;
