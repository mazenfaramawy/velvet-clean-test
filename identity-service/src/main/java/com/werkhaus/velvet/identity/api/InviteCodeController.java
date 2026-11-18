package com.werkhaus.velvet.identity.api;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.CreateInviteCodeRequest;
import com.werkhaus.velvet.identity.api.dto.StaffDtos.InviteCodeResponse;
import com.werkhaus.velvet.identity.service.InviteCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invite-codes")
@PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
@Tag(name = "Invite codes")
public class InviteCodeController {

    private final InviteCodeService codes;
    private final CurrentUser currentUser;
    private final Clock clock;

    public InviteCodeController(InviteCodeService codes, CurrentUser currentUser, Clock clock) {
        this.codes = codes;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an invite code for new agents")
    public InviteCodeResponse create(@Valid @RequestBody(required = false) CreateInviteCodeRequest body) {
        CreateInviteCodeRequest b = body == null ? new CreateInviteCodeRequest(null, null, null) : body;
        return InviteCodeResponse.of(codes.create(currentUser.organizationId(), b.label(), b.maxUses(), b.expiresInDays())
                .value(), clock.instant());
    }

    @GetMapping
    public List<InviteCodeResponse> list() {
        return codes.list(currentUser.organizationId()).stream()
                .map(c -> InviteCodeResponse.of(c, clock.instant())).toList();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Revoke an invite code")
    public ResponseEntity<Void> revoke(@PathVariable UUID id) {
        codes.revoke(currentUser.organizationId(), id);
        return ResponseEntity.noContent().build();
    }
}
