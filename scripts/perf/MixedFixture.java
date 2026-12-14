import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.LianPayHubApplication;
import com.lianpayhub.domain.ai.AiModelCatalogSnapshot;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AppAiProviderSetting;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.app.AppType;
import com.lianpayhub.domain.user.BindType;
import com.lianpayhub.domain.user.UserAppBinding;
import com.lianpayhub.domain.user.UserInfo;
import com.lianpayhub.repository.AiModelCatalogSnapshotRepository;
import com.lianpayhub.repository.AiProviderConfigRepository;
import com.lianpayhub.repository.AppAiProviderSettingRepository;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.repository.UserAppBindingRepository;
import com.lianpayhub.repository.UserInfoRepository;
import com.lianpayhub.service.ai.AiPointService;
import com.lianpayhub.service.security.JwtService;
import org.springframework.boot.SpringApplication;

public class MixedFixture {
    public static void main(String[] args) throws Exception {
        int walletCount = Integer.getInteger("lyixi.perf.wallet-count", 16);
        var context = SpringApplication.run(LianPayHubApplication.class, args);
        try {
            var mapper = context.getBean(ObjectMapper.class);
            String appId = "mixed-perf-fixture";
            String key = "synthetic-isolated-mixed-fixture-key";
            context.getBean(AppInfoRepository.class).saveAndFlush(
                new AppInfo(appId, "Mixed performance fixture", key, AppType.STANDARD, true, false));
            var platform = context.getBean(AiProviderConfigRepository.class).saveAndFlush(
                new AiProviderConfig("moacode", "Mixed performance mock",
                    "http://127.0.0.1:33394/v1", null,
                    "{\"apiType\":\"responses\",\"defaultModel\":\"model-a\",\"modelPointPricing\":{\"currencyToPoints\":100,\"billingMultiplier\":1.5}}",
                    "{\"apiKey\":\"isolated\"}"));
            context.getBean(AppAiProviderSettingRepository.class).saveAndFlush(
                new AppAiProviderSetting(appId, "moacode", platform.getId(), true, false, true, 0L, 0L, null));
            var models = new ArrayList<>();
            for (int i = 0; i < 128; i++) {
                String model = (i == 64) ? "model-a" : "model-b-" + i;
                models.add(Map.of("id", model, "type", "chat", "owned_by", "vendor", "source", "fixture",
                    "rates", Map.of("currency", "USD", "prompt", 1, "completion", 2)));
            }
            var snapshot = new AiModelCatalogSnapshot(platform.getId());
            snapshot.succeed(mapper.writeValueAsString(models));
            context.getBean(AiModelCatalogSnapshotRepository.class).saveAndFlush(snapshot);

            var tokens = new ArrayList<String>();
            var jwt = context.getBean(JwtService.class);
            var points = context.getBean(AiPointService.class);
            for (int i = 0; i < walletCount; i++) {
                String mobile = Long.toString(10088000000L + i);
                var user = context.getBean(UserInfoRepository.class).saveAndFlush(new UserInfo(mobile));
                context.getBean(UserAppBindingRepository.class).saveAndFlush(
                    new UserAppBinding(user.getId(), appId, BindType.MOBILE_LOGIN));
                points.grant(user.getId(), appId, new BigDecimal("10000"), "mixed-perf-fixture-" + i, "fixture");
                tokens.add(jwt.generateUserToken(user.getId(), appId, mobile, user.getTokenVersion()));
            }
            mapper.writeValue(Path.of(System.getProperty("lyixi.perf.manifest")).toFile(),
                Map.of("appId", appId, "key", key, "platform", platform.getId(), "tokens", tokens));
        } catch (Exception failure) {
            context.close();
            throw failure;
        }
    }
}
