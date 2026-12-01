package com.lianpayhub.service.storage;

public enum AllowedFileType {

    // 配置文件：只校验扩展名（文本类型无固定 magic bytes）
    JSON(FileCategory.CONFIG, null,
            "application/json", ".json"),
    YAML(FileCategory.CONFIG, null,
            "text/yaml", ".yml", ".yaml"),
    TOML(FileCategory.CONFIG, null,
            "text/plain", ".toml"),
    XML(FileCategory.CONFIG, null,
            "text/xml", ".xml"),
    INI(FileCategory.CONFIG, null,
            "text/plain", ".ini", ".conf", ".properties"),
    TXT(FileCategory.CONFIG, null,
            "text/plain", ".txt"),

    ZIP(FileCategory.DOWNLOAD, new byte[]{0x50, 0x4B, 0x03, 0x04}, "application/zip", ".zip"),
    DMG(FileCategory.DOWNLOAD, null, "application/x-apple-diskimage", ".dmg"),
    EXE(FileCategory.DOWNLOAD, new byte[]{0x4D, 0x5A}, "application/vnd.microsoft.portable-executable", ".exe"),
    APK(FileCategory.DOWNLOAD, new byte[]{0x50, 0x4B, 0x03, 0x04}, "application/vnd.android.package-archive", ".apk"),
    GZ(FileCategory.DOWNLOAD, new byte[]{0x1F, (byte) 0x8B}, "application/gzip", ".gz"),
    MP4(FileCategory.VIDEO, null, "video/mp4", ".mp4"),
    WEBM(FileCategory.VIDEO, new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}, "video/webm", ".webm"),

    // 图片：校验 Magic Bytes + ImageIO 解码
    JPEG(FileCategory.IMAGE,
            new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "image/jpeg", ".jpg", ".jpeg"),
    PNG(FileCategory.IMAGE,
            new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A},
            "image/png", ".png"),
    GIF(FileCategory.IMAGE,
            new byte[]{0x47, 0x49, 0x46, 0x38},
            "image/gif", ".gif"),
    WEBP(FileCategory.IMAGE,
            new byte[]{0x52, 0x49, 0x46, 0x46}, // RIFF header
            "image/webp", ".webp");

    final FileCategory category;
    final byte[] magicBytes;       // null 表示不校验 magic bytes
    final String mimeType;
    final String[] extensions;

    AllowedFileType(FileCategory category, byte[] magicBytes, String mimeType, String... extensions) {
        this.category = category;
        this.magicBytes = magicBytes;
        this.mimeType = mimeType;
        this.extensions = extensions;
    }

    public FileCategory getCategory() { return category; }
    public byte[] getMagicBytes() { return magicBytes; }
    public String getMimeType() { return mimeType; }
    public String[] getExtensions() { return extensions; }
}
