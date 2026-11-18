package com.werkhaus.velvet.guest.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.guest.domain.GuestCategory;
import com.werkhaus.velvet.guest.domain.GuestTag;
import com.werkhaus.velvet.guest.repository.GuestCategoryRepository;
import com.werkhaus.velvet.guest.repository.GuestTagRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories (ADMIN manages) and labels (any staff creates; ADMIN renames/deletes). */
@Service
public class LabelService {

    private final GuestCategoryRepository categories;
    private final GuestTagRepository tags;
    private final CurrentUser currentUser;

    public LabelService(GuestCategoryRepository categories, GuestTagRepository tags, CurrentUser currentUser) {
        this.categories = categories;
        this.tags = tags;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<GuestCategory> categories() {
        return categories.findByOrganizationIdOrderBySortOrderAscNameAsc(org());
    }

    @Transactional
    public GuestCategory createCategory(String name, String color, boolean highCaliber, Integer sortOrder) {
        if (categories.existsByOrganizationIdAndNameIgnoreCase(org(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "Category exists", Map.of("name", "is already used"));
        }
        return categories.save(new GuestCategory(org(), name.trim(), color == null ? "#B08D57" : color, highCaliber,
                sortOrder == null ? 0 : sortOrder));
    }

    @Transactional
    public GuestCategory updateCategory(UUID id, String name, String color, Boolean highCaliber, Integer sortOrder) {
        GuestCategory c = category(id);
        if (name != null && !name.trim().equalsIgnoreCase(c.getName())
                && categories.existsByOrganizationIdAndNameIgnoreCase(org(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "Category exists", Map.of("name", "is already used"));
        }
        c.update(name == null ? null : name.trim(), color, highCaliber, sortOrder);
        return c;
    }

    /** Guests in this category become uncategorized (FK on delete set null). */
    @Transactional
    public void deleteCategory(UUID id) {
        categories.delete(category(id));
    }

    @Transactional(readOnly = true)
    public List<GuestTag> tags() {
        return tags.findByOrganizationIdOrderByNameAsc(org());
    }

    @Transactional
    public GuestTag createTag(String name, String color) {
        if (tags.existsByOrganizationIdAndNameIgnoreCase(org(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "Label exists", Map.of("name", "is already used"));
        }
        return tags.save(new GuestTag(org(), name.trim(), color == null ? "#4A1426" : color,
                currentUser.principal().userId()));
    }

    @Transactional
    public GuestTag updateTag(UUID id, String name, String color) {
        GuestTag t = tags.findByIdAndOrganizationId(id, org()).orElseThrow(() -> ApiException.notFound("Label", id));
        if (name != null && !name.trim().equalsIgnoreCase(t.getName())
                && tags.existsByOrganizationIdAndNameIgnoreCase(org(), name.trim())) {
            throw new ApiException(ErrorCode.CONFLICT, "Label exists", Map.of("name", "is already used"));
        }
        t.update(name == null ? null : name.trim(), color);
        return t;
    }

    /** Removes the label from every guest (link rows cascade). */
    @Transactional
    public void deleteTag(UUID id) {
        tags.delete(tags.findByIdAndOrganizationId(id, org()).orElseThrow(() -> ApiException.notFound("Label", id)));
    }

    private GuestCategory category(UUID id) {
        return categories.findByIdAndOrganizationId(id, org()).orElseThrow(() -> ApiException.notFound("Category", id));
    }

    private UUID org() {
        return currentUser.organizationId();
    }
}
