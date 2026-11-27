package com.lianpayhub.service.ai;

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
    private final AiPointAccountRepository accountRepository;
    private final AiPointLedgerRepository ledgerRepository;
    private final AceUsagePriceService priceService;
    private final AiModelSelectionService modelSelectionService;

    public AiPointService(AiPointAccountRepository accountRepository, AiPointLedgerRepository ledgerRepository,
                          AceUsagePriceService priceService, AiModelSelectionService modelSelectionService) {
        this.accountRepository = accountRepository;
        this.ledgerRepository = ledgerRepository;
        this.priceService = priceService;
        this.modelSelectionService = modelSelectionService;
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
            AiPointAccount account = lockOrCreate(userId);
            if (account.getBalancePoints().compareTo(estimate.getPoints()) < 0) throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
            Object result = invoke.get();
            AceUsagePriceService.Quote actual = priceService.quote(platform, operation, parameters, result);
            if (actual.getPoints().signum() > 0) {
                // Actual token usage can exceed the preflight estimate. Record the full charge as debt.
                account.settleActualUsage(actual.getPoints());
                ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                        operation, actual.getModelName(), actual.getAceCredits(), actual.getMultiplier(),
                        actual.getPoints().negate(), account.getBalancePoints(), "CONSUME"));
            }
            return withBilling(result, actual, account.getBalancePoints());
        }
        return invoke.get();
    }

    @Transactional
    public AiChatResult executeTokenPricedChat(Long userId, String appId, AiProviderConfig platform,
                                               String model, String message, String requestId,
                                               java.util.function.Supplier<AiChatResult> invoke) {
        if (userId == null) throw new BusinessException(ErrorCode.FORBIDDEN, "请先登录后使用 AI 服务");
        JsonNodePricing pricing = tokenPricing(platform, model);
        int estimatedInput = Math.max(1, (message == null ? 0 : message.length() + 3) / 4);
        BigDecimal estimate = pricing.points(estimatedInput, 512);
        AiPointAccount account = lockOrCreate(userId);
        if (account.getBalancePoints().compareTo(estimate) < 0) throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        AiChatResult result = invoke.get();
        Map<String, Object> usage = result.getUsage();
        long inputTokens = usageLong(usage, "prompt_tokens", "input_tokens", "inputTokens");
        long outputTokens = usageLong(usage, "completion_tokens", "output_tokens", "outputTokens");
        if (inputTokens <= 0) inputTokens = estimatedInput;
        if (outputTokens <= 0) outputTokens = Math.max(1, (result.getContent() == null ? 0 : result.getContent().length() + 3) / 4);
        BigDecimal points = pricing.points(inputTokens, outputTokens);
        if (points.signum() > 0) {
            account.settleActualUsage(points);
            ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                    platform.getProviderCode() + "-chat", model, null, pricing.multiplier,
                    points.negate(), account.getBalancePoints(), "CONSUME"));
        }
        Map<String, Object> billing = new java.util.LinkedHashMap<String, Object>();
        billing.put("pointsCharged", points);
        billing.put("pointsRemaining", account.getBalancePoints());
        billing.put("inputTokens", inputTokens);
        billing.put("outputTokens", outputTokens);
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
        AiPointAccount account = lockOrCreate(userId);
        if (account.getBalancePoints().compareTo(pricing.points(estimatedInput, 0)) < 0)
            throw new BusinessException(ErrorCode.AI_POINTS_INSUFFICIENT);
        Map<String, Object> response = invoke.get();
        Object usageValue = response == null ? null : response.get("usage");
        long inputTokens = usageValue instanceof Map
                ? usageLong((Map<String, Object>) usageValue, "prompt_tokens", "input_tokens", "inputTokens") : 0;
        if (inputTokens <= 0) throw new BusinessException(ErrorCode.SERVER_ERROR, "向量响应缺少输入 token 用量");
        BigDecimal charged = pricing.points(inputTokens, 0);
        if (charged.signum() > 0) {
            account.settleActualUsage(charged);
            ledgerRepository.save(new AiPointLedgerEntry(userId, appId, platform.getId(), requestId,
                    platform.getProviderCode() + "-embeddings", model, null, pricing.multiplier,
                    charged.negate(), account.getBalancePoints(), "CONSUME"));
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

    private JsonNodePricing tokenPricing(AiProviderConfig platform, String model) {
        return tokenPricing(platform, model, false);
    }

    private JsonNodePricing tokenPricing(AiProviderConfig platform, String model, boolean inputOnly) {
        try {
            com.fasterxml.jackson.databind.JsonNode root = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(platform.getConfigJson() == null ? "{}" : platform.getConfigJson()).path("tokenPricing");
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
        JsonNodePricing(BigDecimal input, BigDecimal output, BigDecimal pointValue, BigDecimal multiplier) {
            this.inputPerMillion = input; this.outputPerMillion = output;
            this.pointValue = pointValue; this.multiplier = multiplier;
        }
        BigDecimal points(long input, long output) {
            BigDecimal cost = inputPerMillion.multiply(BigDecimal.valueOf(input))
                    .add(outputPerMillion.multiply(BigDecimal.valueOf(output)))
                    .divide(BigDecimal.valueOf(1_000_000), 12, RoundingMode.HALF_UP);
            return AiPointAmount.charge(cost.multiply(multiplier).divide(pointValue, 12, RoundingMode.HALF_UP));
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
            return accountRepository.findWallet(userId).map(AiPointAccount::getBalancePoints).orElse(AiPointAmount.ZERO);
        }
        AiPointAccount account = lockOrCreate(userId);
        account.credit(points);
        ledgerRepository.save(new AiPointLedgerEntry(userId, appId, null, key, reason, null, null, null,
                points, account.getBalancePoints(), "GRANT"));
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
            return accountRepository.findWallet(userId).map(AiPointAccount::getBalancePoints).orElse(AiPointAmount.ZERO);
        }
        AiPointAccount account = lockOrCreate(userId);
        if (deltaPoints.signum() > 0) account.credit(deltaPoints);
        else account.debit(deltaPoints.negate());
        ledgerRepository.save(new AiPointLedgerEntry(userId, appId == null ? "ADMIN" : appId, null, key, "ADMIN_ADJUST",
                reason == null ? null : reason.trim(), null, null, deltaPoints, account.getBalancePoints(),
                deltaPoints.signum() > 0 ? "GRANT" : "CONSUME"));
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
        return balance(userId);
    }

    @Transactional(readOnly = true)
    public BigDecimal balance(Long userId) {
        return accountRepository.findWallet(userId).map(AiPointAccount::getBalancePoints).orElse(AiPointAmount.ZERO);
    }

    @Transactional(readOnly = true)
    public AiPointsSummary summary(Long userId, String appId) {
        AiPointsSummary account = summary(userId);
        return new AiPointsSummary(account.getBalancePoints(), account.getTotalGrantedPoints(),
                account.getTotalSpentPoints(), modelSelectionService.describe(userId, appId));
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
        return transactions(userId, page, size);
    }

    @Transactional(readOnly = true)
    public Page<AiPointTransaction> transactions(Long userId, int page, int size) {
        return ledgerRepository.findByUserIdOrderByIdDesc(userId,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))).map(entry -> {
            return new AiPointTransaction(entry.getId(), entry.getAppId(), entry.getEntryType(), entry.getOperationId(),
                    entry.getModelName(), entry.getDeltaPoints(), entry.getBalanceAfter(), entry.getAceCredits(),
                    entry.getMultiplier(), entry.getRequestKey(), entry.getCreatedAt());
        });
    }

    private AiPointAccount lockOrCreate(Long userId) {
        AiPointAccount account = accountRepository.lockWallet(userId).orElse(null);
        if (account != null) return account;
        accountRepository.saveAndFlush(new AiPointAccount(userId, AiPointAccountRepository.ACCOUNT_WALLET));
        return accountRepository.lockWallet(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVER_ERROR, "AI 点数账户初始化失败"));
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
