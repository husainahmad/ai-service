package com.harmoni.pos.ai.adapter.in.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Ask the model for short upsell wording only. The model never chooses items,
 * prices, discounts or availability.
 */
@Data
public class RecommendationCopyRequest {
    private String language = "en";
    private List<String> cartNames = new ArrayList<>();
    private int maxCharacters = 60;
    @NotEmpty
    @Valid
    private List<Candidate> candidates = new ArrayList<>();

    @Data
    public static class Candidate {
        private Integer productId;
        private String name;
        private String reason;
    }
}
