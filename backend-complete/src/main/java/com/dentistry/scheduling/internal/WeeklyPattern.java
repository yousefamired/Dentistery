package com.dentistry.scheduling.internal;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.annotations.BatchSize;

/** A person's normal week, valid from a date until a newer one starts. */
@Entity
@Table(name = "weekly_pattern")
class WeeklyPattern {

    @Embeddable
    record Row(@Enumerated(EnumType.STRING) DayOfWeek weekday, LocalTime fromTime, LocalTime toTime) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private LocalDate effectiveFrom;

    @ElementCollection
    @CollectionTable(name = "weekly_pattern_hours", joinColumns = @JoinColumn(name = "pattern_id"))
    @BatchSize(size = 50)
    private Set<Row> hours = new HashSet<>();

    protected WeeklyPattern() {} // for JPA

    WeeklyPattern(long userId, LocalDate effectiveFrom) {
        this.userId = userId;
        this.effectiveFrom = effectiveFrom;
    }

    void change(Week week) {
        hours.clear();
        week.days().forEach((day, h) -> h.ranges().forEach(r -> hours.add(new Row(day, r.from(), r.to()))));
    }

    Week toWeek() {
        Map<DayOfWeek, List<Row>> byDay = hours.stream().collect(Collectors.groupingBy(Row::weekday));
        var days = new EnumMap<DayOfWeek, Hours>(DayOfWeek.class);
        byDay.forEach((day, rows) ->
                days.put(day, new Hours(rows.stream().map(r -> new TimeRange(r.fromTime(), r.toTime())).toList())));
        return new Week(days);
    }

    LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }
}
