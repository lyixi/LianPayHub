package com.lianpayhub.domain.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class PointBenefitTermsConverter implements AttributeConverter<PointBenefits.Terms, String> {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(PointBenefits.Terms terms) {
        if (terms == null) return null;
        try {
            return JSON.writeValueAsString(terms);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("无法保存点数权益设置", ex);
        }
    }

    @Override
    public PointBenefits.Terms convertToEntityAttribute(String value) {
        if (value == null) return null;
        try {
            return JSON.readValue(value, PointBenefits.Terms.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("无法读取点数权益设置", ex);
        }
    }
}
