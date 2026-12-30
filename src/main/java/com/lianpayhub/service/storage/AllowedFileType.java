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
    GZ(FileCategory.DOWNLOAD, new byte[]{0x1F, (byte) 0x8B}, "application/gzip", ".tar.gz", ".tgz", ".gz"),
    RAR(FileCategory.DOWNLOAD, new byte[]{0x52,0x61,0x72,0x21,0x1A,0x07}, "application/vnd.rar", ".rar"),
    SEVEN_ZIP(FileCategory.DOWNLOAD, new byte[]{0x37,0x7A,(byte)0xBC,(byte)0xAF,0x27,0x1C}, "application/x-7z-compressed", ".7z"),
    BZIP2(FileCategory.DOWNLOAD, new byte[]{0x42,0x5A,0x68}, "application/x-bzip2", ".tar.bz2", ".tbz2", ".tbz", ".bz2"),
    XZ(FileCategory.DOWNLOAD, new byte[]{(byte)0xFD,0x37,0x7A,0x58,0x5A,0x00}, "application/x-xz", ".tar.xz", ".txz", ".xz"),
    ZSTD(FileCategory.DOWNLOAD, new byte[]{0x28,(byte)0xB5,0x2F,(byte)0xFD}, "application/zstd", ".tar.zst", ".tzst", ".zst", ".zstd"),
    LZIP(FileCategory.DOWNLOAD, new byte[]{0x4C,0x5A,0x49,0x50}, "application/octet-stream", ".tar.lz", ".lz"),
    LZ4(FileCategory.DOWNLOAD, new byte[]{0x04,0x22,0x4D,0x18}, "application/octet-stream", ".tar.lz4", ".lz4"),
    COMPRESS(FileCategory.DOWNLOAD, new byte[]{0x1F,(byte)0x9D}, "application/octet-stream", ".tar.z", ".z"),
    TAR(FileCategory.DOWNLOAD, null, "application/x-tar", ".tar"),
    DEB(FileCategory.DOWNLOAD, new byte[]{0x21,0x3C,0x61,0x72,0x63,0x68,0x3E,0x0A}, "application/vnd.debian.binary-package", ".deb", ".udeb"),
    RPM(FileCategory.DOWNLOAD, new byte[]{(byte)0xED,(byte)0xAB,(byte)0xEE,(byte)0xDB}, "application/x-rpm", ".rpm"),
    APPIMAGE(FileCategory.DOWNLOAD, new byte[]{0x7F,0x45,0x4C,0x46}, "application/octet-stream", ".appimage"),
    FLATPAK(FileCategory.DOWNLOAD, null, "application/octet-stream", ".flatpak", ".flatpakref", ".flatpakrepo"),
    SNAP(FileCategory.DOWNLOAD, new byte[]{0x68,0x73,0x71,0x73}, "application/octet-stream", ".snap"),
    LINUX_INSTALLER(FileCategory.DOWNLOAD, null, "application/octet-stream", ".run", ".bin", ".sh"),
    ALPINE_APK(FileCategory.DOWNLOAD, new byte[]{0x1F,(byte)0x8B}, "application/gzip", ".apk"),
    PKG(FileCategory.DOWNLOAD, null, "application/octet-stream", ".pkg", ".mpkg"),
    MSI(FileCategory.DOWNLOAD, new byte[]{(byte)0xD0,(byte)0xCF,0x11,(byte)0xE0,(byte)0xA1,(byte)0xB1,0x1A,(byte)0xE1}, "application/octet-stream", ".msi", ".msp", ".mst"),
    APPX(FileCategory.DOWNLOAD, new byte[]{0x50,0x4B,0x03,0x04}, "application/octet-stream", ".appx", ".appxbundle", ".msix", ".msixbundle"),
    ANDROID_BUNDLE(FileCategory.DOWNLOAD, new byte[]{0x50,0x4B,0x03,0x04}, "application/octet-stream", ".apkx", ".xapk", ".apks", ".apkm", ".aab"),
    IPA(FileCategory.DOWNLOAD, new byte[]{0x50,0x4B,0x03,0x04}, "application/octet-stream", ".ipa"),
    DISK_IMAGE(FileCategory.DOWNLOAD, null, "application/octet-stream", ".iso", ".img"),
    MP4(FileCategory.VIDEO, null, "video/mp4", ".mp4"),
    WEBM(FileCategory.VIDEO, new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}, "video/webm", ".webm"),

    SVG(FileCategory.IMAGE, null, "image/svg+xml", ".svg"),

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
    public String extensionFor(String filename) {
        if(filename==null)return null;
        String lower=filename.toLowerCase(java.util.Locale.ROOT),matched=null;
        for(String ext:extensions)if(lower.endsWith(ext)&&(matched==null||ext.length()>matched.length()))matched=ext;
        return matched;
    }
    public static AllowedFileType forFilename(String filename) {
        AllowedFileType result=null;int length=0;
        for(AllowedFileType type:values()){String ext=type.extensionFor(filename);if(ext!=null&&ext.length()>length){result=type;length=ext.length();}}
        return result;
    }
    public static java.util.List<String> extensionsFor(FileCategory category) {
        java.util.Set<String> result=new java.util.LinkedHashSet<String>();
        for(AllowedFileType type:values())if(type.category==category)java.util.Collections.addAll(result,type.extensions);
        return new java.util.ArrayList<String>(result);
    }
}
