package com.newstrust.infrastructure.adapter.out.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser tolerante a cercas markdown (```json ... ```) e texto envolvente em respostas
 * estruturadas de LLMs (inspirado no JacksonOrientacaoJsonParserAdapter do MalhaAI).
 */
@Component
public class StructuredJsonParser {

    private static final Pattern CODE_FENCE = Pattern.compile(
            "```(?:json)?\\s*([\\s\\S]*?)```",
            Pattern.CASE_INSENSITIVE
    );

    private final ObjectMapper objectMapper;

    public StructuredJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<JsonNode> parseObject(String raw) {
        String cleaned = extractJsonCandidate(raw);
        if (cleaned.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode node = objectMapper.readTree(cleaned);
            return (node != null && node.isObject()) ? Optional.of(node) : Optional.empty();
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public static String textField(JsonNode root, String field) {
        if (root == null) {
            return null;
        }
        JsonNode node = root.get(field);
        return (node == null || node.isNull()) ? null : node.asText();
    }

    public static Optional<Double> doubleField(JsonNode root, String field) {
        if (root == null) {
            return Optional.empty();
        }
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) {
            return Optional.empty();
        }
        if (node.isNumber()) {
            return Optional.of(node.asDouble());
        }
        if (node.isTextual()) {
            try {
                return Optional.of(Double.parseDouble(node.asText().trim()));
            } catch (NumberFormatException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    public static List<String> stringListField(JsonNode root, String field, int maxItems) {
        if (root == null) {
            return List.of();
        }
        JsonNode array = root.get(field);
        if (array == null || !array.isArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonNode item : array) {
            if (out.size() >= maxItems) {
                break;
            }
            if (item != null && !item.isNull()) {
                String value = item.asText("").trim();
                if (!value.isBlank()) {
                    out.add(value);
                }
            }
        }
        return List.copyOf(out);
    }

    static String extractJsonCandidate(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        Matcher matcher = CODE_FENCE.matcher(trimmed);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1).trim();
        }
        return trimmed;
    }
}
