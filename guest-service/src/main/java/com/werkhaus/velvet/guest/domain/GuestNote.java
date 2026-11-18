package com.werkhaus.velvet.guest.domain;

import com.werkhaus.velvet.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "guest_note")
public class GuestNote extends BaseEntity {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "guest_id", nullable = false, updatable = false)
    private UUID guestId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "author_name", length = 120)
    private String authorName;

    @Column(nullable = false, length = 1000)
    private String body;

    protected GuestNote() {
    }

    public GuestNote(Guest guest, UUID authorId, String authorName, String body) {
        this.organizationId = guest.getOrganizationId();
        this.guestId = guest.getId();
        this.authorId = authorId;
        this.authorName = authorName;
        this.body = body;
    }

    public UUID getGuestId() {
        return guestId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public String getAuthorName() {
        return authorName;
    }

    public String getBody() {
        return body;
    }
}
