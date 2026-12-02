package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harmoni.pos.ai.domain.AiAnswer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses the model's structured answer. The model is asked to return a JSON
 * object; if it returns prose instead, the whole content becomes the answer and
 * the structured sections stay empty so the dashboard still renders something.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AiResponseParser {

    private final ObjectMapper objectMapper;

    public Parsed parse(String content) {
        if (content == null || content.isBlank()) {
            return new Parsed("", List.of(), List.of(), List.of());
        }
        String json = stripFence(content.trim());
        if (!json.startsWith("{")) {
            return new Parsed(content.trim(), List.of(), List.of(), List.of());
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            return new Parsed(
                    root.path("answer").asText(""),
                    insights(root.path("insights")),
                    evidence(root.path("evidence")),
                    strings(root.path("missingData")));
        } catch (Exception error) {
            log.warn("Could not parse structured AI answer; falling back to plain text", error);
            return new Parsed(content.trim(), List.of(), List.of(), List.of());
        }
    }

    private List<AiAnswer.Insight> insights(JsonNode node) {
        List<AiAnswer.Insight> insights = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                String title = item.path("title").asText("");
                String description = item.path("description").asText("");
                if (!title.isBlank() || !description.isBlank()) {
                    insights.add(new AiAnswer.Insight(title, description,
                            item.path("severity").asText("INFO")));
                }
            }
        }
        return insights;
    }

    private List<AiAnswer.Evidence> evidence(JsonNode node) {
        List<AiAnswer.Evidence> evidence = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                String label = item.path("label").asText("");
                if (label.isBlank()) {
                    continue;
                }
                JsonNode value = item.get("value");
                Object valueObject = value == null || value.isNull()
                        ? ""
                        : value.isNumber() ? value.numberValue() : value.asText();
                evidence.add(new AiAnswer.Evidence(
                        label, valueObject,
                        item.path("unit").asText(""),
                        item.path("tool").asText("")));
            }
        }
        return evidence;
    }

    private List<String> strings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                String text = item.asText("");
                if (!text.isBlank()) {
                    values.add(text);
                }
            }
        }
        return values;
    }

    private static String stripFence(String content) {
        if (!content.startsWith("```")) {
            return content;
        }
        int firstNewline = content.indexOf('\n');
        int lastFence = content.lastIndexOf("```");
        if (firstNewline < 0 || lastFence <= firstNewline) {
            return content;
        }
        return content.substring(firstNewline + 1, lastFence).trim();
    }

    public record Parsed(String answer, List<AiAnswer.Insight> insights,
                         List<AiAnswer.Evidence> evidence, List<String> missingData) {
    }
}
