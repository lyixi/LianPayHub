package com.lianpayhub.domain.website;

import com.lianpayhub.service.website.WebsiteContentFormatService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WebsiteProductRecoveryTest {
    private final WebsiteContentFormatService formats = new WebsiteContentFormatService();

    private WebsiteProduct load(String source) {
        var product = new WebsiteProduct("sample", null, "sample", null, null, null, null, null, null,
                formats.render(source, "MARKDOWN"), 0);
        product.setContentSource(source, "MARKDOWN");
        product.recoverLegacyContent();
        return product;
    }

    @Test void unwrapsOnlyGeneratedDocumentsAndKeepsExamplesEscaped() {
        String markdown = "## 标题\n\n![图片](/images/a.jpg)\n\n`<script>`";
        String rendered = formats.render(markdown, "MARKDOWN");
        assertEquals(markdown, load(markdown).getContentSource());
        assertEquals("MARKDOWN", load(markdown).getContentFormat());
        for (String source : new String[]{rendered, formats.render(rendered, "MARKDOWN")}) {
            WebsiteProduct product = load(source);
            assertEquals("HTML", product.getContentFormat());
            assertNull(product.getContentSource());
            assertTrue(product.getContent().contains("<h2>标题</h2>"));
            assertTrue(product.getContent().contains("src=\"/images/a.jpg\""));
            assertTrue(product.getContent().contains("&lt;script&gt;"));
        }
    }

    @Test void sanitizesUntrustedMarkup() {
        String source = "<div class=\"markdown-body\"><p onclick=\"alert(1)\">保留</p><script>alert(1)</script></div>";
        assertEquals("<div class=\"markdown-body\"><p>保留</p></div>", load(source).getContent());
    }
}
