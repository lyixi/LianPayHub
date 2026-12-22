package com.lianpayhub.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.service.ai.AceUsagePriceService;
import com.lianpayhub.domain.ai.AiPointAccount;
import com.lianpayhub.domain.ai.AiPointLedgerEntry;
import com.lianpayhub.domain.ai.AiProviderConfig;
import com.lianpayhub.domain.ai.AiPointAmount;
import com.lianpayhub.repository.AiPointAccountRepository;
import com.lianpayhub.repository.AiPointLedgerRepository;
import java.util.Map;
import java.util.ArrayList;
import java.util.Collections;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@Service
public class AiPointService {
    private static final int PURCHASE_BATCH_PAGE_SIZE = 64;
    private static final ObjectMapper PRICING_JSON = new ObjectMapper();
    private final AiPointAccountRepository accountRepository;
    private final AiPointLedgerRepository ledgerRepository;
    private final AceUsagePriceService priceService;
    private final AiModelSelectionService modelSelectionService;
    private final ProviderModelCatalogService providerCatalogs;

    @org.springframework.beans.factory.annotation.Autowired
    private AiUsageFeatures features;

    @org.springframework.beans.factory.annotation.Autowired
    private JdbcTemplate jdbc;

    @org.springframework.beans.factory.annotation.Autowired
    private com.lianpayhub.repository.AppInfoRepository apps;

    public String walletId(String appId) {
        return apps != null && appId != null && apps.findByAppId(appId)
                .map(com.lianpayhub.domain.app.AppInfo::isIndependentPointWallet).orElse(false)
                ? appId : AiPointAccountRepository.ACCOUNT_WALLET;
    }

    @Transactional
    public void classifyUsage(String requestId, String appId, String feature) {
        if (feature != null)
            ledgerRepository.findByRequestKey(requestId).ifPresent(entry -> entry.classify(feature, features.label(appId, feature)));
    }

    public AiPointService(AiPointAccountRepository accountRepository, AiPointLedgerRepository ledgerRepository,
                          AceUsagePriceService priceService, AiModelSelectionService modelSelectionService, ProviderModelCatalogService providerCatalogs) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.priceService = priceService;
        this.modelSelectionService = modelSelectionService;
        this.providerCatalogs = providerCatalogs;
    }

    @Transactional
    public Object executeAce(Long userId, String appId, AiProviderConfig platform, String operation,
                             Map<String, Object> parameters, Supplier<Object> invoke) {
        return executeAce(userId, appId, platform, operation, parameters, UUID.randomUUID().toString(), invoke);
    }

    @Transactional
    public Object executeAce(Long userId, String appId, AiProviderConfig platform, String operation,
                             Map<String, Object> parameters, String requestId, Supplier<Object> invoke) {
        if (userId == null) throw new BusinessException(ErrorCode.FORBIDDEN, "请先登录后使用 AI 服务");
        AceUsagePriceService.Quote estimate = priceService.quote(platform, operation, parameters, null);
        if (estimate.getPoints().signum() > 0) {
            AiPointAccount account = lockOrCreate(userId, walletId(appId));
            if (account.getBalancePoints().compareTo(estimate.getPoints()) < 0) throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
            Object result = invoke.get();
            AceUsagePriceService.Quote actual = priceService.quote(platform, operation, parameters, result);
            if (actual.getPoints().signum() > 0) {
                // Actual token usage can exceed the preflight estimate. Record the full charge as debt.
                settle(account, actual.getPoints());
                ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                        operation, actual.getModelName(), actual.getAceCredits(), actual.getMultiplier(),
                        actual.getPoints().negate(), account.getBalancePoints(), "CONSUME").inWallet(account.getAppId()));
            }
            return withBilling(result, actual, account.getBalancePoints());
        }
        return invoke.get();
    }

    @Transactional
    public AiChatResult executeTokenPricedChat(Long userId, String appId, AiProviderConfig platform,
                                               String model, String message, String requestId,
                                               java.util.function.Supplier<AiChatResult> invoke) {
        return executeTokenPricedGeneration(userId, appId, platform, model, message, requestId, "chat", invoke);
    }

    @Transactional
    public AiChatResult executeTokenPricedGeneration(Long userId, String appId, AiProviderConfig platform,
            String model, String message, String requestId, String type, Supplier<AiChatResult> invoke) {
        if (userId == null) throw new BusinessException(ErrorCode.FORBIDDEN, "请先登录后使用 AI 服务");
        JsonNodePricing pricing = "image".equals(type)
                ? managedPricing(platform, providerCatalogs.requireRates(platform, model, type))
                : tokenPricing(platform, model, false);
        int estimatedInput = Math.max(1, (message == null ? 0 : message.length() + 3) / 4);
        BigDecimal estimate = pricing.points(estimatedInput, 512);
        AiPointAccount account = lockOrCreate(userId, walletId(appId));
        if (account.getBalancePoints().compareTo(estimate) < 0) throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        AiChatResult result = invoke.get();
        Map<String, Object> usage = result.getUsage();
        long inputTokens = usageLong(usage, "prompt_tokens", "input_tokens", "inputTokens");
        long outputTokens = usageLong(usage, "completion_tokens", "output_tokens", "outputTokens");
        boolean managed = ProviderModelCatalogService.managed(platform.getProviderCode());
        if (managed && (!hasUsage(usage, "prompt_tokens", "input_tokens", "inputTokens")
                || !hasUsage(usage, "completion_tokens", "output_tokens", "outputTokens")))
            throw new BusinessException(ErrorCode.SERVER_ERROR, "上游响应缺少 token 用量，未扣除点数");
        if (!managed && inputTokens <= 0) inputTokens = estimatedInput;
        if (!managed && outputTokens <= 0) outputTokens = Math.max(1, (result.getContent() == null ? 0 : result.getContent().length() + 3) / 4);
        long cacheRead = usageLong(usage, "prompt_cache_hit_tokens", "cache_read_input_tokens");
        Object details = usage == null ? null : usage.get(usage.containsKey("input_tokens_details") ? "input_tokens_details" : "prompt_tokens_details");
        if (details instanceof Map) cacheRead = usageLong((Map<String, Object>) details, "cached_tokens");
        long cacheWrite = usageLong(usage, "cache_creation_input_tokens");
        if (details instanceof Map && ((Map<?, ?>) details).containsKey("cache_write_tokens"))
            cacheWrite = usageLong((Map<String, Object>) details, "cache_write_tokens");
        if (cacheRead < 0 || cacheWrite < 0 || cacheRead > inputTokens || cacheWrite > inputTokens - cacheRead)
            throw new BusinessException(ErrorCode.SERVER_ERROR, "上游缓存用量无效，未扣除点数");
        BigDecimal points = pricing.points(inputTokens, outputTokens, cacheRead, cacheWrite);
        if (points.signum() > 0) {
            settle(account, points);
            ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                    platform.getProviderCode() + "-" + type, model, null, pricing.multiplier,
                    points.negate(), account.getBalancePoints(), "CONSUME").inWallet(account.getAppId()));
        }
        Map<String, Object> billing = new java.util.LinkedHashMap<String, Object>();
        billing.put("pointsCharged", points);
        billing.put("pointsRemaining", account.getBalancePoints());
        billing.put("inputTokens", inputTokens);
        billing.put("outputTokens", outputTokens);
        billing.put("cacheReadTokens", cacheRead);
        billing.put("cacheWriteTokens", cacheWrite);
        billing.put("pricingSource", managed ? "provider_model_catalog" : "platform_token_pricing");
        if (managed) {
            billing.put("costCurrency", pricing.sourceRates.get("currency"));
            billing.put("currencyToPoints", pricing.currencyToPoints);
            billing.put("billingMultiplier", pricing.multiplier);
            billing.put("priceSnapshot", pricing.sourceRates);
            billing.put("costAmount", pricing.cost(inputTokens, outputTokens, cacheRead, cacheWrite)
                    .divide(pricing.currencyToPoints, 12, RoundingMode.HALF_UP));
        }
        billing.put("unit", "AI_POINT");
        return new AiChatResult(result, requestId, billing);
    }

    @Transactional
    public Map<String, Object> executeTokenPricedEmbedding(Long userId, String appId, AiProviderConfig platform,
                                                             String model, Object input, String requestId,
                                                             java.util.function.Supplier<Map<String, Object>> invoke) {
        if (userId == null) throw new BusinessException(ErrorCode.FORBIDDEN, "请先登录后使用 AI 服务");
        JsonNodePricing pricing = tokenPricing(platform, model, true);
        int estimatedInput = Math.max(1, approximateInputTokens(input));
        AiPointAccount account = lockOrCreate(userId, walletId(appId));
        if (account.getBalancePoints().compareTo(pricing.points(estimatedInput, 0)) < 0)
            throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        Map<String, Object> response = invoke.get();
        Object usageValue = response == null ? null : response.get("usage");
        long inputTokens = usageValue instanceof Map
                ? usageLong((Map<String, Object>) usageValue, "prompt_tokens", "input_tokens", "inputTokens") : 0;
        if (inputTokens <= 0) throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应缺少输入 token 用量");
        BigDecimal charged = pricing.points(inputTokens, 0);
        if (charged.signum() > 0) {
            settle(account, charged);
            ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                    platform.getProviderCode() + "-embeddings", model, null, pricing.multiplier,
                    charged.negate(), account.getBalancePoints(), "CONSUME").inWallet(account.getAppId()));
        }
        Map<String, Object> result = new java.util.LinkedHashMap<String, Object>(response);
        Map<String, Object> billing = new java.util.LinkedHashMap<String, Object>();
        billing.put("pointsCharged", charged);
        billing.put("pointsRemaining", account.getBalancePoints());
        result.put("_billing", billing);
        return result;
    }

    private int approximateInputTokens(Object input) {
        int length = 0;
        if (input instanceof String) length = ((String) input).length();
        else if (input instanceof Iterable) for (Object item : (Iterable<?>) input)
            if (item instanceof String) length += ((String) item).length();
        return (length + 3) / 4;
    }

    private JsonNodePricing managedPricing(AiProviderConfig platform, com.fasterxml.jackson.databind.JsonNode rates) {
            JsonNode pointPricing = providerCatalogs.pointConfig(platform);
            BigDecimal conversion = ProviderModelCatalogService.currencyToPoints(pointPricing);
            BigDecimal multiplier = ProviderModelCatalogService.multiplier(pointPricing);
            if (conversion.signum() <= 0 || multiplier.signum() <= 0)
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "点数折算或倍率无效");
            JsonNodePricing price = new JsonNodePricing(decimal(rates, "prompt").multiply(conversion),
                    decimal(rates, "completion").multiply(conversion), BigDecimal.ONE, multiplier);
            price.cacheHitPerMillion = rates.path("cacheHit").isNumber() ? rates.path("cacheHit").decimalValue().multiply(conversion) : price.inputPerMillion;
            price.cacheWritePerMillion = rates.path("cacheWrite").isNumber() ? rates.path("cacheWrite").decimalValue().multiply(conversion) : price.inputPerMillion;
            price.requestCost = rates.path("requestCost").isNumber() ? rates.path("requestCost").decimalValue().multiply(conversion) : BigDecimal.ZERO;
            price.currencyToPoints = conversion;
            price.sourceRates = PRICING_JSON.convertValue(rates, Map.class);
            return price;
    }

    private JsonNodePricing tokenPricing(AiProviderConfig platform, String model, boolean inputOnly) {
        if (ProviderModelCatalogService.managed(platform.getProviderCode()))
            return managedPricing(platform, providerCatalogs.requireRates(platform, model));
        try {
            JsonNode root = PRICING_JSON.readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson()).path("tokenPricing");
            com.fasterxml.jackson.databind.JsonNode rates = root.path("models").path(model);
            if (!rates.isObject()) rates = root.path("models").path("default");
            BigDecimal input = decimal(rates, "prompt");
            BigDecimal output = inputOnly ? BigDecimal.ZERO : decimal(rates, "completion");
            BigDecimal pointValue = decimal(root, "pointValueCny");
            BigDecimal multiplier = decimal(root, "billingMultiplier");
            if (input == null || output == null || pointValue == null || multiplier == null
                    || pointValue.signum() <= 0 || multiplier.signum() <= 0) {
                throw new BusinessException(ErrorCode.AI_MODEL_UNAVAILABLE, "该模型尚未配置可用的点数价格");
            }
            if (input.signum() < 0 || output.signum() < 0)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 模型 token 价格不能为负数");
            return new JsonNodePricing(input, output, pointValue, multiplier);
        } catch (java.io.IOException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 平台点数价格配置格式错误");
        }
    }

    private BigDecimal decimal(com.fasterxml.jackson.databind.JsonNode node, String key) {
        return node.path(key).isNumber() ? node.path(key).decimalValue() : null;
    }

    private boolean hasUsage(Map<String, Object> usage, String... keys) {
        if (usage == null) return false;
        for (String key : keys) if (usage.get(key) instanceof Number) {
            try {
                new BigDecimal(usage.get(key).toString()).longValueExact();
                return ((Number) usage.get(key)).longValue() >= 0;
            } catch (ArithmeticException | NumberFormatException ex) { return false; }
        }
        return false;
    }

    private long usageLong(Map<String, Object> usage, String... keys) {
        if (usage == null) return 0;
        for (String key : keys) {
            Object value = usage.get(key);
            if (value instanceof Number) return ((Number) value).longValue();
        }
        return 0;
    }

    private static final class JsonNodePricing {
        final BigDecimal inputPerMillion;
        final BigDecimal outputPerMillion;
        final BigDecimal pointValue;
        final BigDecimal multiplier;
        BigDecimal cacheHitPerMillion;
        BigDecimal cacheWritePerMillion;
        BigDecimal requestCost = BigDecimal.ZERO;
        BigDecimal currencyToPoints = BigDecimal.ONE;
        Map<String, Object> sourceRates;
        JsonNodePricing(BigDecimal input, BigDecimal output, BigDecimal pointValue, BigDecimal multiplier) {
            this.inputPerMillion = input; this.outputPerMillion = output;
            this.pointValue = pointValue; this.multiplier = multiplier;
            this.cacheHitPerMillion = input; this.cacheWritePerMillion = input;
        }
        BigDecimal points(long input, long output) { return points(input, output, 0, 0); }
        BigDecimal points(long input, long output, long cacheRead, long cacheWrite) {
            return AiPointAmount.charge(cost(input, output, cacheRead, cacheWrite).multiply(multiplier).divide(pointValue, 12, RoundingMode.HALF_UP));
        }
        BigDecimal cost(long input, long output, long cacheRead, long cacheWrite) {
            return inputPerMillion.multiply(BigDecimal.valueOf(input - cacheRead - cacheWrite))
                    .add(cacheHitPerMillion.multiply(BigDecimal.valueOf(cacheRead)))
                    .add(cacheWritePerMillion.multiply(BigDecimal.valueOf(cacheWrite)))
                    .add(outputPerMillion.multiply(BigDecimal.valueOf(output)))
                    .divide(BigDecimal.valueOf(1_000_000), 12, RoundingMode.HALF_UP).add(requestCost);
        }
    }

    @Transactional
    public BigDecimal grant(Long userId, String appId, BigDecimal points, String requestKey, String reason) {
        points = AiPointAmount.require(points);
        if (userId == null || appId == null || appId.trim().isEmpty() || points.signum() <= 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "点数发放参数无效");
        }
        String key = requestKey == null || requestKey.trim().isEmpty() ? UUID.randomUUID().toString() : requestKey.trim();
        AiPointLedgerEntry existing = ledgerRepository.findByRequestKey(key).orElse(null);
        if (existing != null) {
            if (!userId.equals(existing.getUserId()) || !appId.equals(existing.getAppId())
                    || existing.getDeltaPoints().compareTo(points) != 0
                    || !"GRANT".equals(existing.getEntryType()))
                throw new BusinessException(ErrorCode.CONFLICT, "点数发放幂等键已用于其他操作");
            return balance(userId, appId);
        }
        AiPointAccount account = lockOrCreate(userId, walletId(appId));
        account.credit(points);
        ledgerRepository.save(new AiPointLedgerEntry(userId, appId, null, key, reason, null, null, null,
                points, account.getBalancePoints(), "GRANT").inWallet(account.getAppId()));
        return account.getBalancePoints();
    }

    @Transactional
    public BigDecimal adjust(Long userId, String appId, BigDecimal deltaPoints, String requestKey, String reason) {
        deltaPoints = AiPointAmount.require(deltaPoints);
        if (userId == null || deltaPoints.signum() == 0
                || requestKey == null || requestKey.trim().isEmpty()
                || reason == null || reason.trim().isEmpty() || reason.trim().length() > 160) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "点数调整参数无效");
        }
        String key = requestKey.trim();
        AiPointLedgerEntry existing = ledgerRepository.findByRequestKey(key).orElse(null);
        if (existing != null) {
            if (!userId.equals(existing.getUserId())
                    || existing.getDeltaPoints().compareTo(deltaPoints) != 0 || !"ADMIN_ADJUST".equals(existing.getOperationId())) {
                throw new BusinessException(ErrorCode.CONFLICT, "点数调整幂等键已用于其他操作");
            }
            return balance(userId, appId);
        }
        AiPointAccount account = lockOrCreate(userId, walletId(appId));
        if (deltaPoints.signum() > 0) account.credit(deltaPoints);
        else {
            account.debit(deltaPoints.negate());
            consumeBatches(account, deltaPoints.negate());
        }
        ledgerRepository.save(new AiPointLedgerEntry(userId, appId == null ? "ADMIN" : appId, null, key, "ADMIN_ADJUST",
                reason == null ? null : reason.trim(), null, null, deltaPoints, account.getBalancePoints(),
                deltaPoints.signum() > 0 ? "GRANT" : "CONSUME").inWallet(account.getAppId()));
        return account.getBalancePoints();
    }

    @Transactional
    public BigDecimal grant(Long userId, String appId, long points, String requestKey, String reason) {
        return grant(userId, appId, BigDecimal.valueOf(points), requestKey, reason);
    }

    public BigDecimal adjust(Long userId, String appId, long deltaPoints, String requestKey, String reason) {
        return adjust(userId, appId, BigDecimal.valueOf(deltaPoints), requestKey, reason);
    }

    @Transactional(readOnly = true)
    public BigDecimal balance(Long userId, String appId) {
        String wallet = walletId(appId);
        if (AiPointAccountRepository.ACCOUNT_WALLET.equals(wallet)) return balance(userId);
        return accountRepository.findByUserIdAndAppId(userId, wallet).map(account -> account.getBalancePoints()
                .subtract(expiredPoints(account, LocalDateTime.now()))).orElse(AiPointAmount.ZERO);
    }

    @Transactional(readOnly = true)
    public BigDecimal balance(Long userId) {
        return accountRepository.findWallet(userId).map(account -> account.getBalancePoints()
                .subtract(expiredPoints(account, LocalDateTime.now()))).orElse(AiPointAmount.ZERO);
    }

    @Transactional(readOnly = true)
    public AiPointsSummary summary(Long userId, String appId) {
        String wallet = walletId(appId);
        BigDecimal granted = ledgerRepository.totalForWallet(userId, wallet, "GRANT");
        BigDecimal spent = ledgerRepository.totalForWallet(userId, wallet, "CONSUME");
        return new AiPointsSummary(balance(userId, appId),
                granted == null ? AiPointAmount.ZERO : granted,
                spent == null ? AiPointAmount.ZERO : spent.negate(), modelSelectionService.describe(userId, appId));
    }

    @Transactional(readOnly = true)
    public AiPointsSummary summary(Long userId) {
        BigDecimal balance = balance(userId);
        BigDecimal granted = ledgerRepository.totalGrantedForUser(userId);
        BigDecimal spent = ledgerRepository.totalSpentForUser(userId);
        return new AiPointsSummary(balance, granted == null ? AiPointAmount.ZERO : granted,
                spent == null ? AiPointAmount.ZERO : spent.negate());
    }

    @Transactional(readOnly = true)
    public Page<AiPointTransaction> transactions(Long userId, String appId, int page, int size) {
        return ledgerRepository.findByUserIdAndWalletIdOrderByIdDesc(userId, walletId(appId),
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))).map(this::transaction);
    }

    @Transactional(readOnly = true)
    public Page<AiPointTransaction> transactions(Long userId, int page, int size) {
        return ledgerRepository.findByUserIdOrderByIdDesc(userId,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))).map(this::transaction);
    }

    private AiPointTransaction transaction(AiPointLedgerEntry entry) {
        return new AiPointTransaction(entry.getId(), entry.getAppId(), entry.getEntryType(),
                    entry.getFeatureLabel() == null ? entry.getOperationId() : entry.getFeatureLabel(), entry.getFeaturePath(),
                    entry.getModelName(), entry.getDeltaPoints(), entry.getBalanceAfter(), entry.getAceCredits(),
                    entry.getMultiplier(), entry.getRequestKey(), entry.getCreatedAt());
    }

    private AiPointAccount lockOrCreate(Long userId, String wallet) {
        boolean shared = AiPointAccountRepository.ACCOUNT_WALLET.equals(wallet);
        AiPointAccount account = (shared ? accountRepository.lockWallet(userId)
                : accountRepository.lockByUserAndApp(userId, wallet)).orElse(null);
        if (account != null) {
            expireBatches(account);
            return account;
        }
        accountRepository.saveAndFlush(new AiPointAccount(userId, wallet));
        return (shared ? accountRepository.lockWallet(userId) : accountRepository.lockByUserAndApp(userId, wallet))
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVER_ERROR, "AI 点数账户初始化失败"));
    }

    @Transactional
    public void grantPurchasedPoints(Long userId, String appId, String wallet, int amount, Long orderId, LocalDateTime expiresAt) {
        AiPointAccount account = lockOrCreate(userId, wallet);
        if (jdbc.queryForObject("select count(*) from ai_point_purchase_batch where order_id = ?",
                Integer.class, orderId) > 0) return;
        BigDecimal points = BigDecimal.valueOf(amount);
        BigDecimal debt = account.getBalancePoints().min(BigDecimal.ZERO).negate();
        BigDecimal remaining = points.subtract(debt).max(BigDecimal.ZERO);
        account.credit(points);
        jdbc.update("insert into ai_point_purchase_batch (order_id,user_id,wallet_id,granted_points,remaining_points,expires_at) values (?,?,?,?,?,?)",
                orderId, userId, account.getAppId(), points, remaining, expiresAt);
        ledgerRepository.save(new AiPointLedgerEntry(userId, appId, null, "payment-order:" + orderId + ":ai-credits",
                "AI_CREDITS_ORDER", null, null, null, points, account.getBalancePoints(), "GRANT").inWallet(wallet));
    }

    private BigDecimal expiredPoints(AiPointAccount account, LocalDateTime now) {
        if (jdbc == null) return AiPointAmount.ZERO;
        return jdbc.queryForObject("select coalesce(sum(remaining_points),0) from ai_point_purchase_batch "
                        + "where user_id = ? and wallet_id = ? and expires_at <= ?",
                BigDecimal.class, account.getUserId(), account.getAppId(), now);
    }

    private void expireBatches(AiPointAccount account) {
        LocalDateTime now = LocalDateTime.now();
        BigDecimal expired = expiredPoints(account, now);
        if (expired.signum() <= 0) return;
        account.settleActualUsage(expired);
        jdbc.update("update ai_point_purchase_batch set remaining_points = 0 where user_id = ? "
                + "and wallet_id = ? and expires_at <= ? and remaining_points > 0",
                account.getUserId(), account.getAppId(), now);
        ledgerRepository.save(new AiPointLedgerEntry(account.getUserId(), account.getAppId(), null,
                UUID.randomUUID().toString(), "POINTS_EXPIRED", null, null, null, expired.negate(),
                account.getBalancePoints(), "EXPIRE").inWallet(account.getAppId()));
    }

    private void settle(AiPointAccount account, BigDecimal amount) {
        expireBatches(account);
        account.settleActualUsage(amount);
        consumeBatches(account, amount);
    }

    private void consumeBatches(AiPointAccount account, BigDecimal amount) {
        if (jdbc == null) return;
        PurchaseBalance last = null;
        while (amount.signum() > 0) {
            List<PurchaseBalance> page = nextPurchaseBalances(account, last);
            if (page.isEmpty()) return;
            List<Long> orderIds = new ArrayList<>(page.size());
            BigDecimal remainingAfterLast = BigDecimal.ZERO;
            for (PurchaseBalance batch : page) {
                BigDecimal debit = amount.min(batch.remaining);
                amount = amount.subtract(debit);
                last = batch;
                orderIds.add(batch.orderId);
                if (amount.signum() == 0) {
                    remainingAfterLast = batch.remaining.subtract(debit);
                    break;
                }
            }
            if (orderIds.size() == 1) {
                jdbc.update("update ai_point_purchase_batch set remaining_points = ? where order_id = ?",
                        remainingAfterLast, last.orderId);
            } else {
                // All visited batches except a possibly partial final one are exhausted.
                List<Object> updateParameters = new ArrayList<>(orderIds.size() + 2);
                updateParameters.add(last.orderId);
                updateParameters.add(remainingAfterLast);
                updateParameters.addAll(orderIds);
                String ids = String.join(",", Collections.nCopies(orderIds.size(), "?"));
                jdbc.update("update ai_point_purchase_batch set remaining_points = case when order_id = ? then ? "
                        + "else 0 end where order_id in (" + ids + ")", updateParameters.toArray());
            }
            if (page.size() < PURCHASE_BATCH_PAGE_SIZE) return;
        }
    }

    private List<PurchaseBalance> nextPurchaseBalances(AiPointAccount account, PurchaseBalance last) {
        String sql = "select order_id,remaining_points,expires_at from ai_point_purchase_batch "
                + "where user_id = ? and wallet_id = ? and remaining_points > 0";
        List<Object> parameters = new ArrayList<>();
        parameters.add(account.getUserId());
        parameters.add(account.getAppId());
        if (last != null && last.expiresAt == null) {
            sql += " and expires_at is null and order_id > ?";
            parameters.add(last.orderId);
        } else if (last != null) {
            sql += " and (expires_at > ? or (expires_at = ? and order_id > ?) or expires_at is null)";
            parameters.add(last.expiresAt);
            parameters.add(last.expiresAt);
            parameters.add(last.orderId);
        }
        parameters.add(PURCHASE_BATCH_PAGE_SIZE);
        return jdbc.query(sql + " order by expires_at is null,expires_at,order_id limit ? for update",
                (row, index) -> new PurchaseBalance(row.getLong(1), row.getBigDecimal(2),
                        row.getObject(3, LocalDateTime.class)), parameters.toArray());
    }

    private static final class PurchaseBalance {
        final long orderId;
        final BigDecimal remaining;
        final LocalDateTime expiresAt;

        PurchaseBalance(long orderId, BigDecimal remaining, LocalDateTime expiresAt) {
            this.orderId = orderId;
            this.remaining = remaining;
            this.expiresAt = expiresAt;
        }
    }

    @SuppressWarnings("unchecked")
    private Object withBilling(Object result, AceUsagePriceService.Quote quote, BigDecimal balance) {
        java.util.Map<String, Object> billing = new java.util.LinkedHashMap<String, Object>();
        billing.put("model", quote.getModelName());
        billing.put("aceCredits", quote.getAceCredits());
        billing.put("multiplier", quote.getMultiplier());
        billing.put("pointsCharged", quote.getPoints());
        billing.put("pointsRemaining", balance);
        if (result instanceof Map) {
            java.util.Map<String, Object> response = new java.util.LinkedHashMap<String, Object>((java.util.Map<String, Object>) result);
            response.put("_billing", billing);
            return response;
        }
        java.util.Map<String, Object> response = new java.util.LinkedHashMap<String, Object>();
        response.put("result", result);
        response.put("_billing", billing);
        return response;
    }
}
