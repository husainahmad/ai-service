package com.harmoni.pos.ai.adapter.in.web;

import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyRequest;
import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyResponse;
import com.harmoni.pos.ai.application.service.RecommendationCopyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Short upsell wording only. Candidate selection and prices stay in the POS
 * services.
 */
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
@Tag(name = "Recommendation copy", description = "Short AI-written upsell wording")
public class RecommendationCopyController {

    private final RecommendationCopyService recommendationCopyService;

    @Operation(summary = "Generate short upsell copy for deterministic candidates")
    @PostMapping("/recommendation-copy")
    public RecommendationCopyResponse copy(@Valid @RequestBody RecommendationCopyRequest request) {
        return recommendationCopyService.generate(request);
    }
}
