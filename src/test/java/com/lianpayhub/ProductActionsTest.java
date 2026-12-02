package com.lianpayhub;

import com.lianpayhub.domain.website.*;
import com.lianpayhub.common.error.BusinessException;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductActionsTest {
    @Test void rejectsExecutableAndAmbiguousUrls(){
        for(String url:Arrays.asList("javascript:alert(1)","data:text/html,hello","//evil.example/a","/\\evil.example","https://user:pass@example.com","/test\n")){
            assertFalse(ProductActions.safeUrl(url),url);
            if(!url.endsWith("\n"))assertThrows(BusinessException.class,()->ProductActions.encode(Arrays.asList(new ProductAction("link",url,"LINK",null))));
        }
        assertTrue(ProductActions.safeUrl("/media/website/a.zip"));
        assertTrue(ProductActions.safeUrl("https://example.com/site?a=1&b=2"));
    }
    @Test void legacyWebsiteAndInstallerKeepDifferentLabelsAndExplicitEmptyWins(){
        assertEquals("LINK",ProductActions.read(null,null,"https://example.com/",null).get(0).type);
        assertEquals("前往官网",ProductActions.read(null,null,"https://example.com/",null).get(0).label);
        assertEquals("DOWNLOAD",ProductActions.read(null,null,"/media/a.zip",null).get(0).type);
        assertTrue(ProductActions.read("[]",null,"/media/a.zip","https://example.com").isEmpty());
        String encoded=ProductActions.encode(Arrays.asList(new ProductAction(" 获取 Windows ","","DOWNLOAD","windows"),new ProductAction(" 官网 "," https://example.com ","LINK",null)));
        List<ProductAction> result=ProductActions.read(encoded,null,null,null);
        assertEquals("获取 Windows",result.get(0).label);assertEquals("",result.get(0).url);
        assertEquals("https://example.com",result.get(1).url);
    }
}
