package com.lianpayhub;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.config.StorageProperties;
import com.lianpayhub.service.storage.AllowedFileType;
import com.lianpayhub.service.storage.FileValidator;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class WebsiteSvgValidatorTest {
    private final FileValidator validator = new FileValidator(new StorageProperties());
    private static final String ROOT = "<svg xmlns='http://www.w3.org/2000/svg'>";

    private MockMultipartFile icon(String xml) {
        return new MockMultipartFile("file", "icon.svg", "image/svg+xml", xml.getBytes(StandardCharsets.UTF_8));
    }

    @Test void acceptsLocalAnimationsOnlyInWebsiteMedia() {
        var svg = icon(ROOT + "<g><animateTransform attributeName='transform' type='rotate' dur='2s' repeatCount='indefinite'/></g></svg>");
        assertEquals(AllowedFileType.SVG, validator.validateWebsiteAsset(svg));
        assertThrows(BusinessException.class, () -> validator.validate(svg));
    }

    @Test void rejectsInvalidAndActiveContent() {
        for (String xml : new String[]{"not an image", "<html/>", "<!DOCTYPE svg>" + ROOT + "</svg>",
                ROOT + "<script/></svg>", ROOT + "<foreignObject/></svg>", ROOT + "<path onload='x'/></svg>",
                ROOT + "<use href='https://example.org/logo.svg'/></svg>", ROOT + "<animate attributeName='href'/></svg>",
                ROOT + "<style>@import 'external.css';</style></svg>", ROOT + "<path fill='url(https://example.org)'/></svg>",
                ROOT + "<g>".repeat(70) + "</g>".repeat(70) + "</svg>"}) {
            assertThrows(BusinessException.class, () -> validator.validateWebsiteAsset(icon(xml)), xml);
        }
    }
}
