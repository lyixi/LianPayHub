package com.lianpayhub.service.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import com.lianpayhub.domain.app.AppInfo;
import com.lianpayhub.repository.AppInfoRepository;
import java.util.Collections;
import java.util.Map;
import java.util.StringJoiner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiUsageFeatures {
    private final AppInfoRepository apps;
    private final ObjectMapper mapper;

    public AiUsageFeatures(AppInfoRepository apps, ObjectMapper mapper) {
        this.apps = apps;
        this.mapper = mapper;
    }

    public static String validate(String path) {
        if (path == null) return null;
        if (path.length() > 191 || !path.matches("[A-Za-z0-9_.-]{1,64}(/[A-Za-z0-9_.-]{1,64}){0,7}"))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "feature 必须是由斜线分隔的功能标识，最多 8 级和 191 字符");
        return path;
    }

    public Map<String, String> get(String appId) {
        return read(apps.findByAppId(appId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在")));
    }

    @Transactional
    public Map<String, String> save(String appId, Map<String, String> labels) {
        if (labels == null || labels.size() > 100)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "最多配置 100 个功能名称");
        labels.forEach((key, value) -> {
            validate(key);
            if (value == null || value.trim().isEmpty() || value.length() > 100)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "功能名称须为 1 到 100 字符");
        });
        AppInfo app = apps.findByAppId(appId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "APP 不存在"));
        try { app.setAiFeatureLabels(mapper.writeValueAsString(labels)); }
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "功能名称格式无效");
        }
        return labels;
    }

    public String label(String appId, String path) {
        Map<String, String> labels = apps.findByAppId(appId).map(this::read).orElse(Collections.emptyMap());
        if (labels.containsKey(path)) return labels.get(path);
        StringJoiner result = new StringJoiner(" / ");
        for (String segment : path.split("/")) result.add(labels.getOrDefault(segment, segment));
        return result.toString();
    }

    private Map<String, String> read(AppInfo app) {
        if (app.getAiFeatureLabels() == null) return Collections.emptyMap();
        try { return mapper.readValue(app.getAiFeatureLabels(), new TypeReference<Map<String, String>>() {}); }
        catch (java.io.IOException ex) { throw new BusinessException(ErrorCode.SERVER_ERROR, "功能名称配置无法读取"); }
    }
}
