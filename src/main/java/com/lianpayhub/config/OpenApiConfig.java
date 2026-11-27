package com.lianpayhub.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.media.NumberSchema;
import java.util.Arrays;
import org.springdoc.core.customizers.OpenApiCustomiser;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Bean
    public OpenAPI lianPayHubOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("懒一夕官网 API")
                        .version("0.1.0")
                        .description("官网内容运营、产品账号与支付服务接口文档"))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .schemaRequirement(SECURITY_SCHEME_NAME, new SecurityScheme()
                        .name(SECURITY_SCHEME_NAME)
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT"));
    }

    @Bean
    public OpenApiCustomiser embeddingInputSchema() {
        return openApi -> {
            if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) return;
            io.swagger.v3.oas.models.media.Schema<?> request = openApi.getComponents().getSchemas().get("AiEmbeddingRequest");
            if (request == null) return;
            request.addProperties("input", new ComposedSchema().oneOf(Arrays.asList(
                    new StringSchema().minLength(1),
                    new ArraySchema().items(new StringSchema().minLength(1)).minItems(1).maxItems(128)))
                    .description("一条文本或文本数组；最多 128 条，总长度最多 128000 字符"));
            io.swagger.v3.oas.models.media.Schema<?> vector = openApi.getComponents().getSchemas().get("Vector");
            if (vector != null) vector.addProperties("embedding", new ComposedSchema().oneOf(Arrays.asList(
                    new ArraySchema().items(new NumberSchema().format("double")).minItems(1),
                    new StringSchema().format("byte")))
                    .description("float 格式为数字数组；base64 格式为字符串"));
        };
    }
}
