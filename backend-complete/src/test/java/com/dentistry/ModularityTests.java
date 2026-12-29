package com.dentistry;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Checks that modules only talk to each other through their public API
 * (the top-level package of each module), never through ".internal" packages.
 */
class ModularityTests {

    ApplicationModules modules = ApplicationModules.of(DentistryApplication.class);

    @Test
    void modulesRespectBoundaries() {
        modules.verify();
    }

    @Test
    void writeModuleDiagrams() { // UML component diagrams -> target/spring-modulith-docs
        new Documenter(modules).writeDocumentation();
    }
}
