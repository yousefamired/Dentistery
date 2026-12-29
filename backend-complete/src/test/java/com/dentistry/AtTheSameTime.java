package com.dentistry;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** For the question "what if two people do this at the same moment?". */
public final class AtTheSameTime {

    private AtTheSameTime() {}

    /** Sends all of them at once. The answers come back in the same order. */
    public static List<Answer> send(List<Supplier<Answer>> requests) {
        try (ExecutorService threads = Executors.newFixedThreadPool(requests.size())) {
            return answersOf(start(requests, threads));
        }
    }

    /**
     * Makes the worst moment happen every time instead of once in a while: holds a row, waits until all requests stand
     * in line for it, and only then lets go.
     *
     * @param holdRow such as "select 1 from supply where id = 1 for update"
     */
    public static List<Answer> sendWhileHeld(String holdRow, JdbcTemplate jdbc, TransactionTemplate transaction,
                                             List<Supplier<Answer>> requests) {
        try (ExecutorService threads = Executors.newFixedThreadPool(requests.size())) {
            List<Future<Answer>> sent = new ArrayList<>();
            transaction.executeWithoutResult(status -> {
                jdbc.queryForList(holdRow);
                sent.addAll(start(requests, threads));
                await().atMost(Duration.ofSeconds(20)).until(() -> waitingForALock(jdbc) == requests.size());
            });
            return answersOf(sent);
        }
    }

    private static int waitingForALock(JdbcTemplate jdbc) {
        return jdbc.queryForObject("""
                select count(*) from pg_stat_activity
                where datname = current_database() and wait_event_type = 'Lock'""", Integer.class);
    }

    private static List<Future<Answer>> start(List<Supplier<Answer>> requests, ExecutorService threads) {
        var everybodyReady = new CountDownLatch(requests.size());
        return requests.stream().map(request -> threads.submit(() -> {
            everybodyReady.countDown();
            everybodyReady.await();
            return request.get();
        })).toList();
    }

    private static List<Answer> answersOf(List<Future<Answer>> sent) {
        return sent.stream().map(future -> {
            try {
                return future.get(30, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new AssertionError("A request did not finish", e);
            }
        }).toList();
    }
}
