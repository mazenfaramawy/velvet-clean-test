package com.werkhaus.velvet.guest.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.security.VelvetPrincipal;
import com.werkhaus.velvet.guest.domain.Guest;
import com.werkhaus.velvet.guest.domain.GuestNote;
import com.werkhaus.velvet.guest.repository.GuestNoteRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Free-text notes on a guest ("prefers the corner table", "celebrating 10 years"). */
@Service
public class NoteService {

    private final GuestService guests;
    private final GuestNoteRepository notes;
    private final CurrentUser currentUser;

    public NoteService(GuestService guests, GuestNoteRepository notes, CurrentUser currentUser) {
        this.guests = guests;
        this.notes = notes;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<GuestNote> list(UUID guestId) {
        return notes.findByGuestIdOrderByCreatedAtDesc(guests.get(guestId).getId());
    }

    @Transactional
    public GuestNote add(UUID guestId, String body) {
        Guest guest = guests.get(guestId);
        VelvetPrincipal me = currentUser.principal();
        return notes.save(new GuestNote(guest, me.userId(), me.name(), body.trim()));
    }

    /** Authors delete their own notes; admins may delete any. */
    @Transactional
    public void delete(UUID guestId, UUID noteId) {
        Guest guest = guests.get(guestId);
        GuestNote note = notes.findByIdAndGuestId(noteId, guest.getId()).orElseThrow(() -> ApiException.notFound("Note", noteId));
        VelvetPrincipal me = currentUser.principal();
        if (me.isAgent() && !note.getAuthorId().equals(me.userId())) {
            throw ApiException.forbidden("Only the author or an admin can delete this note");
        }
        notes.delete(note);
    }
}
