package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.website.WebsiteMedia;
import com.lianpayhub.repository.WebsiteMediaRepository;
import com.lianpayhub.service.storage.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;

@Service
public class WebsiteMediaService {
    private final WebsiteMediaRepository media; private final StorageService storage; private final FileValidator validator; private final WebsiteMediaUsageService usage;
    public WebsiteMediaService(WebsiteMediaRepository media,StorageService storage,FileValidator validator,WebsiteMediaUsageService usage){this.media=media;this.storage=storage;this.validator=validator;this.usage=usage;}
    @Transactional(readOnly=true) public List<WebsiteMedia> list(){return media.findAllByOrderByCreatedAtDesc();}
    public static Map<String,Object> formats(){Map<String,Object> result=new LinkedHashMap<String,Object>();result.put("downloadExtensions",AllowedFileType.extensionsFor(FileCategory.DOWNLOAD));result.put("imageExtensions",AllowedFileType.extensionsFor(FileCategory.IMAGE));result.put("videoExtensions",AllowedFileType.extensionsFor(FileCategory.VIDEO));return result;}
    @Transactional public WebsiteMedia upload(MultipartFile file,String title,String altText,String description){
        AllowedFileType type=validator.validateWebsiteAsset(file);if(type.getCategory()!=FileCategory.IMAGE && type.getCategory()!=FileCategory.DOWNLOAD && type.getCategory()!=FileCategory.VIDEO)throw new BusinessException(ErrorCode.BAD_REQUEST,"不支持的官网资源类型");
        String original=file.getOriginalFilename()==null?"file":file.getOriginalFilename();String extension=type.extensionFor(original);String folder=type.getCategory()==FileCategory.DOWNLOAD?"downloads/":type.getCategory()==FileCategory.VIDEO?"videos/":"";String key="website/"+folder+UUID.randomUUID()+extension;
        MessageDigest digest;
        try { digest=MessageDigest.getInstance("SHA-256"); } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        try(InputStream input=new DigestInputStream(file.getInputStream(),digest)){storage.store(key,input,file.getSize(),type.getMimeType());}catch(IOException e){throw new BusinessException(ErrorCode.SERVER_ERROR,"文件读取失败");}
        StringBuilder hash=new StringBuilder(64);for(byte b:digest.digest())hash.append(String.format("%02x",b & 0xff));
        String url=storage.getDownloadUrl(key,Duration.ofDays(3650));WebsiteMedia item=new WebsiteMedia(key,url,original,type.getMimeType(),file.getSize(),blank(title,original),altText,description);item.setSha256(hash.toString());return media.save(item);
    }
    @Transactional public WebsiteMedia update(Long id,String title,String altText,String description){usage.lock();WebsiteMedia item=get(id);item.update(title,altText,description);return media.save(item);}
    @Transactional public void delete(Long id){usage.lock();WebsiteMedia item=get(id);if(!usage.references(item).isEmpty())throw new BusinessException(ErrorCode.CONFLICT,"媒体仍被官网内容或产品发布记录引用");storage.delete(item.getStorageKey());media.delete(item);}
    private WebsiteMedia get(Long id){return media.findById(id).orElseThrow(()->new BusinessException(ErrorCode.NOT_FOUND,"媒体不存在"));}
    private String blank(String value,String fallback){return value==null||value.trim().isEmpty()?fallback:value.trim();}
}
