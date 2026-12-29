package com.lianpayhub;

import com.fasterxml.jackson.databind.*;
import com.lianpayhub.domain.website.*;
import com.lianpayhub.repository.*;
import com.lianpayhub.service.website.WebsiteCounterService;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlIntegrationTest
@SpringBootTest(properties={"spring.main.banner-mode=off","logging.level.root=WARN","lianpayhub.security.jwt-secret=website-test-secret","lianpayhub.admin.default-username=admin","lianpayhub.admin.default-password=admin123456"})
@AutoConfigureMockMvc
class WebsiteCounterIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired WebsiteProductRepository products;
    @Autowired WebsitePageRepository pages;
    @Autowired WebsiteArticleRepository articles;
    @Autowired WebsiteCounterService counters;
    @Autowired JdbcTemplate jdbc;
    private final UUID visitor = UUID.randomUUID();

    private void send(String kind, long id, String action, String agent) throws Exception {
        var event = mapper.createObjectNode().put("kind",kind).put("id",id).put("visitor",visitor.toString());
        if (action != null) event.put("actionId",action);
        mvc.perform(post("/api/site/v1/events").header("User-Agent",agent)
                .contentType("application/json").content(event.toString())).andExpect(status().isNoContent());
    }

    private JsonNode adminItem(String path, long id, String token) throws Exception {
        var result = mvc.perform(get("/admin/api/website/"+path).header("Authorization","Bearer "+token))
                .andExpect(status().isOk()).andReturn().getResponse();
        for (JsonNode item : mapper.readTree(result.getContentAsByteArray()).path("data"))
            if (item.path("id").asLong()==id) return item;
        throw new AssertionError(result.getContentAsString());
    }

    @Test void onlyPublishedTargetsCountAndAdminSeesIndependentTotals() throws Exception {
        var p = new WebsiteProduct("counter-test",null,"test","",null,null,null,null,null,"",0);
        p.setActions(List.of(new ProductAction("site","/a","LINK",null),
                new ProductAction("file","/a","DOWNLOAD",null), new ProductAction("hidden","","LINK",null)));
        products.save(p);
        send("PRODUCT",p.getId(),null,"Mozilla");
        assertNull(counters.totals("PRODUCT").get(p.getId().toString()));
        p.changeStatus(ContentStatus.PUBLISHED);
        products.save(p);
        var page = new WebsitePage("counter-page","page",null,null,"text",null,null,0);
        page.changeStatus(ContentStatus.PUBLISHED);
        pages.save(page);
        var article = new WebsiteArticle("counter-article","NEWS","article",null,null,"text",null,null);
        article.changeStatus(ContentStatus.PUBLISHED);
        articles.save(article);
        send("PAGE",page.getId(),null,"Googlebot");
        assertNull(counters.totals("PAGE").get(page.getId().toString()));
        for (int n=0;n<2;n++) {
            send("PRODUCT",p.getId(),null,"Mozilla");
            send("ARTICLE",article.getId(),null,"Mozilla");
            send("PAGE",page.getId(),null,"Mozilla");
            for (var action:p.getActions()) send("ACTION",p.getId(),action.actionId,"Mozilla");
        }
        send("ACTION",p.getId(),UUID.randomUUID().toString(),"Mozilla");
        assertEquals(2,counters.totals("ACTION").size());
        var login = mvc.perform(post("/admin/api/auth/login").contentType("application/json")
                .content("{\"username\":\"admin\",\"password\":\"admin123456\"}")).andReturn().getResponse();
        String token=mapper.readTree(login.getContentAsByteArray()).at("/data/token").asText();
        mvc.perform(get("/admin/api/website/traffic?period=TODAY")).andExpect(status().isUnauthorized());
        for (String period:List.of("TODAY","YESTERDAY","WEEK","MONTH")) {
            var response = mvc.perform(get("/admin/api/website/traffic").param("period",period)
                    .header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse();
            var report=mapper.readTree(response.getContentAsByteArray()).path("data");
            var points=report.path("points");
            assertFalse(points.isEmpty());
            if (period.equals("YESTERDAY")) {
                assertEquals(24,points.size());
                assertTrue(report.path("rankings").isEmpty());
                continue;
            }
            if (!period.equals("TODAY")) assertEquals(period.equals("WEEK")?7:30,points.size());
            assertEquals(2,report.at("/rankings/ACTION").size());
            assertEquals(1,report.at("/rankings/PRODUCT/0/hits").asLong());
            assertEquals(2,points.get(points.size()-1).path("clicks").asLong());
        }
        var product=adminItem("products",p.getId(),token);
        assertEquals(1,product.path("viewCount").asLong());
        for(int i=0;i<3;i++) assertEquals(i==2?0:1,product.path("actionCounts").path(p.getActions().get(i).actionId).asLong(-1));
        assertEquals(1,adminItem("articles",article.getId(),token).path("viewCount").asLong());
        assertEquals(1,adminItem("pages",page.getId(),token).path("viewCount").asLong());
    }

    @Test void concurrentDuplicatesIpLimitAndExpiry() throws Exception {
        try(var pool=Executors.newFixedThreadPool(6)) {
            List<Future<?>> work=new ArrayList<>();
            for(int i=0;i<12;i++) work.add(pool.submit(()->counters.count("TEST:1","same","ip")));
            for(var task:work) task.get();
        }
        assertEquals(1L,counters.totals("TEST").get("1"));
        for(int i=0;i<25;i++) counters.count("TEST:1","other"+i,"ip");
        assertEquals(20L,counters.totals("TEST").get("1"));
        counters.count("TEST:1","same","new-ip");
        assertEquals(20L,counters.totals("TEST").get("1"));
        jdbc.update("UPDATE website_counter SET expires_ms=0 WHERE counter_key LIKE 'visitor:%' OR counter_key LIKE 'ip:%'");
        counters.count("TEST:1","same","ip");
        counters.cleanup();
        assertEquals(21L,counters.totals("TEST").get("1"));
    }
}
