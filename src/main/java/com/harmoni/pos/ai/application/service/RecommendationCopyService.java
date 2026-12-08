package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyRequest;
import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyResponse;
import com.harmoni.pos.ai.application.port.out.LlmPort;
import com.harmoni.pos.ai.config.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates short upsell copy with the LLM. The result is validated and cached;
 * any failure returns no copy so the client keeps its template.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendationCopyService {

    private static final String SYSTEM_PROMPT = """
            You write short, friendly POS upsell copy.
            Return ONLY a JSON array: [{"productId": 1, "copy": "..."}].
            Rules:
            - Do not invent or mention prices, discounts, promotions or availability.
            - Do not use urgency, health claims, URLs or emojis.
            - Each copy must be shorter than the requested character limit.
            - Write in the requested language.
            - If unsure, return an empty array.
            """;

    private final LlmPort llm;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public RecommendationCopyResponse generate(RecommendationCopyRequest request) {
        RecommendationCopyResponse response = new RecommendationCopyResponse();
        if (!properties.isEnabled() || request.getCandidates() == null
                || request.getCandidates().isEmpty()) {
            return response;
        }

        List<RecommendationCopyRequest.Candidate> missing = new ArrayList<>();
        for (RecommendationCopyRequest.Candidate candidate : request.getCandidates()) {
            String cached = cache.get(key(request, candidate));
            if (cached != null) {
                response.getCopies().add(copy(candidate.getProductId(), cached));
            } else if (candidate.getProductId() != null) {
                missing.add(candidate);
            }
        }
        if (missing.isEmpty()) {
            return response;
        }

        try {
            String content = llm.ask(SYSTEM_PROMPT, userPrompt(request, missing), List.of());
            JsonNode root = objectMapper.readTree(extractJson(content));
            for (JsonNode node : root) {
                Integer productId = node.path("productId").isInt() ? node.get("productId").asInt() : null;
                String text = clean(node.path("copy").asText(""), request.getMaxCharacters());
                if (productId != null && !text.isBlank()) {
                    response.getCopies().add(copy(productId, text));
                    missing.stream()
                            .filter(item -> productId.equals(item.getProductId()))
                            .findFirst().ifPresent(candidate -> cache.put(key(request, candidate), text));
                }
            }
        } catch (Exception error) {
            log.warn("Recommendation copy generation failed: {}", error.getMessage());
        }
        return response;
    }

    private String userPrompt(RecommendationCopyRequest request,
                              List<RecommendationCopyRequest.Candidate> candidates) {
        StringBuilder builder = new StringBuilder();
        builder.append("Language: ").append(request.getLanguage()).append('\n');
        builder.append("Max characters: ").append(request.getMaxCharacters()).append('\n');
        builder.append("Cart: ").append(String.join(", ", request.getCartNames())).append('\n');
        builder.append("Candidates:\n");
        for (RecommendationCopyRequest.Candidate candidate : candidates) {
            builder.append("- productId=").append(candidate.getProductId())
                    .append(", name=").append(candidate.getName())
                    .append(", reason=").append(candidate.getReason())
                    .append('\n');
        }
        return builder.toString();
    }

    private String extractJson(String content) {
        int start = content.indexOf('[');
        int end = content.lastIndexOf(']');
        if (start < 0 || end <= start) {
            return "[]";
        }
        return content.substring(start, end + 1);
    }

    private String clean(String value, int maxCharacters) {
        String text = value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
        if (text.contains("Rp") || text.contains("$") || text.contains("€")
                || text.contains("%") || text.contains("http")) {
            return "";
        }
        int limit = Math.max(10, Math.min(maxCharacters <= 0 ? 60 : maxCharacters, 120));
        return text.length() <= limit ? text : text.substring(0, limit).trim();
    }

    private RecommendationCopyResponse.Copy copy(Integer productId, String text) {
        RecommendationCopyResponse.Copy copy = new RecommendationCopyResponse.Copy();
        copy.setProductId(productId);
        copy.setCopy(text);
        return copy;
    }

    private String key(RecommendationCopyRequest request,
                       RecommendationCopyRequest.Candidate candidate) {
        return request.getLanguage() + "|" + candidate.getReason() + "|"
                + candidate.getProductId();
    }
}
