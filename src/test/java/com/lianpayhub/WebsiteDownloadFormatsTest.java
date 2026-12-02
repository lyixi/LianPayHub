package com.lianpayhub;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.config.StorageProperties;
import com.lianpayhub.service.storage.*;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class WebsiteDownloadFormatsTest {
    private final StorageProperties props=new StorageProperties();
    private final FileValidator validator=new FileValidator(props);
    @Test void acceptsCrossPlatformPackagesAndRejectsForgedHeaders(){
        Map<String,byte[]> cases=new LinkedHashMap<>();
        byte[] zip={0x50,0x4B,0x03,0x04,0,0,0,0};
        for(String ext:Arrays.asList("APKX","xapk","apks","apkm","appxbundle","msixbundle","ipa"))cases.put("installer."+ext,zip);
        cases.put("archive.rar",new byte[]{0x52,0x61,0x72,0x21,0x1A,0x07,0x01,0});
        cases.put("archive.7z",new byte[]{0x37,0x7A,(byte)0xBC,(byte)0xAF,0x27,0x1C});
        cases.put("alpine.apk",new byte[]{0x1F,(byte)0x8B,8,0});
        cases.put("ubuntu.deb","!<arch>\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        cases.put("fedora.rpm",new byte[]{(byte)0xED,(byte)0xAB,(byte)0xEE,(byte)0xDB});
        cases.put("desktop.AppImage",new byte[]{0x7F,0x45,0x4C,0x46,2,1,1,0});
        cases.put("desktop.snap",new byte[]{0x68,0x73,0x71,0x73});
        cases.put("portable.tar.gz",new byte[]{0x1F,(byte)0x8B,8,0});
        cases.put("portable.tar.xz",new byte[]{(byte)0xFD,0x37,0x7A,0x58,0x5A,0});
        cases.put("portable.tar.bz2",new byte[]{0x42,0x5A,0x68,0x39});
        cases.put("portable.tar.zst",new byte[]{0x28,(byte)0xB5,0x2F,(byte)0xFD});
        for(Map.Entry<String,byte[]> entry:cases.entrySet()){
            MockMultipartFile file=new MockMultipartFile("file",entry.getKey(),"application/octet-stream",entry.getValue());
            assertEquals(FileCategory.DOWNLOAD,validator.validateWebsiteAsset(file).getCategory(),entry.getKey());
            assertThrows(BusinessException.class,()->validator.validate(file),entry.getKey());
            assertThrows(BusinessException.class,()->validator.validateWebsiteAsset(new MockMultipartFile("file",entry.getKey(),"application/octet-stream","not a package".getBytes())),entry.getKey());
        }
        for(String ext:Arrays.asList("flatpak","flatpakref","flatpakrepo","pkg","run","bin")){
            MockMultipartFile file=new MockMultipartFile("file","installer."+ext,"application/octet-stream","package payload".getBytes());
            assertEquals(FileCategory.DOWNLOAD,validator.validateWebsiteAsset(file).getCategory());
            assertThrows(BusinessException.class,()->validator.validate(file));
        }
        assertThrows(BusinessException.class,()->validator.validateWebsiteAsset(new MockMultipartFile("file","package.apk.html","text/html","<script>bad</script>".getBytes())));
    }
    @Test void compoundExtensionsSizeLimitsAndShortReadsAreHandled(){
        assertEquals(".tar.gz",AllowedFileType.forFilename("App.TAR.GZ").extensionFor("App.TAR.GZ"));
        assertEquals(".tar.xz",AllowedFileType.forFilename("app.tar.xz").extensionFor("app.tar.xz"));
        byte[] bytes={0x50,0x4B,0x03,0x04,0,0,0,0};
        MockMultipartFile shortReads=new MockMultipartFile("file","installer.appxbundle","application/octet-stream",bytes){
            @Override public InputStream getInputStream(){return new ByteArrayInputStream(bytes){@Override public synchronized int read(byte[] b,int off,int len){return super.read(b,off,Math.min(len,1));}};}
        };
        assertEquals(AllowedFileType.APPX,validator.validateWebsiteAsset(shortReads));
        props.setMaxDownloadFileBytes(4);
        assertThrows(BusinessException.class,()->validator.validateWebsiteAsset(shortReads));
    }
}
