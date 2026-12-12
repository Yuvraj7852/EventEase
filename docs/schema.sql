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
  `status` enum('CANCELLED','CONFIRMED') NOT NULL,
  `total_amount` decimal(12,2) NOT NULL,
  `event_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_booking_user_idempotency_key` (`user_id`,`idempotency_key`),
  UNIQUE KEY `UKe92mgyq35mdeo8gc1un2o6uk0` (`booking_reference`),
  KEY `FK2ww82bk3npaiyu9oeehwtt2q3` (`event_id`),
  CONSTRAINT `FK2ww82bk3npaiyu9oeehwtt2q3` FOREIGN KEY (`event_id`) REFERENCES `events` (`id`),
  CONSTRAINT `FKeyog2oic85xg7hsu2je2lx3s6` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

CREATE TABLE `booking_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` enum('CANCELLED','CONFIRMED') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `details` varchar(255) NOT NULL,
  `performed_by` varchar(150) NOT NULL,
  `booking_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKmmt11od6xjr6ywfpgrtsa6iiu` (`booking_id`),
  CONSTRAINT `FKmmt11od6xjr6ywfpgrtsa6iiu` FOREIGN KEY (`booking_id`) REFERENCES `bookings` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
;

