package com.lianpayhub;

import com.lianpayhub.common.error.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void missingResourceKeepsJsonErrorForApiClients() throws Exception {
        for (String accept : new String[]{"application/json", "*/*"}) {
            mvc.perform(get("/missing").header("Accept", accept))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(404))
                    .andExpect(jsonPath("$.message").value("资源不存在"));
        }
    }

    @Test
    void missingResourceReturnsEmpty404WithoutServletErrorDispatch() throws Exception {
        for (String accept : new String[]{"image/*", "text/css", "text/html", "application/json;q=0", "invalid"}) {
            mvc.perform(get("/missing").header("Accept", accept))
                    .andExpect(status().isNotFound())
                    .andExpect(content().string(""))
                    .andExpect(result -> assertNull(result.getResponse().getErrorMessage()));
        }
    }

    @Test
    void unsupportedRepresentationReturns406() throws Exception {
        mvc.perform(get("/json").accept("image/png"))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().string(""))
                .andExpect(result -> assertNull(result.getResponse().getErrorMessage()));
    }

    @RestController
    static class TestController {
        @GetMapping("/missing")
        void missing() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/missing", "missing");
        }

        @GetMapping(value = "/json", produces = "application/json")
        String json() {
            return "{}";
        }
    }
}
