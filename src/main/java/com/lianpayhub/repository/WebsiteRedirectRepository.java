package com.lianpayhub.repository;

import com.lianpayhub.domain.website.WebsiteRedirect;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WebsiteRedirectRepository extends JpaRepository<WebsiteRedirect, Long> {
    List<WebsiteRedirect> findAllByOrderByIdDesc();
    List<WebsiteRedirect> findByEnabledTrue();
}
