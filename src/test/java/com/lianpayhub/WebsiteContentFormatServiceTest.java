package com.lianpayhub;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.service.website.WebsiteContentFormatService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WebsiteContentFormatServiceTest {
    private final WebsiteContentFormatService formats = new WebsiteContentFormatService();

    @Test void rendersMarkdownWithTablesAndEscapesRawHtml() {
        String html = formats.render("# Guide\n\n<script>alert(1)</script>\n\n| A | B |\n| - | - |\n| 1 | 2 |", "MARKDOWN");
        assertTrue(html.contains("class=\"markdown-body\""));
        assertTrue(html.contains("<h1>Guide</h1>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("<table>"));
    }

    @Test void escapesPlainTextAndPreservesLineBreaks() {
        String html = formats.render("<img src=x>\nnext", "TXT");
        assertTrue(html.contains("&lt;img src=x&gt;<br>next"));
    }

    @Test void rejectsUnknownFormatAndOversizedHtml() {
        assertThrows(BusinessException.class, () -> formats.render("body", "DOCX"));
        assertThrows(BusinessException.class, () -> formats.render("x".repeat(1_000_001), "HTML"));
    }
}
