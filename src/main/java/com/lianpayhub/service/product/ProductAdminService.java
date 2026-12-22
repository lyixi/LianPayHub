package com.lianpayhub.service.product;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.ai.PointBenefits;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.repository.AppInfoRepository;
import com.lianpayhub.repository.PaymentOrderRepository;
import com.lianpayhub.repository.ProductInfoRepository;
import com.lianpayhub.repository.ProductPlanRepository;
import com.lianpayhub.repository.PurchasePageConfigRepository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.Comparator;

@Service
public class ProductAdminService {
    private final ProductInfoRepository productInfoRepository;
    private final ProductPlanRepository productPlanRepository;
    private final AppInfoRepository appInfoRepository;
    private final PaymentOrderRepository orders;
    private final PurchasePageConfigRepository purchasePages;

    public ProductAdminService(ProductInfoRepository productInfoRepository, ProductPlanRepository productPlanRepository,
                               AppInfoRepository appInfoRepository, PaymentOrderRepository orders,
                               PurchasePageConfigRepository purchasePages) {
        this.productInfoRepository = productInfoRepository;
        this.productPlanRepository = productPlanRepository;
        this.appInfoRepository = appInfoRepository;
        this.orders = orders;
        this.purchasePages = purchasePages;
    }

    @Transactional(readOnly = true)
    public List<ProductListItem> list(String appId) {
        List<ProductInfo> products = appId == null || appId.trim().isEmpty()
                ? productInfoRepository.findAll(org.springframework.data.domain.Sort.by("sortOrder", "id"))
                : productInfoRepository.findByAppIdOrderBySortOrderAscIdAsc(appId);
        if (products.isEmpty()) return Collections.emptyList();
        Map<String, String> appNames = appInfoRepository.findByAppIdIn(
                products.stream().map(ProductInfo::getAppId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(AppInfo::getAppId, AppInfo::getAppName));
        Map<Long, Long> planCounts = productPlanRepository.countByProductIds(
                products.stream().map(ProductInfo::getId).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(ProductPlanRepository.PlanCount::getProductId,
                        ProductPlanRepository.PlanCount::getPlanCount));
        return products.stream().map(product -> new ProductListItem(product,
                        appNames.get(product.getAppId()), planCounts.getOrDefault(product.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProductDetailResult detail(Long id) {
        ProductInfo product = requireProduct(id);
        List<ProductPlan> plans = productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(id);
        List<Long> orderedPlanIds = orders.findOrderedPlanIds(id);
        boolean locked = !orderedPlanIds.isEmpty();
        return new ProductDetailResult(product, plans, locked, !locked && canTransfer(product, plans), orderedPlanIds);
    }

    @Transactional
    public ProductInfo create(String appId, String productCode, String productName, ProductType productType,
                              Integer subtypeId, String description, String benefitsText, Integer sortOrder,
                              PointBenefits pointBenefits, Integer membershipLevel, String displayGroup,
                              PointValidityUnit pointValidityUnit, Integer pointValidityAmount, Integer purchaseLimit) {
        lockApp(appId);
        if (subtypeId == null) subtypeId = nextSubtype(appId, productType);
        requireAvailableSubtype(appId, productType, subtypeId);
        if (productCode == null || productCode.trim().isEmpty()) {
            productCode = productType.name().toLowerCase(java.util.Locale.ROOT) + "_" + subtypeId;
            if (productInfoRepository.existsByAppIdAndProductCode(appId, productCode))
                productCode += "_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        } else productCode = productCode.trim();
        if (productInfoRepository.existsByAppIdAndProductCode(appId, productCode)) {
            throw new BusinessException(ErrorCode.CONFLICT, "商品编码已存在");
        }
        ProductInfo product = new ProductInfo(appId, productCode, productName.trim(), productType, productType.fulfillment(),
                description, benefitsText, sortOrder);
        product.setSubtypeId(subtypeId);
        applyMembershipLevel(product, membershipLevel);
        applyPointBenefits(product, pointBenefits);
        updateDisplaySettings(product, displayGroup, pointValidityUnit, pointValidityAmount);
        product.setPurchaseLimit(purchaseLimit);
        return productInfoRepository.save(product);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductInfo update(Long id, String appId, String productCode, ProductType productType,
                              String productName, String description, String benefitsText, Integer sortOrder,
                              Integer subtypeId, PointBenefits pointBenefits, Integer membershipLevel, String displayGroup,
                              PointValidityUnit pointValidityUnit, Integer pointValidityAmount,
                              Integer purchaseLimit, boolean purchaseLimitProvided) {
        ProductInfo product = requireLockedProduct(id);
        List<ProductPlan> plans = updateIdentity(product, appId, productCode, productType, subtypeId);
        product.update(productName.trim(), description, benefitsText, sortOrder);
        applyMembershipLevel(product, membershipLevel);
        for (ProductPlan plan : plans)
            plan.setMembershipTerms(product.getMembershipType(), product.getMembershipLevel(), plan.getDurationMonths());
        applyPointBenefits(product, pointBenefits);
        updateDisplaySettings(product, displayGroup, pointValidityUnit, pointValidityAmount);
        if (purchaseLimitProvided) product.setPurchaseLimit(purchaseLimit);
        return productInfoRepository.save(product);
    }

    private List<ProductPlan> updateIdentity(ProductInfo product, String requestedApp, String requestedCode,
                                ProductType requestedType, Integer requestedSubtype) {
        String previousApp = product.getAppId();
        String previousCode = product.getProductCode();
        String appId = requestedApp == null ? previousApp : requestedApp;
        String code = requestedCode == null ? previousCode : requestedCode.trim();
        if (code.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "商品编码不能为空");
        ProductType type = requestedType == null ? product.getProductType() : requestedType;
        boolean moving = !appId.equals(previousApp);
        boolean changingCode = !code.equals(previousCode);
        boolean changingType = type != product.getProductType();
        boolean changingSubtype = requestedSubtype != null && !Objects.equals(requestedSubtype, product.getSubtypeId());
        if (!moving && !changingCode && !changingType && !changingSubtype) return Collections.emptyList();
        if (orders.existsByShopProductId(product.getId()))
            throw new BusinessException(ErrorCode.CONFLICT, "已有订单，商品编码、类型、子类型与所属 APP 已锁定");

        lockApp(appId);
        List<ProductPlan> plans = productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(product.getId());
        if (moving && !canTransfer(product, plans))
            throw new BusinessException(ErrorCode.CONFLICT, "购买页或旧套餐仍引用此商品，请先解除关联或复制商品");
        if (changingType) validateTypeChange(type, plans);

        Integer subtypeId = requestedSubtype == null ? product.getSubtypeId() : requestedSubtype;
        if (moving || changingType || changingSubtype) {
            if (requestedSubtype == null && (subtypeId == null ||
                    productInfoRepository.existsByAppIdAndProductTypeAndSubtypeId(appId, type, subtypeId)))
                subtypeId = nextSubtype(appId, type);
            requireAvailableSubtype(appId, type, subtypeId);
        }
        if ((moving || changingCode) && productInfoRepository.existsByAppIdAndProductCode(appId, code)) {
            if (changingCode && (moving || !code.equalsIgnoreCase(previousCode)))
                throw new BusinessException(ErrorCode.CONFLICT, "目标 APP 下已存在该商品编码");
            if (moving) {
                String base = type.name().toLowerCase(java.util.Locale.ROOT) + "_" + subtypeId;
                code = base;
                for (int suffix = 1; productInfoRepository.existsByAppIdAndProductCode(appId, code); suffix++)
                    code = base + "_" + suffix;
            }
        }
        product.configureIdentity(appId, code, type, subtypeId);
        if (!moving && changingCode) purchasePages.renameDefaultProduct(appId, previousCode, code);
        if (moving) for (ProductPlan plan : plans) plan.moveToApp(appId);
        return moving || changingType || changingSubtype ? plans : Collections.emptyList();
    }

    private boolean canTransfer(ProductInfo product, List<ProductPlan> plans) {
        return plans.stream().noneMatch(plan -> plan.getLegacyPackageId() != null)
                && !purchasePages.existsByAppIdAndDefaultProductCode(product.getAppId(), product.getProductCode());
    }

    private void validateTypeChange(ProductType type, List<ProductPlan> plans) {
        for (ProductPlan plan : plans) {
            if (plan.getLegacyPackageId() != null)
                throw new BusinessException(ErrorCode.CONFLICT, "方案已关联旧套餐，不能直接更换商品类型");
            try {
                validatePlan(type, plan.getDurationDays(), plan.getCreditAmount(), plan.getDurationMonths(), null);
                validatePointValidity(type, plan.getPointValidityUnit(), plan.getPointValidityAmount(), true);
                if ((type != ProductType.AI_CREDITS && plan.getCreditAmount() != null)
                        || (!type.isMembership() && (plan.getDurationMonths() != null || plan.getDurationDays() != null)))
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "方案权益与新类型不兼容");
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCode.CONFLICT, "方案「" + plan.getPlanName() + "」与新类型不兼容：" + ex.getMessage());
            }
        }
    }
    private int nextSubtype(String appId, ProductType type) {
        Integer last = productInfoRepository.maxSubtypeId(appId, type);
        if (Integer.valueOf(Integer.MAX_VALUE).equals(last))
            throw new BusinessException(ErrorCode.CONFLICT, "请填写可用的子类型 ID");
        return last == null ? 0 : last + 1;
    }

    private void updateDisplaySettings(ProductInfo product, String group, PointValidityUnit unit, Integer amount) {
        if (group != null) product.setDisplayGroup(group.trim().isEmpty() ? null : group.trim());
        validatePointValidity(product.getProductType(), unit, amount, false);
        if (unit != null) product.setPointValidity(unit, amount);
    }

    private void validatePointValidity(ProductType type, PointValidityUnit unit, Integer amount, boolean plan) {
        if (unit == null && amount == null) return;
        if (type != ProductType.AI_CREDITS || !PointValidity.valid(unit, amount, plan)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "点数有效期配置无效");
        }
    }

    private void applyPointBenefits(ProductInfo product, PointBenefits benefits) {
        if (benefits == null) return;
        if (!product.getProductType().isMembership() || benefits.welcome != null || benefits.term("welcome") != null)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅会员商品可设置定期领取点数");
        product.setPointBenefits(benefits);
    }

    private void applyMembershipLevel(ProductInfo product, Integer level) {
        if (level == null) return;
        if (!product.getProductType().isMembership() || level < 1 || level > 100)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅会员商品可设置 1 至 100 的等级");
        product.setMembershipLevel(level);
    }

    private void lockApp(String appId) {
        appInfoRepository.lockByAppId(appId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在"));
    }

    private void requireAvailableSubtype(String appId, ProductType type, Integer subtypeId) {
        if (productInfoRepository.existsByAppIdAndProductTypeAndSubtypeId(appId, type, subtypeId))
            throw new BusinessException(ErrorCode.CONFLICT, "同一 APP 下已存在相同商品类型和子类型 ID");
    }

    @Transactional
    public ProductInfo changeStatus(Long id, ProductStatus status) {
        ProductInfo product = requireLockedProduct(id);
        product.changeStatus(status);
        return product;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductPlan changePlanStatus(Long id, ProductPlanStatus status) {
        lockPlanProduct(id);
        ProductPlan plan = requireLockedPlan(id);
        plan.changeStatus(status);
        return plan;
    }

    @Transactional
    public void deleteProduct(Long id) {
        ProductInfo product = requireLockedProduct(id);
        if (orders.existsByShopProductId(id))
            throw new BusinessException(ErrorCode.CONFLICT, "商品已有订单，可禁用商品");
        if (productPlanRepository.existsByProductId(id)) {
            throw new BusinessException(ErrorCode.CONFLICT, "请先删除该商品下的所有方案");
        }
        productInfoRepository.delete(product);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deletePlan(Long id) {
        ProductInfo product = lockPlanProduct(id);
        ProductPlan plan = requireLockedPlan(id);
        productPlanRepository.delete(plan);
        refreshAutomaticPrices(product, productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(product.getId()));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductPlan createPlan(Long productId, String planCode, String planName, Integer priceCents,
                                  Integer originalPriceCents, Integer durationDays, Integer creditAmount,
                                  String badgeText, String benefitsText, Integer sortOrder, Long legacyPackageId,
                                  String type, Integer level, Integer months, Boolean autoPrice, Boolean autoOriginalPrice,
                                  PointValidityUnit pointValidityUnit, Integer pointValidityAmount, Integer purchaseLimit) {
        ProductInfo product = requireLockedProduct(productId);
        if (productPlanRepository.existsByProductIdAndPlanCode(productId, planCode)) {
            throw new BusinessException(ErrorCode.CONFLICT, "方案编码已存在");
        }
        months = Integer.valueOf(0).equals(months) ? null : months;
        validatePlan(product.getProductType(), durationDays, creditAmount, months, legacyPackageId);
        requireProductMembershipTerms(product, type, level);
        ProductPlan plan = new ProductPlan(productId, product.getAppId(), planCode, planName,
                priceCents, originalPriceCents, durationDays, creditAmount, badgeText, benefitsText, sortOrder, legacyPackageId);
        plan.setMembershipTerms(product.getMembershipType(), product.getMembershipLevel(), months);
        validatePointValidity(product.getProductType(), pointValidityUnit, pointValidityAmount, true);
        plan.setPointValidity(pointValidityUnit, pointValidityAmount);
        plan.setPurchaseLimit(purchaseLimit);
        return savePlanPrices(product, plan, autoPrice, autoOriginalPrice);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ProductPlan updatePlan(Long planId, String planCode, String planName, Integer priceCents, Integer originalPriceCents,
                                  Integer durationDays, Integer creditAmount, String badgeText, String benefitsText, Integer sortOrder,
                                  String type, Integer level, Integer months, Boolean autoPrice, Boolean autoOriginalPrice,
                                  PointValidityUnit pointValidityUnit, Integer pointValidityAmount,
                                  Integer purchaseLimit, boolean purchaseLimitProvided) {
        ProductInfo product = lockPlanProduct(planId);
        ProductPlan plan = requireLockedPlan(planId);
        if (planCode != null) {
            String code = planCode.trim();
            if (code.isEmpty()) throw new BusinessException(ErrorCode.BAD_REQUEST, "方案编码不能为空");
            String previous = plan.getPlanCode();
            if (!code.equals(previous)) {
                if (orders.existsByShopPlanIdOrCatalogPlanId(planId, planId))
                    throw new BusinessException(ErrorCode.CONFLICT, "该方案已有订单，方案编码已锁定");
                if (!code.equalsIgnoreCase(previous) && productPlanRepository.existsByProductIdAndPlanCode(product.getId(), code))
                    throw new BusinessException(ErrorCode.CONFLICT, "方案编码已存在");
                plan.setPlanCode(code);
                purchasePages.renameDefaultPlan(product.getAppId(), product.getProductCode(), previous, code);
            }
        }
        months = Integer.valueOf(0).equals(months) ? null : months;
        validatePlan(product.getProductType(), durationDays, creditAmount, months, plan.getLegacyPackageId());
        requireProductMembershipTerms(product, type, level);
        plan.update(planName, priceCents, originalPriceCents, durationDays, creditAmount, badgeText, benefitsText, sortOrder);
        plan.setMembershipTerms(product.getMembershipType(), product.getMembershipLevel(), months);
        validatePointValidity(product.getProductType(), pointValidityUnit, pointValidityAmount, true);
        if (pointValidityUnit != null) plan.setPointValidity(pointValidityUnit, pointValidityAmount);
        if (purchaseLimitProvided) plan.setPurchaseLimit(purchaseLimit);
        return savePlanPrices(product, plan, autoPrice, autoOriginalPrice);
    }

    private ProductPlan savePlanPrices(ProductInfo product, ProductPlan plan, Boolean autoPrice, Boolean autoOriginalPrice) {
        productPlanRepository.save(plan);
        List<ProductPlan> plans = productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(product.getId());
        boolean canScale = scaledPlan(product, plan) && monthlyBase(plans) != null;
        if (!canScale && (Boolean.TRUE.equals(autoPrice) || Boolean.TRUE.equals(autoOriginalPrice))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "只有存在 1 月方案时，多月会员方案才可自动定价");
        }
        plan.setAutomaticPrices(canScale && (autoPrice == null ? plan.isAutoPrice() : autoPrice),
                canScale && (autoOriginalPrice == null ? plan.isAutoOriginalPrice() : autoOriginalPrice));
        refreshAutomaticPrices(product, plans);
        return plan;
    }

    @Transactional
    public void refreshImportedPlanPrices(Long productId) {
        ProductInfo product = requireLockedProduct(productId);
        refreshAutomaticPrices(product, productPlanRepository.findByProductIdOrderBySortOrderAscCreatedAtAscIdAsc(productId));
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void lockProductForPlanImport(Long productId) {
        requireLockedProduct(productId);
    }

    private void refreshAutomaticPrices(ProductInfo product, List<ProductPlan> plans) {
        ProductPlan base = monthlyBase(plans);
        for (ProductPlan plan : plans) {
            if (!plan.isAutoPrice() && !plan.isAutoOriginalPrice()) continue;
            if (base == null || !scaledPlan(product, plan)) {
                plan.setAutomaticPrices(false, false);
                continue;
            }
            int months = plan.getDurationMonths();
            plan.applyAutomaticPrices(plan.isAutoPrice() ? scaledPrice(base.getPriceCents(), months) : null,
                    plan.isAutoOriginalPrice() ? scaledPrice(base.getOriginalPriceCents(), months) : null);
        }
    }

    private ProductPlan monthlyBase(List<ProductPlan> plans) {
        return plans.stream().filter(plan -> Integer.valueOf(1).equals(plan.getDurationMonths()))
                .min(Comparator.comparing(ProductPlan::getCreatedAt).thenComparing(ProductPlan::getId)).orElse(null);
    }

    private boolean scaledPlan(ProductInfo product, ProductPlan plan) {
        return product.getProductType() == ProductType.VIP && plan.getDurationMonths() != null && plan.getDurationMonths() > 1;
    }

    private Integer scaledPrice(Integer price, int months) {
        if (price == null) return null;
        long total = (long) price * months;
        if (total < 0 || total > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "自动定价金额超出允许范围");
        }
        return (int) total;
    }

    private void validatePlan(ProductType type, Integer durationDays, Integer creditAmount, Integer months, Long legacyPackageId) {
        if (durationDays != null && durationDays < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "有效期天数不能小于 0");
        }
        if (type == ProductType.VIP && months == null && (durationDays == null || durationDays <= 0)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "会员方案需要设置有效期");
        }
        if (type == ProductType.AI_CREDITS && (creditAmount == null || creditAmount <= 0)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 算力方案必须配置 creditAmount");
        }
        if (type == ProductType.PERMANENT_ACCESS && (durationDays != null || months != null || legacyPackageId != null))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "永久授权无需设置时长或关联旧套餐");
    }

    private void requireProductMembershipTerms(ProductInfo product, String type, Integer level) {
        if (!product.getProductType().isMembership()) return;
        if ((type != null && !type.equalsIgnoreCase(product.getMembershipType()))
                || (level != null && !level.equals(product.getMembershipLevel()))) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "会员类型和等级由商品决定，请在商品中修改等级");
        }
    }

    private ProductInfo requireProduct(Long id) {
        return productInfoRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
    }

    private ProductInfo requireLockedProduct(Long id) {
        return productInfoRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "商品不存在"));
    }

    private ProductPlan requireLockedPlan(Long id) {
        return productPlanRepository.lockById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "方案不存在"));
    }

    private ProductInfo lockPlanProduct(Long planId) {
        return requireLockedProduct(productPlanRepository.findProductId(planId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "方案不存在")));
    }

    public static class ProductListItem {
        @JsonUnwrapped public final ProductInfo product;
        public final String appName;
        public final long planCount;

        ProductListItem(ProductInfo product, String appName, long planCount) {
            this.product = product;
            this.appName = appName;
            this.planCount = planCount;
        }
    }

    public static class ProductDetailResult {
        private final ProductInfo product;
        private final List<ProductPlan> plans;
        private final boolean identityLocked;
        private final boolean appTransferAllowed;
        private final List<Long> orderedPlanIds;

        public ProductDetailResult(ProductInfo product, List<ProductPlan> plans, boolean identityLocked,
                                   boolean appTransferAllowed, List<Long> orderedPlanIds) {
            this.product = product;
            this.plans = plans;
            this.identityLocked = identityLocked;
            this.appTransferAllowed = appTransferAllowed;
            this.orderedPlanIds = orderedPlanIds;
        }

        public ProductInfo getProduct() { return product; }
        public List<ProductPlan> getPlans() { return plans; }
        public boolean isSubtypeLocked() { return identityLocked; }
        public boolean isIdentityLocked() { return identityLocked; }
        public boolean isAppTransferAllowed() { return appTransferAllowed; }
        public List<Long> getOrderedPlanIds() { return orderedPlanIds; }
    }
}
