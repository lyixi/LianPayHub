package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.io.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class WebsiteMcpUploadService {
    private static final int MAX_CHUNK = 8 * 1024 * 1024;
    private static final long MAX_FILE = 2L * 1024 * 1024 * 1024;
    private final Map<String, Upload> uploads = new ConcurrentHashMap<String, Upload>();

    public synchronized Map<String, Object> start(long keyId, String fileName, String contentType, String productSlug, long sizeBytes) throws IOException {
        if (fileName == null || fileName.isEmpty() || fileName.length() > 255 || fileName.contains("/") || fileName.contains("\\") || fileName.contains("\0")
                || contentType == null || contentType.length() > 100 || sizeBytes <= 0 || sizeBytes > MAX_FILE)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件名、类型或大小无效");
        if (uploads.size()>=100 || uploads.values().stream().filter(item -> item.keyId == keyId).count() >= 3)
            throw new BusinessException(ErrorCode.RATE_LIMITED, "同时最多上传 3 个文件");
        String id = UUID.randomUUID().toString();
        uploads.put(id, new Upload(keyId, fileName, contentType, productSlug, sizeBytes, Files.createTempFile("lyixi-mcp-", ".part")));
        return result(id, 0);
    }

    public Map<String, Object> append(long keyId, String id, long offset, String base64) throws IOException {
        if(offset<0)throw new BusinessException(ErrorCode.BAD_REQUEST,"偏移量不能为负数");
        Upload upload = owned(keyId, id);
        if (base64 == null || base64.length() > (MAX_CHUNK * 4 / 3) + 8) throw new BusinessException(ErrorCode.BAD_REQUEST, "分块不能超过 8 MB");
        byte[] bytes = Base64.getDecoder().decode(base64);
        if (bytes.length == 0 || bytes.length > MAX_CHUNK) throw new BusinessException(ErrorCode.BAD_REQUEST, "分块不能超过 8 MB");
        synchronized (upload) {
            if(uploads.get(id)!=upload)throw new BusinessException(ErrorCode.NOT_FOUND,"上传会话不存在");
            if (offset < upload.written && offset + bytes.length <= upload.written) {
                byte[] existing = new byte[bytes.length];
                try (RandomAccessFile file = new RandomAccessFile(upload.path.toFile(), "r")) { file.seek(offset); file.readFully(existing); }
                if (Arrays.equals(bytes, existing)) {upload.touched=Instant.now();return result(id, upload.written);}
            }
            if (offset != upload.written || upload.written + bytes.length > upload.sizeBytes)
                throw new BusinessException(ErrorCode.CONFLICT, "分块位置不匹配，当前偏移量 " + upload.written);
            Files.write(upload.path, bytes, StandardOpenOption.APPEND);
            upload.written += bytes.length;
            upload.touched = Instant.now();
            return result(id, upload.written);
        }
    }

    public MultipartFile finish(long keyId, String id) {
        Upload upload = owned(keyId, id);
        synchronized (upload) {
            if (upload.written != upload.sizeBytes) throw new BusinessException(ErrorCode.BAD_REQUEST, "文件尚未上传完整");
            return new StoredFile(upload);
        }
    }

    public String productSlug(long keyId, String id) { return owned(keyId, id).productSlug; }
    public Map<String,Object> status(long keyId,String id){Upload upload=owned(keyId,id);synchronized(upload){Map<String,Object> value=result(id,upload.written);value.put("fileName",upload.fileName);value.put("sizeBytes",upload.sizeBytes);value.put("expiresAt",upload.touched.plusSeconds(3600).toString());return value;}}
    public void remove(long keyId, String id) {
        Upload upload = owned(keyId, id);
        synchronized(upload){uploads.remove(id, upload);try { Files.deleteIfExists(upload.path); } catch (IOException ignored) { }}
    }

    @Scheduled(fixedDelay = 600000)
    public void cleanupExpired() {
        Instant cutoff = Instant.now().minusSeconds(3600);
        uploads.forEach((id, upload) -> { synchronized(upload){if (upload.touched.isBefore(cutoff)&&uploads.remove(id,upload))try{Files.deleteIfExists(upload.path);}catch(IOException ignored){}} });
    }

    private Upload owned(long keyId, String id) {
        Upload upload = uploads.get(id);
        if (upload == null || upload.keyId != keyId) throw new BusinessException(ErrorCode.NOT_FOUND, "上传会话不存在");
        return upload;
    }
    private Map<String, Object> result(String id, long offset) {
        Map<String, Object> value = new LinkedHashMap<String, Object>();
        value.put("uploadId", id); value.put("offset", offset); value.put("maxChunkBytes", MAX_CHUNK);
        return value;
    }
    private static final class Upload {
        final long keyId, sizeBytes;
        final String fileName, contentType, productSlug;
        final Path path;
        long written;
        volatile Instant touched = Instant.now();
        Upload(long keyId, String fileName, String contentType, String productSlug, long sizeBytes, Path path) {
            this.keyId = keyId; this.fileName = fileName; this.contentType = contentType; this.productSlug = productSlug; this.sizeBytes = sizeBytes; this.path = path;
        }
    }
    private static final class StoredFile implements MultipartFile {
        private final Upload upload;
        StoredFile(Upload upload) { this.upload = upload; }
        public String getName() { return "file"; }
        public String getOriginalFilename() { return upload.fileName; }
        public String getContentType() { return upload.contentType; }
        public boolean isEmpty() { return upload.sizeBytes == 0; }
        public long getSize() { return upload.sizeBytes; }
        public byte[] getBytes() throws IOException { return Files.readAllBytes(upload.path); }
        public InputStream getInputStream() throws IOException { return Files.newInputStream(upload.path); }
        public void transferTo(File dest) throws IOException { Files.copy(upload.path, dest.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    }
}
