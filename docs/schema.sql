-- Database schema for the Event Ticket Booking System (MySQL 8).
-- Hibernate creates these tables automatically from the entity classes (ddl-auto=update).
-- This file is the output of SHOW CREATE TABLE on a database the application created, kept for reference.

CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `email` varchar(150) NOT NULL,
  `name` varchar(100) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `role` enum('ADMIN','USER') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6dotkott2kjsp8vw4d0m25fb7` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

CREATE TABLE `events` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `available_seats` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `description` varchar(1000) DEFAULT NULL,
  `price` decimal(10,2) NOT NULL,
  `start_time` datetime(6) NOT NULL,
  `title` varchar(150) NOT NULL,
  `total_seats` int NOT NULL,
  `venue` varchar(150) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

CREATE TABLE `bookings` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `booking_reference` varchar(30) NOT NULL,
  `cancelled_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `idempotency_key` varchar(100) NOT NULL,
  `price_per_ticket` decimal(10,2) NOT NULL,
  `quantity` int NOT NULL,
  `status` varchar(30) NOT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `event_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `payment_method` varchar(20) DEFAULT NULL,
  `payment_status` varchar(30) DEFAULT NULL,
  `utr` varchar(30) DEFAULT NULL,
  `payment_submitted_at` datetime(6) DEFAULT NULL,
  `payment_verified_at` datetime(6) DEFAULT NULL,
  `payment_verified_by` varchar(150) DEFAULT NULL,
  `payment_reject_reason` varchar(255) DEFAULT NULL,
  `hold_expires_at` datetime(6) DEFAULT NULL,
  `ticket_code` varchar(40) DEFAULT NULL,
  `checked_in_at` datetime(6) DEFAULT NULL,
  `checked_in_by` varchar(150) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_booking_user_idempotency_key` (`user_id`,`idempotency_key`),
  UNIQUE KEY `UKe92mgyq35mdeo8gc1un2o6uk0` (`booking_reference`),
  UNIQUE KEY `uk_booking_ticket_code` (`ticket_code`),
  UNIQUE KEY `uk_booking_utr` (`utr`),
  KEY `FK2ww82bk3npaiyu9oeehwtt2q3` (`event_id`),
  CONSTRAINT `FK2ww82bk3npaiyu9oeehwtt2q3` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`),
  CONSTRAINT `FKeyog2oic85xg7hsu2je2lx3s6` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

CREATE TABLE `booking_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` varchar(30) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `details` varchar(255) NOT NULL,
  `performed_by` varchar(150) NOT NULL,
  `booking_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKmmt11od6xjr6ywfpgrtsa6iiu` (`booking_id`),
  CONSTRAINT `FKmmt11od6xjr6ywfpgrtsa6iiu` FOREIGN KEY (`booking_id`) REFERENCES `bookings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

CREATE TABLE `app_settings` (
  `setting_key` varchar(60) NOT NULL,
  `setting_value` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`setting_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

