package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.TicketScanLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketScanLogRepository extends JpaRepository<TicketScanLog, Long> {

    List<TicketScanLog> findTop20ByOrderByScannedAtDesc();

    Page<TicketScanLog> findAllByOrderByScannedAtDesc(Pageable pageable);
}
