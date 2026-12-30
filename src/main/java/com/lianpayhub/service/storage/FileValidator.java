package com.lianpayhub.service.storage;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.config.StorageProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

@Component
public class FileValidator {

    private static final int MAGIC_READ_BYTES = 16;

    private final StorageProperties props;

    public FileValidator(StorageProperties props) {
        this.props = props;
    }

    /**
     * 校验上传文件，返回匹配的文件类型。
     * 抛出 BusinessException 表示校验不通过。
     */
    public AllowedFileType validate(MultipartFile file) {
        return validate(file, false);
    }

    /** 官网管理员资源允许经过签名校验的安装包，普通用户同步接口不允许。 */
    public AllowedFileType validateWebsiteAsset(MultipartFile file) {
        return validate(file, true);
    }

    private AllowedFileType validate(MultipartFile file, boolean allowDownloads) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件不能为空");
        }

        String ext = extractExtension(file.getOriginalFilename());
        AllowedFileType type = AllowedFileType.forFilename(file.getOriginalFilename());
        if(type==null)throw new BusinessException(ErrorCode.BAD_REQUEST,"不支持的文件类型："+ext);
        if (!allowDownloads && (type == AllowedFileType.SVG || type.category == FileCategory.DOWNLOAD || type.category == FileCategory.VIDEO)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的文件类型：" + ext);
        }

        byte[] header = readHeader(file);
        // Alpine Linux also uses .apk, with a gzip container instead of Android's ZIP.
        if(type==AllowedFileType.APK&&header.length>=2&&header[0]==0x1F&&header[1]==(byte)0x8B)type=AllowedFileType.ALPINE_APK;

        if (type.magicBytes != null) {
            checkMagicBytes(header, type);
        }
        if (type == AllowedFileType.MP4 && (header.length < 8 || header[4] != 'f' || header[5] != 't' || header[6] != 'y' || header[7] != 'p')) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "视频文件头校验失败");
        }

        long maxBytes = type.category == FileCategory.IMAGE
                ? props.getMaxImageFileBytes()
                : type.category == FileCategory.DOWNLOAD || type.category == FileCategory.VIDEO
                ? props.getMaxDownloadFileBytes()
                : props.getMaxConfigFileBytes();
        if (file.getSize() > maxBytes) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "文件超过大小限制：" + (maxBytes / 1024) + " KB");
        }

        if (type == AllowedFileType.SVG) {
            WebsiteSvgValidator.validate(file, props.getMaxImageDimension());
        } else if (type.category == FileCategory.IMAGE) {
            validateImageDimensions(file);
        }

        return type;
    }

    /**
     * 校验虚拟路径合法性（防路径穿越、层级过深）。
     */
    public String validateVirtualPath(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        // 拒绝空字节
        if (path.contains("\0")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "路径包含非法字符");
        }
        // 标准化路径，拒绝跳出根目录
        String normalized;
        try {
            normalized = Paths.get("/", path).normalize().toString().replace("\\", "/");
        } catch (InvalidPathException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "路径格式不正确");
        }
        if (!normalized.startsWith("/")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "路径不合法");
        }
        // 检查目录层级深度
        long depth = normalized.chars().filter(c -> c == '/').count();
        if (depth > props.getMaxPathDepth()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "目录层级超过上限：" + props.getMaxPathDepth());
        }
        return normalized;
    }

    private String extractExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件名缺少扩展名");
        }
        return filename.substring(filename.lastIndexOf('.')).toLowerCase(Locale.ROOT);
    }

    private byte[] readHeader(MultipartFile file) {
        try (java.io.InputStream input=file.getInputStream()) {
            byte[] buf = new byte[MAGIC_READ_BYTES];
            int total=0,read;
            while(total<buf.length&&(read=input.read(buf,total,buf.length-total))!=-1){if(read==0)break;total+=read;}
            return Arrays.copyOf(buf,total);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SERVER_ERROR, "文件读取失败");
        }
    }

    private void checkMagicBytes(byte[] header, AllowedFileType type) {
        byte[] magic = type.magicBytes;
        if (header.length < magic.length) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件内容与扩展名不匹配");
        }
        for (int i = 0; i < magic.length; i++) {
            if (header[i] != magic[i]) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "文件内容与扩展名不匹配");
            }
        }
    }

    private void validateImageDimensions(MultipartFile file) {
        try (InputStream input = file.getInputStream()) {
            BufferedImage img = ImageIO.read(input);
            if (img == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "图片无法解析，文件可能已损坏");
            }
            int maxDimension = props.getMaxImageDimension();
            if (img.getWidth() > maxDimension || img.getHeight() > maxDimension) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "图片尺寸超过上限：" + maxDimension + "px");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "图片解析失败");
        }
    }
}
