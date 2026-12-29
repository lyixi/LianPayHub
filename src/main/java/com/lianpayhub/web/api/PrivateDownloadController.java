package com.lianpayhub.web.api;

import com.lianpayhub.config.StorageProperties;
import com.lianpayhub.domain.app.AppStatus;
import com.lianpayhub.domain.storage.UserFile;
import com.lianpayhub.domain.user.BindingStatus;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.repository.UserFileRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.service.security.JwtService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnProperty(name = "lianpayhub.storage.backend", havingValue = "local", matchIfMissing = true)
public class PrivateDownloadController {
    private final JwtService jwt;
    private final UserFileRepository files;
    private final UserInfoRepository users;
    private final UserAppBindingRepository bindings;
    private final AppInfoRepository apps;
    private final Path root;

    public PrivateDownloadController(JwtService jwt, UserFileRepository files, UserInfoRepository users,
                                     UserAppBindingRepository bindings, AppInfoRepository apps, StorageProperties props) {
        this.jwt = jwt;
        this.files = files;
        this.users = users;
        this.bindings = bindings;
        this.apps = apps;
        this.root = Paths.get(props.getLocalPath(), "sync");
    }

    @GetMapping("/files/private/{id}")
    public ResponseEntity<FileSystemResource> download(@PathVariable Long id,
            @RequestParam(required = false) String ticket) {
        Long version = jwt.downloadVersion(ticket, id);
        if (version == null) return ResponseEntity.notFound().build();
        UserFile file = files.findById(id).filter(item -> !item.isDeleted() && item.getVersion() == version).orElse(null);
        if (file == null || !users.findById(file.getUserId()).filter(user -> user.isEnabled() && !user.isTemporarilyLocked()).isPresent()
                || !apps.findByAppId(file.getAppId()).filter(app -> app.getStatus() == AppStatus.ENABLED).isPresent()
                || !bindings.findByUserIdAndAppId(file.getUserId(), file.getAppId())
                        .filter(binding -> binding.getStatus() == BindingStatus.ENABLED).isPresent()) {
            return ResponseEntity.notFound().build();
        }
        try {
            Path path = root.getParent().resolve(file.getStorageKey()).toRealPath();
            if (!path.startsWith(root.toRealPath()) || !Files.isRegularFile(path)) return ResponseEntity.notFound().build();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .header("Referrer-Policy", "no-referrer").header("Content-Disposition", "attachment")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM).body(new FileSystemResource(path));
        } catch (IOException ex) {
            return ResponseEntity.notFound().build();
        }
    }
}
