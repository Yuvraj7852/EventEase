package com.incubyte.ticketbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, length = 150)
    private String venue;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    // Current ticket price. Bookings keep their own copy (price snapshot).
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(length = 60)
    private String category;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    public Event() {
    }

    public Event(String title, String description, String venue, LocalDateTime startTime,
                 BigDecimal price, int totalSeats, LocalDateTime createdAt) {
        this(title, description, venue, startTime, price, totalSeats, createdAt, "GENERAL", null);
    }

    public Event(String title, String description, String venue, LocalDateTime startTime,
                 BigDecimal price, int totalSeats, LocalDateTime createdAt, String category, String imageUrl) {
        this.title = title;
        this.description = description;
        this.venue = venue;
        this.startTime = startTime;
        this.price = price;
        this.totalSeats = totalSeats;
        this.availableSeats = totalSeats;
        this.createdAt = createdAt;
        this.category = (category == null || category.isBlank()) ? "GENERAL" : category.trim().toUpperCase();
        this.imageUrl = (imageUrl == null || imageUrl.isBlank()) ? null : imageUrl.trim();
    }

    public boolean hasStarted(LocalDateTime now) {
        return !startTime.isAfter(now);
    }

    public void reserveSeats(int quantity) {
        this.availableSeats = this.availableSeats - quantity;
    }

    public void releaseSeats(int quantity) {
        this.availableSeats = this.availableSeats + quantity;
    }

    public void increaseCapacityTo(int newTotalSeats) {
        int extraSeats = newTotalSeats - this.totalSeats;
        this.totalSeats = newTotalSeats;
        this.availableSeats = this.availableSeats + extraSeats;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalDateTime startTime) {
        this.startTime = startTime;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getCategory() {
        return category == null || category.isBlank() ? "GENERAL" : category;
    }

    public void setCategory(String category) {
        this.category = (category == null || category.isBlank()) ? "GENERAL" : category.trim().toUpperCase();
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = (imageUrl == null || imageUrl.isBlank()) ? null : imageUrl.trim();
    }
}
