package com.incubyte.ticketbooking.integration;

import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.PaymentRejectRequest;
import com.incubyte.ticketbooking.dto.PaymentSubmitRequest;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.service.BookingService;
import com.incubyte.ticketbooking.service.PaymentService;
import com.incubyte.ticketbooking.service.PaymentSettingsService;
import com.incubyte.ticketbooking.dto.PaymentSettingsRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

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

@TestPropertySource(properties = {
        "app.payments.enabled=true",
        "app.payments.expiry-job.enabled=false"
})
class ConcurrentPaymentIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BookingService bookingService;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private PaymentSettingsService paymentSettingsService;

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

    @Test
    void concurrentApproveAndRejectAllowsOnlyOneWinnerAndNeverDoubleReleasesSeats() throws Exception {
        paymentSettingsService.updateSettings(new PaymentSettingsRequest("stagepass@upi", "Stagepass"));
        Event event = saveUpcomingEvent(10);
        userRepository.save(new User("Asha", "asha@example.com", "hash", Role.USER, LocalDateTime.now()));
        Long bookingId = bookingService.createBooking("asha@example.com", "k-race",
                new BookingRequest(event.getId(), 4, PaymentMethod.UPI)).id();
        paymentService.submitUtr("asha@example.com", bookingId, new PaymentSubmitRequest("123456789012"));

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> {
                try {
                    paymentService.approvePayment("admin@example.com", bookingId);
                    return "APPROVED";
                } catch (ConflictException ex) {
                    return "CONFLICT";
                }
            });
            tasks.add(() -> {
                try {
                    paymentService.rejectPayment("admin@example.com", bookingId,
                            new PaymentRejectRequest("Mismatch"));
                    return "REJECTED";
                } catch (ConflictException ex) {
                    return "CONFLICT";
                }
            });
        }

        List<String> results = runAtTheSameTime(tasks);
        long winners = results.stream().filter(r -> r.equals("APPROVED") || r.equals("REJECTED")).count();
        long conflicts = results.stream().filter("CONFLICT"::equals).count();

        assertEquals(1, winners);
        assertEquals(7, conflicts);

        BookingStatus finalStatus = bookingRepository.findById(bookingId).orElseThrow().getStatus();
        int availableSeats = eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats();
        if (finalStatus == BookingStatus.CONFIRMED) {
            assertEquals(6, availableSeats);
        } else {
            assertEquals(BookingStatus.CANCELLED, finalStatus);
            assertEquals(10, availableSeats);
        }
    }
}
