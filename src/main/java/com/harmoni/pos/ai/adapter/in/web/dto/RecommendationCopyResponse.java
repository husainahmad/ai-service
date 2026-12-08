package com.harmoni.pos.ai.adapter.in.web.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Short copy keyed by product id. Missing entries mean the client should use
 * its template fallback.
 */
@Data
public class RecommendationCopyResponse {
    private List<Copy> copies = new ArrayList<>();

    @Data
    public static class Copy {
        private Integer productId;
        private String copy;
    }
}
