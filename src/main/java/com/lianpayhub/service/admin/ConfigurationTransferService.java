package com.lianpayhub.service.admin;

import com.lianpayhub.service.website.WebsiteContentRevision;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.domain.ai.*;
import com.lianpayhub.domain.notification.NotificationChannelConfig;
import com.lianpayhub.domain.payment.PaymentChannelConfig;
import com.lianpayhub.domain.platform.AppPlatformPolicy;
import com.lianpayhub.domain.product.*;
import com.lianpayhub.domain.packageinfo.PackageInfo;
import com.lianpayhub.domain.purchase.PurchasePageConfig;
import com.lianpayhub.domain.search.SearchPlatformConfig;
import com.lianpayhub.domain.website.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.*;
import jakarta.persistence.Column;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import com.lianpayhub.config.DefaultAdminProperties;
import com.lianpayhub.service.product.ProductAdminService;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConfigurationTransferService {
    private static final String FORMAT = "lianpayhub-configuration";
    // Order matters: referenced records must be matched before their dependants.
    private static final List<Section> SECTIONS = Arrays.asList(
            new Section("apps", AppInfo.class, "appId"),
            new Section("aiProviders", AiProviderConfig.class, "providerCode"),
            new Section("searchPlatforms", SearchPlatformConfig.class, "providerCode"),
            new Section("notificationChannels", NotificationChannelConfig.class, "channelType", "providerCode"),
            new Section("paymentChannels", PaymentChannelConfig.class, "appId", "payChannel"),
            new Section("platformPolicies", AppPlatformPolicy.class, "appId", "category"),
            new Section("appAiSettings", AppAiProviderSetting.class, "appId", "providerCode"),
            new Section("packages", PackageInfo.class, "appId", "packageType", "packageName"),
            new Section("products", ProductInfo.class, "appId", "productCode"),
            new Section("pointBenefitDefaults", PointBenefitDefaults.class),
            new Section("plans", ProductPlan.class, "productId", "planCode"),
            new Section("purchasePages", PurchasePageConfig.class, "pageSlug"),
            new Section("websiteMedia", WebsiteMedia.class, "storageKey"),
            new Section("websiteProducts", WebsiteProduct.class, "slug"),
            new Section("websiteArticles", WebsiteArticle.class, "slug"),
            new Section("websitePages", WebsitePage.class, "slug"),
            new Section("websiteSettings", WebsiteSiteSettings.class));

    private final EntityManager em;
    private final ObjectMapper mapper;
    private final DefaultAdminProperties adminProperties;
    private final WebsiteContentRevision websiteRevision;
    private final ProductAdminService productAdmin;
    private final Validator validator;

    public ConfigurationTransferService(EntityManager em, ObjectMapper mapper, DefaultAdminProperties adminProperties,
                                        WebsiteContentRevision websiteRevision, ProductAdminService productAdmin,
                                        Validator validator) {
        this.em = em;
        this.mapper = mapper;
        this.adminProperties = adminProperties;
        this.websiteRevision = websiteRevision;
        this.productAdmin = productAdmin;
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public ObjectNode exportConfiguration() {
        if (!adminProperties.isExportEnabled()) throw new BusinessException(ErrorCode.FORBIDDEN, "后台导出功能已关闭");
        ObjectNode root = mapper.createObjectNode();
        root.put("format", FORMAT);
        root.put("version", 1);
        root.put("exportedAt", LocalDateTime.now().toString());
        ObjectNode data = root.putObject("sections");
        for (Section section : SECTIONS) {
            ArrayNode rows = data.putArray(section.name);
            for (Object entity : entities(section)) rows.add(encode(section, entity));
        }
        return root;
    }

    @Transactional
    public ObjectNode importConfiguration(JsonNode root, String strategy, boolean preview) {
        if (!"KEEP_LOCAL".equals(strategy) && !"OVERWRITE".equals(strategy)) fail("Invalid conflict strategy");
        if (root == null || !FORMAT.equals(root.path("format").asText())
                || !root.path("version").isIntegralNumber() || !root.path("version").canConvertToInt() || root.path("version").intValue() != 1
                || !root.path("sections").isObject()) fail("Invalid configuration format or version");
        JsonNode data = root.path("sections");
        Set<String> allowed = new HashSet<>();
        for (Section section : SECTIONS) allowed.add(section.name);
        data.fieldNames().forEachRemaining(name -> { if (!allowed.contains(name)) fail("Unknown section: " + name); });
        if (!preview && (data.has("websiteProducts") || data.has("websiteArticles")
                || data.has("websitePages") || data.has("websiteSettings"))) {
            websiteRevision.beginChange();
        }
        ObjectNode result = mapper.createObjectNode();
        result.put("preview", preview);
        result.put("strategy", strategy);
        ArrayNode reports = result.putArray("sections");
        Map<String, Map<Long, Long>> ids = new HashMap<>();
        Map<Long, JsonNode> legacyMembershipPlans = legacyMembershipPlans(data.path("plans"));
        Set<Long> productsWithPlanChanges = new TreeSet<>();
        Set<String> apps = new HashSet<>();
        Map<String, Map<Long, String>> referenceApps = new HashMap<>();
        for (Object app : entities(SECTIONS.get(0))) apps.add(((AppInfo) app).getAppId());
        long temporaryId = -1;
        for (Section section : SECTIONS) {
            JsonNode rows = data.get(section.name);
            if (rows == null) continue;
            if (!rows.isArray() || rows.size() > 10000) fail("Invalid section: " + section.name);
            Map<String, ObjectNode> local = new HashMap<>();
            for (Object entity : entities(section)) {
                ObjectNode row = encode(section, entity);
                if (local.put(key(section, row), row) != null) fail("Ambiguous local records: " + section.name);
            }
            Map<Long, Long> sectionIds = new HashMap<>();
            ids.put(section.name, sectionIds);
            Map<Long, String> sectionApps = new HashMap<>();
            referenceApps.put(section.name, sectionApps);
            Set<String> seen = new HashSet<>();
            ObjectNode report = reports.addObject();
            report.put("section", section.name);
            int added = 0, identical = 0, conflicts = 0, updated = 0;
            ArrayNode conflictKeys = report.putArray("conflictKeys");
            ObjectNode conflictFields = report.putObject("conflictFields");
            for (JsonNode source : rows) {
                ObjectNode row = validate(section, source);
                Long sourceId = row.path("id").longValue();
                if (sectionIds.containsKey(sourceId)) fail("Duplicate source ID: " + section.name);
                if (section.name.equals("plans")) {
                    checkReferenceApp(row, "productId", referenceApps.get("products"));
                    if (row.hasNonNull("legacyPackageId")) checkReferenceApp(row, "legacyPackageId", referenceApps.get("packages"));
                    remap(row, "productId", ids.get("products"), false);
                    remap(row, "legacyPackageId", ids.get("packages"), true);
                }
                if (section.name.equals("websiteProducts")) {
                    remapMedia(row, "mediaJson", ids.get("websiteMedia"));
                    remapMedia(row, "downloadJson", ids.get("websiteMedia"));
                }
                if (section.name.equals("apps")) apps.add(row.path("appId").asText());
                if (row.hasNonNull("appId") && !apps.contains(row.path("appId").asText())) fail("Unknown appId in " + section.name);
                String key = key(section, row);
                if (!seen.add(key)) fail("Duplicate business key in file: " + section.name + " " + key);
                ObjectNode existing = local.get(key);
                if (existing != null) {
                    for (Field field : section.type.getDeclaredFields()) {
                        if ((pointBenefitField(section, field) && !row.has(field.getName()))
                                || (isProductMembershipTerm(section, field) && !row.has(field.getName()))
                                || (isAutomaticPlanPrice(section, field) && !row.has(field.getName()))
                                || (isProductDisplaySetting(section, field) && !row.has(field.getName()))
                                || (isProductSubtype(section, field) && !row.hasNonNull(field.getName())))
                            row.set(field.getName(), existing.get(field.getName()));
                    }
                } else if (section.type == ProductInfo.class) {
                    applyLegacyMembershipTerms(row, legacyMembershipPlans.get(sourceId));
                }
                long targetId;
                boolean write;
                if (existing == null) {
                    added++;
                    targetId = section.keys.length == 0 ? 1 : temporaryId--;
                    write = true;
                } else {
                    targetId = existing.path("id").longValue();
                    if (content(row).equals(content(existing))) {
                        identical++;
                        write = false;
                    } else {
                        conflicts++;
                        conflictKeys.add(key);
                        ArrayNode changed = conflictFields.putArray(key);
                        row.fieldNames().forEachRemaining(field -> {
                            if (!field.equals("id") && !Objects.equals(row.get(field), existing.get(field))) changed.add(field);
                        });
                        write = "OVERWRITE".equals(strategy);
                        if (write) updated++;
                    }
                }
                if (write && !preview) {
                    if (section.type == ProductPlan.class && productsWithPlanChanges.add(row.path("productId").longValue())) {
                        productAdmin.lockProductForPlanImport(row.path("productId").longValue());
                    }
                    Object entity = existing == null ? instantiate(section.type) : em.find(section.type, targetId);
                    fill(section, entity, row);
                    if (existing == null) {
                        if (entity instanceof ProductInfo && ((ProductInfo) entity).getSubtypeId() == null) {
                            assignImportedSubtype((ProductInfo) entity);
                            row.put("subtypeId", ((ProductInfo) entity).getSubtypeId());
                        }
                        if (section.keys.length == 0) setId(section, entity, 1L);
                        em.persist(entity);
                    }
                    em.flush();
                    targetId = encode(section, entity).path("id").longValue();
                }
                sectionIds.put(sourceId, targetId);
                sectionApps.put(sourceId, row.path("appId").asText());
                row.put("id", targetId);
                if (existing == null || write) local.put(key, row);
            }
            report.put("added", added);
            report.put("identical", identical);
            report.put("conflicts", conflicts);
            report.put("updated", updated);
            report.put("keptLocal", conflicts - updated);
        }
        productsWithPlanChanges.forEach(productAdmin::refreshImportedPlanPrices);
        return result;
    }

    private List<?> entities(Section section) {
        return em.createQuery("select e from " + section.type.getSimpleName() + " e order by e.id").getResultList();
    }

    private ObjectNode encode(Section section, Object entity) {
        ObjectNode row = mapper.createObjectNode();
        try {
            for (Field field : section.type.getDeclaredFields()) {
                if (!field.getName().equals("id") && field.getAnnotation(Column.class) == null
                        && !pointBenefitField(section, field)) continue;
                field.setAccessible(true);
                row.set(field.getName(), mapper.valueToTree(field.get(entity)));
            }
        } catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
        return row;
    }

    private ObjectNode validate(Section section, JsonNode source) {
        if (!source.isObject() || !source.path("id").isIntegralNumber()
                || !source.path("id").canConvertToLong() || source.path("id").longValue() < 1) fail("Invalid record ID: " + section.name);
        ObjectNode row = (ObjectNode) source.deepCopy();
        Set<String> fields = new HashSet<>();
        fields.add("id");
        for (Field field : section.type.getDeclaredFields()) {
            Column column = field.getAnnotation(Column.class);
            String name = field.getName();
            if (pointBenefitField(section, field)) {
                fields.add(name);
                if (field.getType() == PointBenefits.Terms.class) {
                    validatePointTerms(row.get(name), false);
                } else {
                    validatePointBenefit(row.get(name), field.getType() == PointBenefits.class);
                }
                continue;
            }
            if (column == null) continue;
            fields.add(name);
            JsonNode value = row.get(name);
            if ((isProductSubtype(section, field) || isProductMembershipTerm(section, field)
                    || isAutomaticPlanPrice(section, field) || isProductDisplaySetting(section, field)) && value == null) continue;
            if (value == null || (value.isNull() && (!column.nullable() || field.getType().isPrimitive()))) fail("Missing field: " + section.name + "." + name);
            if (value.isNull()) continue;
            if ("purchaseLimit".equals(name) && (!value.isIntegralNumber() || value.asInt() <= 0))
                fail("Invalid purchase limit");
            if (isProductMembershipTerm(section, field) && "membershipLevel".equals(name)
                    && (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < 1 || value.intValue() > 100))
                fail("Invalid membershipLevel");
            if (isProductMembershipTerm(section, field) && "membershipType".equals(name)
                    && (!value.isTextual() || !value.textValue().matches("[a-zA-Z0-9_-]{1,64}")))
                fail("Invalid membershipType");
            Class<?> type = field.getType();
            if (type == String.class) {
                if (!value.isTextual()) fail("Invalid string: " + name);
                if (!column.nullable() && value.asText().trim().isEmpty()) fail("Empty field: " + name);
                String columnType = column.columnDefinition();
                if (!field.isAnnotationPresent(jakarta.persistence.Lob.class)
                        && !"TEXT".equalsIgnoreCase(columnType) && !"MEDIUMTEXT".equalsIgnoreCase(columnType)
                        && value.asText().length() > column.length()) fail("Field too long: " + name);
            } else if (type == boolean.class || type == Boolean.class) {
                if (!value.isBoolean()) fail("Invalid boolean: " + name);
            } else if (type == Long.class || type == Integer.class) {
                if (!value.isIntegralNumber() || !value.canConvertToLong()
                        || (type == Integer.class && !value.canConvertToInt())) fail("Invalid number: " + name);
                if (value.longValue() < 0 && !"sortOrder".equals(name)) fail("Negative number: " + name);
            } else if (type.isEnum() || type == LocalDateTime.class) {
                if (!value.isTextual()) fail("Invalid value: " + name);
            }
            try { row.set(name, mapper.valueToTree(mapper.convertValue(value, type))); }
            catch (IllegalArgumentException ex) { fail("Invalid value: " + section.name + "." + name); }
        }
        row.fieldNames().forEachRemaining(name -> { if (!fields.contains(name)) fail("Unknown field: " + section.name + "." + name); });
        if (section.type == ProductInfo.class || section.type == ProductPlan.class) {
            PointValidityUnit unit = row.hasNonNull("pointValidityUnit")
                    ? PointValidityUnit.valueOf(row.get("pointValidityUnit").asText()) : null;
            Integer amount = row.hasNonNull("pointValidityAmount") ? row.get("pointValidityAmount").intValue() : null;
            if (!PointValidity.valid(unit, amount, section.type == ProductPlan.class)
                    || (unit != null && section.type == ProductInfo.class
                    && !"AI_CREDITS".equals(row.path("productType").asText()))) fail("Invalid point validity");
        }
        if (section.keys.length == 0 && row.path("id").longValue() != 1) fail("Invalid singleton record ID");
        return row;
    }

    private void fill(Section section, Object entity, ObjectNode row) {
        try {
            for (Field field : section.type.getDeclaredFields()) {
                if (!row.has(field.getName()) || (field.getAnnotation(Column.class) == null
                        && !pointBenefitField(section, field))) continue;
                field.setAccessible(true);
                field.set(entity, mapper.convertValue(row.get(field.getName()), field.getType()));
            }
        } catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
    }

    private void setId(Section section, Object entity, Long id) {
        try {
            Field field = section.type.getDeclaredField("id");
            field.setAccessible(true);
            if (field.getType() == Integer.class) field.set(entity, Math.toIntExact(id));
            else field.set(entity, id);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private boolean pointBenefitField(Section section, Field field) {
        return field.getType() == PointBenefits.class || field.getType() == PointBenefits.Terms.class || (section.type == ProductInfo.class
                && Arrays.asList("pointDaily", "pointWeekly", "pointMonthly").contains(field.getName()));
    }

    private boolean isProductSubtype(Section section, Field field) {
        return section.type == ProductInfo.class && "subtypeId".equals(field.getName());
    }

    private boolean isProductMembershipTerm(Section section, Field field) {
        return section.type == ProductInfo.class
                && ("membershipType".equals(field.getName()) || "membershipLevel".equals(field.getName()));
    }

    private boolean isAutomaticPlanPrice(Section section, Field field) {
        return section.type == ProductPlan.class
                && ("autoPrice".equals(field.getName()) || "autoOriginalPrice".equals(field.getName()));
    }

    private boolean isProductDisplaySetting(Section section, Field field) {
        String name = field.getName();
        return (section.type == ProductInfo.class && "displayGroup".equals(name))
                || ((section.type == ProductInfo.class || section.type == ProductPlan.class)
                && ("pointValidityUnit".equals(name) || "pointValidityAmount".equals(name) || "purchaseLimit".equals(name)));
    }

    private Map<Long, JsonNode> legacyMembershipPlans(JsonNode plans) {
        Map<Long, JsonNode> selected = new HashMap<>();
        if (!plans.isArray() || plans.size() > 10000) return selected;
        Comparator<JsonNode> order = Comparator.comparing((JsonNode plan) -> !"ENABLED".equals(plan.path("status").asText()))
                .thenComparingLong(plan -> plan.path("id").asLong());
        for (JsonNode plan : plans) {
            selected.merge(plan.path("productId").asLong(), plan,
                    (left, right) -> order.compare(left, right) <= 0 ? left : right);
        }
        return selected;
    }

    private void applyLegacyMembershipTerms(ObjectNode product, JsonNode plan) {
        if (plan == null) return;
        String type = product.path("productType").asText();
        if (!"VIP".equals(type) && !"PERMANENT_ACCESS".equals(type)) return;
        if (!product.has("membershipType") && "VIP".equals(type)) {
            String code = plan.path("membershipType").asText("");
            if (code.matches("[a-zA-Z0-9_-]{1,64}")) product.put("membershipType", code);
        }
        if (!product.has("membershipLevel")) {
            JsonNode level = plan.path("membershipLevel");
            if (level.isIntegralNumber() && level.canConvertToInt() && level.intValue() >= 1 && level.intValue() <= 100)
                product.put("membershipLevel", level.intValue());
        }
    }

    private void assignImportedSubtype(ProductInfo product) {
        Integer last = em.createQuery("select max(p.subtypeId) from ProductInfo p where p.appId=:app and p.productType=:type",
                        Integer.class)
                .setParameter("app", product.getAppId()).setParameter("type", product.getProductType()).getSingleResult();
        if (Integer.valueOf(Integer.MAX_VALUE).equals(last)) fail("No available product subtype ID");
        product.setSubtypeId(last == null ? 0 : last + 1);
    }

    private void validatePointBenefit(JsonNode value, boolean group) {
        if (value == null || value.isNull()) return;
        if (group) {
            if (!value.isObject()) fail("Invalid point benefits");
            value.fields().forEachRemaining(field -> {
                if ("terms".equals(field.getKey())) {
                    validatePointTerms(field.getValue(), true);
                    return;
                }
                if (!Arrays.asList("welcome", "daily", "weekly", "monthly").contains(field.getKey()))
                    fail("Unknown point benefit: " + field.getKey());
                validatePointBenefit(field.getValue(), false);
            });
        } else {
            if (!value.isNumber()) fail("Invalid point amount");
            java.math.BigDecimal amount = value.decimalValue().stripTrailingZeros();
            if (amount.signum() < 0 || amount.scale() > 6 || (long) amount.precision() - amount.scale() > 12)
                fail("Invalid point amount");
        }
    }

    private void validatePointTerms(JsonNode value, boolean allowWelcome) {
        if (value == null || value.isNull()) return;
        if (!value.isObject()) fail("Invalid point benefit terms");
        try {
            PointBenefits.Terms terms = mapper.treeToValue(value, PointBenefits.Terms.class);
            if (!validator.validate(terms).isEmpty() || (!allowWelcome && terms.welcome != null))
                fail("Invalid point benefit terms");
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            fail("Invalid point benefit terms");
        }
    }

    private Object instantiate(Class<?> type) {
        try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    private ObjectNode content(ObjectNode row) {
        ObjectNode value = row.deepCopy();
        value.remove("id");
        return value;
    }

    private String key(Section section, ObjectNode row) {
        ArrayNode key = mapper.createArrayNode();
        for (String field : section.keys) {
            JsonNode value = row.get(field);
            if (value == null || value.isNull() || value.asText().trim().isEmpty()) fail("Missing business key: " + section.name);
            key.add(value);
        }
        return key.toString();
    }

    private void remap(ObjectNode row, String field, Map<Long, Long> ids, boolean nullable) {
        if (nullable && row.path(field).isNull()) return;
        Long target = ids == null ? null : ids.get(row.path(field).longValue());
        if (target == null) fail("Missing referenced record: " + field);
        row.put(field, target);
    }

    private void checkReferenceApp(ObjectNode row, String field, Map<Long, String> apps) {
        String app = apps == null ? null : apps.get(row.path(field).longValue());
        if (app == null || !app.equals(row.path("appId").asText())) fail("Invalid app for reference: " + field);
    }

    private void remapMedia(ObjectNode row, String field, Map<Long, Long> ids) {
        if (!row.hasNonNull(field) || row.path(field).asText().trim().isEmpty()) return;
        try {
            JsonNode assets = mapper.readTree(row.path(field).asText());
            if (!assets.isArray()) fail("Invalid media list: " + field);
            boolean changed = false;
            for (JsonNode asset : assets) {
                if (!asset.isObject()) fail("Invalid media record: " + field);
                if (!asset.hasNonNull("id")) continue;
                if (!asset.path("id").isIntegralNumber() || !asset.path("id").canConvertToLong()) fail("Invalid media ID: " + field);
                long source = asset.path("id").longValue();
                Long target = ids == null ? null : ids.get(source);
                if (target == null) fail("Missing referenced media: " + field);
                if (source != target) { ((ObjectNode) asset).put("id", target); changed = true; }
            }
            if (changed) row.put(field, mapper.writeValueAsString(assets));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) { fail("Invalid media JSON: " + field); }
    }

    private static void fail(String message) { throw new BusinessException(ErrorCode.BAD_REQUEST, message); }

    private static class Section {
        final String name;
        final Class<?> type;
        final String[] keys;
        Section(String name, Class<?> type, String... keys) { this.name = name; this.type = type; this.keys = keys; }
    }
}
