package com.lianpayhub.web.api;

import com.lianpayhub.service.website.WebsiteContentRevision;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.FileTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
class OfficialWebsitePageCache {
    static final ClassPathResource SHELL = new ClassPathResource("static/official-ui/index.html");
    private static final int MAX_PAGE_CHARS = 256 * 1024;

    enum Page { HOME, PRODUCTS, NEWS }

    private final WebsiteContentRevision revision;
    private final boolean enabled;
    private final Map<Page, Entry> pages = new EnumMap<>(Page.class);

    OfficialWebsitePageCache(WebsiteContentRevision revision,
                             @Value("${lianpayhub.website.page-cache-enabled:false}") boolean enabled) {
        this.revision = revision;
        this.enabled = enabled;
    }

    // The caller keeps the revision and the queries used to render a miss in one repeatable-read snapshot.
    ResponseEntity<String> get(Page page, Supplier<ResponseEntity<String>> render) {
        Long version = enabled && TransactionSynchronizationManager.isCurrentTransactionReadOnly() ? revision.current() : null;
        if (version == null) return render.get();
        FileTime shell = shellVersion();
        if (shell == null) return render.get();
        synchronized (pages) {
            Entry cached = pages.get(page);
            if (cached != null && cached.version == version && cached.shell.equals(shell)) return cached.response;
        }
        ResponseEntity<String> response = render.get();
        String body = response.getBody();
        if (body != null && body.length() <= MAX_PAGE_CHARS && response.getStatusCode().is2xxSuccessful()
                && Objects.equals(shell, shellVersion())) {
            synchronized (pages) {
                Entry cached = pages.get(page);
                if (cached == null || cached.version <= version) pages.put(page, new Entry(version, shell, response));
            }
        }
        return response;
    }

    private FileTime shellVersion() {
        try {
            return SHELL.isFile() ? Files.getLastModifiedTime(SHELL.getFile().toPath()) : FileTime.fromMillis(0);
        } catch (IOException ex) {
            return null;
        }
    }

    private static final class Entry {
        final long version;
        final FileTime shell;
        final ResponseEntity<String> response;

        Entry(long version, FileTime shell, ResponseEntity<String> response) {
            this.version = version;
            this.shell = shell;
            this.response = response;
        }
    }
}
