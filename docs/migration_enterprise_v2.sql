-- EventEase Enterprise Upgrade Migration (MySQL 8)
-- Backward-compatible migration: preserves all existing users, events, bookings, audits, and app_settings.
-- Take a database backup before running in production.

-- 1. Allow STAFF role on users table (convert ENUM to VARCHAR(20) safely).
ALTER TABLE `users` MODIFY `role` VARCHAR(20) NOT NULL;

-- 2. Add optional category and image_url columns to events (nullable, backward-compatible).
ALTER TABLE `events`
    ADD COLUMN `category` VARCHAR(60) NULL DEFAULT 'GENERAL',
    ADD COLUMN `image_url` VARCHAR(500) NULL;

-- 3. Create payments transaction table for payment history, gateway orders, retries, and verified revenue.
CREATE TABLE IF NOT EXISTS `payments` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `payment_reference` VARCHAR(40) NOT NULL,
    `booking_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    `event_id` BIGINT NOT NULL,
    `amount` DECIMAL(12,2) NOT NULL,
    `currency` VARCHAR(10) NOT NULL DEFAULT 'INR',
    `payment_method` VARCHAR(20) NOT NULL,
    `provider` VARCHAR(30) NOT NULL,
    `status` VARCHAR(30) NOT NULL,
    `utr` VARCHAR(30) NULL,
    `gateway_order_id` VARCHAR(80) NULL,
    `gateway_payment_id` VARCHAR(80) NULL,
    `gateway_signature` VARCHAR(255) NULL,
    `failure_reason` VARCHAR(255) NULL,
    `confirmed_by` VARCHAR(150) NULL,
    `confirmed_at` DATETIME(6) NULL,
    `created_at` DATETIME(6) NOT NULL,
    `updated_at` DATETIME(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payments_reference` (`payment_reference`),
    UNIQUE KEY `uk_payments_gateway_order` (`gateway_order_id`),
    UNIQUE KEY `uk_payments_gateway_payment` (`gateway_payment_id`),
    KEY `idx_payments_booking` (`booking_id`),
    KEY `idx_payments_user_created` (`user_id`, `created_at`),
    KEY `idx_payments_status` (`status`),
    KEY `idx_payments_utr` (`utr`),
    CONSTRAINT `fk_payments_booking` FOREIGN KEY (`booking_id`) REFERENCES `bookings` (`id`),
    CONSTRAINT `fk_payments_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
    CONSTRAINT `fk_payments_event` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 4. Create individual tickets table (1 row per ticket in a booking, independent QR codes & check-in).
CREATE TABLE IF NOT EXISTS `tickets` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `ticket_code` VARCHAR(40) NOT NULL,
    `booking_id` BIGINT NOT NULL,
    `event_id` BIGINT NOT NULL,
    `user_id` BIGINT NOT NULL,
    `ticket_number` INT NOT NULL,
    `status` VARCHAR(20) NOT NULL,
    `checked_in_at` DATETIME(6) NULL,
    `checked_in_by` VARCHAR(150) NULL,
    `created_at` DATETIME(6) NOT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ticket_code` (`ticket_code`),
    UNIQUE KEY `uk_ticket_booking_number` (`booking_id`, `ticket_number`),
    KEY `idx_tickets_event_status` (`event_id`, `status`),
    KEY `idx_tickets_booking` (`booking_id`),
    CONSTRAINT `fk_tickets_booking` FOREIGN KEY (`booking_id`) REFERENCES `bookings` (`id`),
    CONSTRAINT `fk_tickets_event` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`),
    CONSTRAINT `fk_tickets_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. Create ticket scan audit log table.
CREATE TABLE IF NOT EXISTS `ticket_scans` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `ticket_id` BIGINT NULL,
    `booking_id` BIGINT NULL,
    `ticket_code` VARCHAR(80) NOT NULL,
    `expected_event_id` BIGINT NULL,
    `actual_event_id` BIGINT NULL,
    `scanned_by` VARCHAR(150) NOT NULL,
    `result_state` VARCHAR(30) NOT NULL,
    `action_type` VARCHAR(20) NOT NULL,
    `details` VARCHAR(255) NOT NULL,
    `scanned_at` DATETIME(6) NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_ticket_scans_scanned_at` (`scanned_at`),
    KEY `idx_ticket_scans_ticket` (`ticket_id`),
    KEY `idx_ticket_scans_actual_event` (`actual_event_id`),
    CONSTRAINT `fk_ticket_scans_ticket` FOREIGN KEY (`ticket_id`) REFERENCES `tickets` (`id`),
    CONSTRAINT `fk_ticket_scans_booking` FOREIGN KEY (`booking_id`) REFERENCES `bookings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 6. Default Cash on Booking enabled if not yet set.
INSERT IGNORE INTO `app_settings` (`setting_key`, `setting_value`) VALUES ('cash_enabled', 'true');

-- 7. Backfill payment records for existing bookings that do not have a payment row yet.
INSERT INTO `payments` (
    `payment_reference`, `booking_id`, `user_id`, `event_id`, `amount`, `currency`,
    `payment_method`, `provider`, `status`, `utr`, `failure_reason`,
    `confirmed_by`, `confirmed_at`, `created_at`, `updated_at`
)
SELECT
    CONCAT('PAY-MIG-', b.id),
    b.id,
    b.user_id,
    b.event_id,
    b.total_amount,
    'INR',
    COALESCE(b.payment_method, 'LEGACY'),
    CASE
        WHEN b.payment_method = 'UPI' THEN 'MANUAL_UPI'
        WHEN b.payment_method = 'CASH' THEN 'CASH_DESK'
        WHEN b.payment_method = 'FREE' THEN 'FREE'
        ELSE 'LEGACY'
    END,
    CASE
        WHEN b.payment_status = 'PAID' THEN 'SUCCESS'
        WHEN b.payment_status = 'SUBMITTED' THEN 'PENDING_VERIFICATION'
        WHEN b.payment_status = 'REFUNDED' THEN 'REFUNDED'
        WHEN b.payment_status IN ('REJECTED', 'NOT_REQUIRED') AND b.status IN ('CANCELLED', 'EXPIRED') THEN 'FAILED'
        WHEN b.status = 'CONFIRMED' THEN 'SUCCESS'
        ELSE 'PENDING'
    END,
    b.utr,
    b.payment_reject_reason,
    b.payment_verified_by,
    b.payment_verified_at,
    b.created_at,
    COALESCE(b.payment_verified_at, b.cancelled_at, b.created_at)
FROM `bookings` b
WHERE NOT EXISTS (SELECT 1 FROM `payments` p WHERE p.booking_id = b.id);

-- Backfill one independent random-style-compatible ticket code per seat.
-- Existing booking ticket_code is preserved for ticket number 1.
INSERT INTO `tickets` (
    `ticket_code`, `booking_id`, `event_id`, `user_id`,
    `ticket_number`, `status`, `checked_in_at`,
    `checked_in_by`, `created_at`
)
SELECT
    CASE
        WHEN n.ticket_number = 1 THEN b.ticket_code
        ELSE CONCAT('TK-', REPLACE(UUID(), '-', ''))
    END,
    b.id,
    b.event_id,
    b.user_id,
    n.ticket_number,
    CASE WHEN b.checked_in_at IS NOT NULL THEN 'USED' ELSE 'ACTIVE' END,
    b.checked_in_at,
    b.checked_in_by,
    b.created_at
FROM bookings b
CROSS JOIN (
    SELECT 1 AS ticket_number UNION ALL
    SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL
    SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL
    SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
) n
WHERE b.status = 'CONFIRMED'
  AND b.ticket_code IS NOT NULL
  AND n.ticket_number <= b.quantity
  AND NOT EXISTS (
      SELECT 1 FROM tickets t
      WHERE t.booking_id = b.id
        AND t.ticket_number = n.ticket_number
  );
