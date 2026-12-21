package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Override
    public String convertToDatabaseColumn(List<String> list) {
        return MAPPER.writeValueAsString(list == null ? List.of() : list);
    }

    @Override
    public List<String> convertToEntityAttribute(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        return MAPPER.readValue(json, new TypeReference<List<String>>() {});
    }
}
