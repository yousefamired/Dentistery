package com.dentistry.scheduling.internal;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;

/** Other hours than usual on one date. No rows = a day off. (Not a Java exception, in spite of its name.) */
@Entity
@Table(name = "schedule_exception")
class ScheduleException {

    @Embeddable
    record Row(LocalTime fromTime, LocalTime toTime) {}

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private LocalDate date;

    @ElementCollection
    @CollectionTable(name = "schedule_exception_hours", joinColumns = @JoinColumn(name = "exception_id"))
    @BatchSize(size = 100)
    private Set<Row> hours = new HashSet<>();

    protected ScheduleException() {} // for JPA

    ScheduleException(long userId, LocalDate date) {
        this.userId = userId;
        this.date = date;
    }

    void change(Hours newHours) {
        hours.clear();
        newHours.ranges().forEach(r -> hours.add(new Row(r.from(), r.to())));
    }

    Hours toHours() {
        return new Hours(hours.stream().map(r -> new TimeRange(r.fromTime(), r.toTime())).toList());
    }

    LocalDate getDate() {
        return date;
    }
}
