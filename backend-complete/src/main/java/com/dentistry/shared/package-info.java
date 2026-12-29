/**
 * Small building blocks every module may use: the error format, money, dates, the clock, and the RecordChanged event for
 * the change history. OPEN means all its packages are visible to other modules.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.dentistry.shared;

import org.springframework.modulith.ApplicationModule;
