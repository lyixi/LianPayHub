package com.lianpayhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.bootstrap.DefaultAdminInitializer;
import com.lianpayhub.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlIntegrationTest
@SpringBootTest(properties = {"lianpayhub.test.production-migrations=true",
        "lianpayhub.admin.default-username=admin", "lianpayhub.admin.default-password=admin123456",
        "logging.level.root=WARN"})
@AutoConfigureMockMvc
class AdminRoleIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired DefaultAdminInitializer initializer;
    @Autowired AdminUserRepository users;

    private JsonNode ok(MockHttpServletRequestBuilder request, String authorization, String json) throws Exception {
        if (authorization != null) request.header("Authorization", authorization);
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        var response = mvc.perform(request).andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("data");
    }

    private String login(String name, String password) throws Exception {
        return "Bearer " + ok(post("/admin/api/auth/login"), null,
                mapper.writeValueAsString(java.util.Map.of("username", name, "password", password))).get("token").asText();
    }

    @Test
    void rolesAreEnforcedAndChangingAnAccountRevokesItsToken() throws Exception {
        String owner = login("admin", "admin123456");
        JsonNode me = ok(get("/admin/api/auth/me"), owner, null);
        assertTrue(me.path("defaultPasswordWarning").asBoolean());
        assertEquals("SUPER_ADMIN", me.get("role").asText());
        String ownerPath = "/admin/api/admin-users/" + me.get("adminId").asLong();
        mvc.perform(put(ownerPath).header("Authorization", owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Owner\",\"role\":\"BACKEND_ADMIN\"}"))
                .andExpect(jsonPath("$.code").value(409));

        mvc.perform(post(ownerPath + "/reset-password").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"Skip-Original9\"}"))
                .andExpect(jsonPath("$.code").value(400));
        mvc.perform(post("/admin/api/admin-users").header("Authorization", owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"invalid\",\"password\":\"Valid-Test99\",\"role\":\"WEBSITE_ADMIN\",\"permissions\":[\"commerce.read\"]}"))
                .andExpect(jsonPath("$.code").value(400));
        var account = ok(post("/admin/api/admin-users"), owner,
                "{\"username\":\"editor\",\"password\":\"Editor-Initial9\",\"role\":\"WEBSITE_ADMIN\",\"permissions\":[\"products.read\"]}");
        String path = "/admin/api/admin-users/" + account.get("id").asLong();
        String editor = login("editor", "Editor-Initial9");
        ok(get("/admin/api/website/products"), editor, null);
        mvc.perform(get("/admin/api/products").param("appId", "").header("Authorization", editor))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/api/website/articles").header("Authorization", editor)).andExpect(status().isForbidden());
        for (var write : new MockHttpServletRequestBuilder[]{post("/admin/api/website/products"),
                put("/admin/api/website/products/1"), patch("/admin/api/website/products/1/status"), delete("/admin/api/website/products/1")}) {
            mvc.perform(write.header("Authorization", editor)).andExpect(status().isForbidden());
        }
        ok(post("/admin/api/admin-users/me/change-password"), editor,
                "{\"oldPassword\":\"Editor-Initial9\",\"newPassword\":\"Editor-Updated8\"}");
        String changed = login("editor", "Editor-Updated8");
        ok(put(path), owner, "{\"permissions\":[\"commerce.read\"],\"username\":\"operator\",\"displayName\":\"运营\",\"role\":\"BACKEND_ADMIN\"}");
        mvc.perform(get("/admin/api/auth/me").header("Authorization", changed)).andExpect(status().isUnauthorized());
        String backend = login("operator", "Editor-Updated8");
        ok(get("/admin/api/products"), backend, null);
        mvc.perform(get("/admin/api/website/products").header("Authorization", backend)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/api/exports/users").header("Authorization", backend)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/api/orders/1/close").header("Authorization", backend)).andExpect(status().isForbidden());
        for (String token : new String[] {backend, loginAsEditor(owner)}) {
            for (String endpoint : new String[] {"/admin/api/admin-users", "/admin/api/exports/admin-users",
                    "/admin/api/configuration-transfer/backup"}) {
                mvc.perform(get(endpoint).header("Authorization", token)).andExpect(status().isForbidden());
            }
            mvc.perform(put(path).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"displayName\":\"test\",\"role\":\"SUPER_ADMIN\"}")).andExpect(status().isForbidden());
        }
        ok(put(path), owner, "{\"displayName\":\"运营\",\"permissions\":[]}");
        mvc.perform(get("/admin/api/auth/me").header("Authorization", backend)).andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/api/products").param("appId", "").header("Authorization", login("operator", "Editor-Updated8")))
                .andExpect(status().isForbidden());
        ok(put(path), owner, "{\"displayName\":\"首页编辑\",\"role\":\"WEBSITE_ADMIN\",\"permissions\":[\"content.read\",\"content.update\"]}");
        String homeEditor = login("operator", "Editor-Updated8");
        var before = ok(get("/admin/api/website/site"), owner, null);
        var content = ok(put("/admin/api/website/content"), homeEditor, "{\"heroTitle\":\"新首页\",\"name\":\"forbidden\"}");
        assertEquals("新首页", content.get("heroTitle").asText());
        assertFalse(content.has("name"));
        assertEquals(before.get("name"), ok(get("/admin/api/website/site"), owner, null).get("name"));
        mvc.perform(get("/admin/api/website/site").header("Authorization", homeEditor)).andExpect(status().isForbidden());
        ok(put(path), owner, "{\"displayName\":\"站点编辑\",\"permissions\":[\"site.read\",\"site.update\"]}");
        String siteEditor = login("operator", "Editor-Updated8");
        assertFalse(ok(get("/admin/api/website/site"), siteEditor, null).has("heroTitle"));
        ok(put("/admin/api/website/site"), siteEditor, before.toString());
        assertEquals("新首页", ok(get("/admin/api/website/content"), owner, null).get("heroTitle").asText());
        ok(put(ownerPath), owner, "{\"username\":\"owner\",\"displayName\":\"Owner\"}");
        mvc.perform(get("/admin/api/auth/me").header("Authorization", owner)).andExpect(status().isUnauthorized());
        initializer.run(null);
        assertFalse(users.existsByUsername("admin"));
        String renamed = login("owner", "admin123456");
        assertTrue(ok(get("/admin/api/auth/me"), renamed, null).get("defaultPasswordWarning").asBoolean());
        ok(post("/admin/api/admin-users/me/change-password"), renamed,
                "{\"oldPassword\":\"admin123456\",\"newPassword\":\"Owner-Updated8\"}");
        assertFalse(ok(get("/admin/api/auth/me"), login("owner", "Owner-Updated8"), null)
                .get("defaultPasswordWarning").asBoolean());
    }

    private String loginAsEditor(String owner) throws Exception {
        ok(post("/admin/api/admin-users"), owner,
                "{\"username\":\"writer\",\"password\":\"Writer-Initial9\",\"role\":\"WEBSITE_ADMIN\",\"permissions\":[\"products.read\"]}");
        return login("writer", "Writer-Initial9");
    }
}
