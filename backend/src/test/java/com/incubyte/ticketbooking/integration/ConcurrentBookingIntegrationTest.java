package com.incubyte.ticketbooking.integration;

import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Proves the race-condition rules with real threads and a real database (no mocks).
class ConcurrentBookingIntegrationTest extends IntegrationTestBase {

    private static final String SUCCESS = "SUCCESS";
    private static final String SOLD_OUT = "SOLD_OUT";

    @Autowired
    private BookingService bookingService;

    // Runs all tasks at the same moment and returns each task's result text.
    private List<String> runAtTheSameTime(List<Callable<String>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (Callable<String> task : tasks) {
            futures.add(pool.submit(() -> {
                startSignal.await();
                return task.call();
            }));
        }
        startSignal.countDown();

        List<String> results = new ArrayList<>();
        for (Future<String> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    private long count(List<String> results, String wanted) {
        return results.stream().filter(wanted::equals).count();
    }

    private User saveUser(String email) {
        return userRepository.save(new User("User", email, "not-used", Role.USER, LocalDateTime.now()));
    }

    @Test
    void twentyUsersFightForFiveSeatsAndExactlyFiveWin() throws Exception {
        Event event = saveUpcomingEvent(5);
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String email = saveUser("user" + i + "@example.com").getEmail();
            tasks.add(() -> {
                try {
                    bookingService.createBooking(email, "key-" + email, new BookingRequest(event.getId(), 1));
                    return SUCCESS;
                } catch (ConflictException soldOut) {
                    return SOLD_OUT;
                }
            });
        }

        List<String> results = runAtTheSameTime(tasks);

        assertEquals(5, count(results, SUCCESS));
        assertEquals(15, count(results, SOLD_OUT));
        Event after = eventRepository.findById(event.getId()).orElseThrow();
        assertEquals(0, after.getAvailableSeats());
        assertEquals(5, bookingRepository.sumQuantityByEventAndStatus(event.getId(), BookingStatus.CONFIRMED));
    }

    @Test
    void mixedQuantitiesNeverExceedCapacity() throws Exception {
        Event event = saveUpcomingEvent(10);
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String email = saveUser("user" + i + "@example.com").getEmail();
            int quantity = (i % 3) + 1; // 1, 2 or 3 tickets
            tasks.add(() -> {
                try {
                    bookingService.createBooking(email, "key-" + email, new BookingRequest(event.getId(), quantity));
                    return SUCCESS;
                } catch (ConflictException soldOut) {
                    return SOLD_OUT;
                }
            });
        }

        runAtTheSameTime(tasks);

        Event after = eventRepository.findById(event.getId()).orElseThrow();
        long sold = bookingRepository.sumQuantityByEventAndStatus(event.getId(), BookingStatus.CONFIRMED);
        // The seat counter and the bookings table must always agree, and never go past capacity.
        assertEquals(after.getTotalSeats() - after.getAvailableSeats(), sold);
        assertEquals(true, sold <= 10);
        assertEquals(true, after.getAvailableSeats() >= 0);
    }

    @Test
    void sameUserDoubleClickingAtTheSameTimeCreatesOneBooking() throws Exception {
        Event event = saveUpcomingEvent(10);
        String email = saveUser("asha@example.com").getEmail();
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> bookingService
                    .createBooking(email, "double-click", new BookingRequest(event.getId(), 2))
                    .bookingReference());
        }

        List<String> references = runAtTheSameTime(tasks);

        assertEquals(1, references.stream().distinct().count());
        assertEquals(1, bookingRepository.count());
        assertEquals(8, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void cancellingTheSameBookingFromManyThreadsRestoresSeatsOnce() throws Exception {
        Event event = saveUpcomingEvent(10);
        String email = saveUser("asha@example.com").getEmail();
        Long bookingId = bookingService.createBooking(email, "key-1", new BookingRequest(event.getId(), 4)).id();
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> {
                try {
                    bookingService.cancelBooking(email, bookingId);
                    return SUCCESS;
                } catch (ConflictException alreadyCancelled) {
                    return "ALREADY_CANCELLED";
                }
            });
        }

        List<String> results = runAtTheSameTime(tasks);

        assertEquals(1, count(results, SUCCESS));
        assertEquals(7, count(results, "ALREADY_CANCELLED"));
        assertEquals(10, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
    }
}
