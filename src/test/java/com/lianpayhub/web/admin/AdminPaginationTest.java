package com.lianpayhub.web.admin;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AdminPaginationTest {
    @Test
    void clampsBoundsAndPreservesCustomSort() {
        assertEquals(PageRequest.of(0, 1, Sort.Direction.DESC, "id"), AdminPagination.page(-1, 0));
        Sort sort = Sort.by("createdAt", "id");
        assertEquals(PageRequest.of(2, 100, sort), AdminPagination.page(2, 101, sort));
    }
}
