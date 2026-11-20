package com.werkhaus.velvet.event.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** One of the other people in a group request (the host is on the request itself). */
@Entity
@Table(name = "event_request_guest")
public class EventRequestGuest {

    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, updatable = false)
    private EventRequest request;

    @Column(nullable = false)
    private int position;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(length = 30)
    private String phone;

    @Column(length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Gender gender;

    @Column(name = "ticket_type_id")
    private UUID ticketTypeId;

    protected EventRequestGuest() {
    }

    EventRequestGuest(EventRequest request, int position, String fullName, String phone, String email, Gender gender,
                      UUID ticketTypeId) {
        this.request = request;
        this.ticketTypeId = ticketTypeId;
        this.position = position;
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.gender = gender;
    }

    public UUID getId() {
        return id;
    }

    public int getPosition() {
        return position;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public Gender getGender() {
        return gender;
    }

    public UUID getTicketTypeId() {
        return ticketTypeId;
    }
}
