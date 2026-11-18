package com.werkhaus.velvet.guest.api;

import com.werkhaus.velvet.guest.api.dto.GuestDtos.CategoryRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CategoryResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.CategoryUpdateRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.TagRequest;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.TagResponse;
import com.werkhaus.velvet.guest.api.dto.GuestDtos.TagUpdateRequest;
import com.werkhaus.velvet.guest.service.LabelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('ADMIN','AGENT','SUPER_ADMIN')")
@Tag(name = "Guest categories & labels")
public class LabelController {

    private static final String ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";

    private final LabelService labels;

    public LabelController(LabelService labels) {
        this.labels = labels;
    }

    @GetMapping("/api/guest-categories")
    public List<CategoryResponse> categories() {
        return labels.categories().stream().map(CategoryResponse::of).toList();
    }

    @PostMapping("/api/guest-categories")
    @PreAuthorize(ADMIN)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a category; highCaliber=true makes requests auto-confirm when there is room")
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest b) {
        return CategoryResponse.of(labels.createCategory(b.name(), b.color(), b.highCaliber(), b.sortOrder()));
    }

    @PatchMapping("/api/guest-categories/{id}")
    @PreAuthorize(ADMIN)
    public CategoryResponse updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryUpdateRequest b) {
        return CategoryResponse.of(labels.updateCategory(id, b.name(), b.color(), b.highCaliber(), b.sortOrder()));
    }

    @DeleteMapping("/api/guest-categories/{id}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id) {
        labels.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/guest-tags")
    public List<TagResponse> tags() {
        return labels.tags().stream().map(TagResponse::of).toList();
    }

    @PostMapping("/api/guest-tags")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a label (admins and agents)")
    public TagResponse createTag(@Valid @RequestBody TagRequest b) {
        return TagResponse.of(labels.createTag(b.name(), b.color()));
    }

    @PatchMapping("/api/guest-tags/{id}")
    @PreAuthorize(ADMIN)
    public TagResponse updateTag(@PathVariable UUID id, @Valid @RequestBody TagUpdateRequest b) {
        return TagResponse.of(labels.updateTag(id, b.name(), b.color()));
    }

    @DeleteMapping("/api/guest-tags/{id}")
    @PreAuthorize(ADMIN)
    @Operation(summary = "Delete a label (removes it from every guest)")
    public ResponseEntity<Void> deleteTag(@PathVariable UUID id) {
        labels.deleteTag(id);
        return ResponseEntity.noContent().build();
    }
}
