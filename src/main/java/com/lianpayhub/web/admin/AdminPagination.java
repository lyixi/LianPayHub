package com.lianpayhub.web.admin;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Zero-based pagination for admin lists. Bulk exports have a separate limit. */
final class AdminPagination {
    private AdminPagination() {}

    static PageRequest page(int page, int size) {
        return page(page, size, Sort.by(Sort.Direction.DESC, "id"));
    }

    static PageRequest page(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100), sort);
    }
}
