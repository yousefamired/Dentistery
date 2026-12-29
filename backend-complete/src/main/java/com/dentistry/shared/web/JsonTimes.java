package com.dentistry.shared.web;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * The clinic plans in minutes, so times travel without seconds: "10:30" and "2026-12-29T10:30".
 * The Angular app compares them as text, and that only works when all of them look the same.
 */
@Configuration
public class JsonTimes {

    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm");

    @Bean
    JsonMapperBuilderCustomizer timesWithoutSeconds() {
        var module = new SimpleModule("clinic-times")
                .addSerializer(LocalTime.class, new LocalTimeSerializer(TIME))
                .addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME));
        return builder -> builder.addModule(module);
    }
}
