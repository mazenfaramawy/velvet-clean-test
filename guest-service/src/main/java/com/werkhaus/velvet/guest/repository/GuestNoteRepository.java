package com.werkhaus.velvet.guest.repository;

import com.werkhaus.velvet.guest.domain.GuestNote;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuestNoteRepository extends JpaRepository<GuestNote, UUID> {

    List<GuestNote> findByGuestIdOrderByCreatedAtDesc(UUID guestId);

    Optional<GuestNote> findByIdAndGuestId(UUID id, UUID guestId);
}
