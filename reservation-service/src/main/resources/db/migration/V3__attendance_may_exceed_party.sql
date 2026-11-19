-- BR-10 (revised with the client): hosts may admit more people than were booked.
-- Attendance must still add up (male + female) and be at least one; 200 is a typo guard, not policy.
ALTER TABLE reservation DROP CONSTRAINT ck_reservation_attendance;
ALTER TABLE reservation ADD CONSTRAINT ck_reservation_attendance CHECK (
    (attended_male IS NULL AND attended_female IS NULL)
    OR (attended_male >= 0 AND attended_female >= 0 AND attended_male + attended_female BETWEEN 1 AND 200));
