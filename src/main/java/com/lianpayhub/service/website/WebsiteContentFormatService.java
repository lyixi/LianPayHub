package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.util.Collections;
import java.util.Locale;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Service;

@Service
public class WebsiteContentFormatService {
    private final Parser parser = Parser.builder().extensions(Collections.singletonList(TablesExtension.create())).build();
    private final HtmlRenderer renderer = HtmlRenderer.builder().escapeHtml(true).extensions(Collections.singletonList(TablesExtension.create())).build();

    public String normalizeFormat(String format) {
        if (format == null || format.trim().isEmpty()) return "HTML";
        switch (format.trim().toUpperCase(Locale.ROOT)) {
            case "HTML": return "HTML";
            case "MARKDOWN": case "MD": return "MARKDOWN";
            case "TXT": case "TEXT": return "TXT";
            default: throw new BusinessException(ErrorCode.BAD_REQUEST, "contentFormat 仅支持 HTML、MARKDOWN、TXT");
        }
    }

    public String render(String content, String format) {
        if (content != null && content.length() > 1_000_000) throw new BusinessException(ErrorCode.BAD_REQUEST, "正文不能超过 100 万字符");
        String normalized = normalizeFormat(format);
        if (content == null || "HTML".equals(normalized)) return content;
        switch (normalized) {
            case "MARKDOWN":
            case "MD":
                return "<div class=\"markdown-body\">" + renderer.render(parser.parse(content)) + "</div>";
            case "TXT":
            case "TEXT":
                String escaped = Entities.escape(content).replace("\r\n", "\n").replace('\r', '\n');
                return "<div class=\"plain-text-body\"><p>" + escaped.replace("\n\n", "</p><p>").replace("\n", "<br>") + "</p></div>";
            default:
                throw new BusinessException(ErrorCode.BAD_REQUEST, "contentFormat 仅支持 HTML、MARKDOWN、TXT");
        }
    }
}
