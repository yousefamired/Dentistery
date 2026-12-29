package com.dentistry.settings.internal;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes the logo with plain SQL, so the picture is not loaded with every look at the settings. */
@Repository
class LogoStore {

    private final JdbcClient jdbc;

    LogoStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Logo> load() {
        return jdbc.sql("select logo, logo_type from clinic_settings where id = 1 and logo is not null")
                .query((row, i) -> new Logo(row.getBytes("logo"), row.getString("logo_type")))
                .optional();
    }

    void save(Logo logo) {
        jdbc.sql("update clinic_settings set logo = ?, logo_type = ? where id = 1")
                .params(logo.bytes(), logo.type())
                .update();
    }
}
