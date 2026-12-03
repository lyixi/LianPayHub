package com.lianpayhub.service.website;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.website.WebsiteMedia;
import com.lianpayhub.repository.WebsiteMediaRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class WebsiteMediaUsageService {
    private final JdbcTemplate jdbc;
    private final WebsiteMediaRepository media;

    public WebsiteMediaUsageService(JdbcTemplate jdbc, WebsiteMediaRepository media) {
        this.jdbc = jdbc;
        this.media = media;
    }

    public List<Map<String, Object>> references(long mediaId) {
        WebsiteMedia item = media.findById(mediaId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "媒体不存在"));
        return references(item);
    }
    public void lock(){jdbc.queryForObject("SELECT id FROM website_mcp_write_lock WHERE id=1 FOR UPDATE",Integer.class);}

    public List<Map<String, Object>> references(WebsiteMedia item) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        String url = item.getUrl();
        add(result, "product", "SELECT slug FROM website_product WHERE LOCATE(?,CONCAT_WS(' ',actions_json,icon_url,cover_url,download_url,download_json,purchase_url,media_json,content,content_source))>0", url);
        add(result, "article", "SELECT slug FROM website_article WHERE LOCATE(?,CONCAT_WS(' ',cover_url,content,content_source))>0", url);
        add(result, "page", "SELECT slug FROM website_page WHERE LOCATE(?,CONCAT_WS(' ',cover_url,content,content_source))>0", url);
        if (!jdbc.queryForList("SELECT id FROM website_site_settings WHERE LOCATE(?,CONCAT_WS(' ',hero_carousel_json,company_principles_json,logo_url,favicon_url,social_image_url,navigation_json,footer_links_json))>0", url).isEmpty()) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("type", "site");
            result.add(row);
        }
        for (Map<String, Object> release : jdbc.queryForList("SELECT product_slug,channel,version FROM website_product_release WHERE media_id=?", item.getId())) {
            Map<String, Object> row = new LinkedHashMap<String, Object>(release);
            row.put("type", "release");
            result.add(row);
        }
        return result;
    }

    private void add(List<Map<String, Object>> result, String type, String sql, String url) {
        for (Map<String, Object> match : jdbc.queryForList(sql, url)) {
            Map<String, Object> row = new LinkedHashMap<String, Object>(match);
            row.put("type", type);
            result.add(row);
        }
    }
}
