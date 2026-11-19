package com.werkhaus.velvet.reservation.support;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.common.service.ServiceCallContext;
import com.werkhaus.velvet.reservation.client.GuestClient;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory guest-service: one profile per (organization, phone), simple E.164 for Egyptian
 * numbers, idempotent counters per (reservation, kind), BR-09 at 3 no-shows.
 */
public class FakeGuests implements GuestClient {

    record Profile(UUID id, UUID org, String name, String phone, String email,
                   AtomicInteger visits, AtomicInteger noShows) {
    }

    private final Map<String, Profile> byOrgPhone = new ConcurrentHashMap<>();
    private final Map<UUID, Profile> byId = new ConcurrentHashMap<>();
    private final Set<String> counted = ConcurrentHashMap.newKeySet();
    public final Set<String> blacklistedPhones = ConcurrentHashMap.newKeySet();
    public final Set<String> vipPhones = ConcurrentHashMap.newKeySet();
    private final CurrentUser currentUser;
    public volatile boolean down;

    public FakeGuests(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    public static String e164(String raw) {
        String d = raw.replaceAll("\\D", "");
        if (d.startsWith("0020")) {
            d = d.substring(2);
        }
        if (d.startsWith("0")) {
            d = "20" + d.substring(1);
        }
        if (d.length() != 12 || !d.startsWith("201")) {
            throw new BusinessRuleException(ErrorCode.BR_12, "Phone number is not valid");
        }
        return "+" + d;
    }

    @Override
    public Match findOrCreate(FindOrCreate r) {
        failIfDown();
        UUID caller = ServiceCallContext.currentOrganization() != null
                ? ServiceCallContext.currentOrganization() : currentUser.organizationId();
        if (!caller.equals(r.organizationId())) {
            throw ApiException.forbidden("Organization mismatch");
        }
        String phone = e164(r.phone());
        boolean[] created = {false};
        Profile p = byOrgPhone.computeIfAbsent(r.organizationId() + phone, k -> {
            created[0] = true;
            Profile np = new Profile(UUID.randomUUID(), r.organizationId(), r.fullName(), phone, r.email(),
                    new AtomicInteger(), new AtomicInteger());
            byId.put(np.id(), np);
            return np;
        });
        return new Match(view(p), created[0]);
    }

    @Override
    public Guest get(UUID id) {
        failIfDown();
        Profile p = byId.get(id);
        if (p == null) {
            throw ApiException.notFound("Guest", id);
        }
        return view(p);
    }

    @Override
    public Counted count(UUID guestId, CounterEvent event) {
        failIfDown();
        Profile p = byId.get(guestId);
        boolean fresh = counted.add(event.reservationId() + ":" + event.kind());
        boolean auto = false;
        if (fresh && event.kind().equals("VISIT")) {
            p.visits().incrementAndGet();
        }
        if (fresh && event.kind().equals("NO_SHOW") && p.noShows().incrementAndGet() >= 3 && blacklistedPhones.add(p.phone())) {
            auto = true;
        }
        return new Counted(view(p), fresh, auto);
    }

    public int visits(String rawPhone, UUID org) {
        Profile p = byOrgPhone.get(org + e164(rawPhone));
        return p == null ? 0 : p.visits().get();
    }

    private Guest view(Profile p) {
        return new Guest(p.id(), p.name(), p.phone(), p.email(), blacklistedPhones.contains(p.phone()),
                vipPhones.contains(p.phone()), vipPhones.contains(p.phone()) ? "VIP" : null, p.visits().get(), p.noShows().get());
    }

    private void failIfDown() {
        if (down) {
            throw ApiException.serviceUnavailable("guest-service", null);
        }
    }
}
