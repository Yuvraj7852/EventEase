-- EventEase (Stagepass) Payment, QR Ticket & Check-in Migration for MySQL 8
-- Run this script ONCE on the production database AFTER taking a backup and BEFORE setting PAYMENTS_ENABLED=true.
-- Safe to deploy the new code first with PAYMENTS_ENABLED=false, run this script, then flip PAYMENTS_ENABLED=true.

-- 1. Convert native MySQL enum columns to VARCHAR(30) so new statuses and audit actions can be saved.
--    (Hibernate ddl-auto=update does not alter existing enum columns.)
ALTER TABLE `bookings` MODIFY `status` VARCHAR(30) NOT NULL;
ALTER TABLE `booking_audit` MODIFY `action` VARCHAR(30) NOT NULL;

-- 2. Add nullable payment, seat-hold, ticket, and gate check-in columns to bookings.
ALTER TABLE `bookings`
    ADD COLUMN `payment_method` VARCHAR(20) NULL,
    ADD COLUMN `payment_status` VARCHAR(30) NULL,
    ADD COLUMN `utr` VARCHAR(30) NULL,
    ADD COLUMN `payment_submitted_at` DATETIME(6) NULL,
    ADD COLUMN `payment_verified_at` DATETIME(6) NULL,
    ADD COLUMN `payment_verified_by` VARCHAR(150) NULL,
    ADD COLUMN `payment_reject_reason` VARCHAR(255) NULL,
    ADD COLUMN `hold_expires_at` DATETIME(6) NULL,
    ADD COLUMN `ticket_code` VARCHAR(40) NULL,
    ADD COLUMN `checked_in_at` DATETIME(6) NULL,
    ADD COLUMN `checked_in_by` VARCHAR(150) NULL;

-- 3. Add unique indexes for ticket_code and utr (multiple NULL values are permitted in MySQL 8).
ALTER TABLE `bookings`
    ADD UNIQUE INDEX `uk_booking_ticket_code` (`ticket_code`),
    ADD UNIQUE INDEX `uk_booking_utr` (`utr`);

-- 4. Create settings table for admin-configurable UPI ID and payee name.
CREATE TABLE IF NOT EXISTS `app_settings` (
    `setting_key` VARCHAR(60) NOT NULL,
    `setting_value` VARCHAR(255) DEFAULT NULL,
    PRIMARY KEY (`setting_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. Backfill existing CONFIRMED bookings so legacy users can immediately view and print QR tickets.
UPDATE `bookings`
SET
    `payment_status` = 'PAID',
    `payment_method` = 'LEGACY',
    `ticket_code` = CONCAT('TK-', UPPER(REPLACE(UUID(), '-', '')))
WHERE `status` = 'CONFIRMED'
  AND (`ticket_code` IS NULL OR `payment_status` IS NULL);


-- =============================================================================
-- ROLLBACK SECTION (run ONLY if you need to undo this migration completely)
-- Note: For a quick operational rollback, simply set PAYMENTS_ENABLED=false;
-- these nullable columns are harmless when the flag is off.
-- =============================================================================
-- SET @confirm_rollback = 0; -- Review carefully before running statements below manually:
--
-- DELETE FROM `booking_audit`
-- WHERE `action` IN ('PAYMENT_SUBMITTED', 'PAYMENT_APPROVED', 'PAYMENT_REJECTED', 'CASH_RECEIVED', 'EXPIRED', 'CHECKED_IN');
--
-- UPDATE `bookings` SET `status` = 'CANCELLED' WHERE `status` IN ('PENDING', 'EXPIRED');
--
-- DROP TABLE IF EXISTS `app_settings`;
--
-- ALTER TABLE `bookings`
--     DROP INDEX `uk_booking_ticket_code`,
--     DROP INDEX `uk_booking_utr`,
--     DROP COLUMN `payment_method`,
--     DROP COLUMN `payment_status`,
--     DROP COLUMN `utr`,
--     DROP COLUMN `payment_submitted_at`,
--     DROP COLUMN `payment_verified_at`,
--     DROP COLUMN `payment_verified_by`,
--     DROP COLUMN `payment_reject_reason`,
--     DROP COLUMN `hold_expires_at`,
--     DROP COLUMN `ticket_code`,
--     DROP COLUMN `checked_in_at`,
--     DROP COLUMN `checked_in_by`;
--
-- ALTER TABLE `bookings` MODIFY `status` ENUM('CANCELLED', 'CONFIRMED') NOT NULL;
-- ALTER TABLE `booking_audit` MODIFY `action` ENUM('CANCELLED', 'CONFIRMED') NOT NULL;
