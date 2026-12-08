package com.harmoni.pos.ai.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyRequest;
import com.harmoni.pos.ai.adapter.in.web.dto.RecommendationCopyResponse;
import com.harmoni.pos.ai.application.port.out.LlmPort;
import com.harmoni.pos.ai.config.AiProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationCopyServiceTest {

    @Mock
    private LlmPort llm;

    @Test
    void returnsCopyAndCachesIt() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        RecommendationCopyService service = new RecommendationCopyService(
                llm, properties, new ObjectMapper());
        when(llm.ask(anyString(), anyString(), anyList()))
                .thenReturn("[{\"productId\":1,\"copy\":\"Goes well with your latte\"}]");

        RecommendationCopyResponse first = service.generate(request());
        RecommendationCopyResponse second = service.generate(request());

        assertEquals("Goes well with your latte", first.getCopies().get(0).getCopy());
        assertEquals("Goes well with your latte", second.getCopies().get(0).getCopy());
        verify(llm, times(1)).ask(anyString(), anyString(), anyList());
    }

    @Test
    void rejectsPriceLeakageAndFallsBackToNoCopy() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(true);
        RecommendationCopyService service = new RecommendationCopyService(
                llm, properties, new ObjectMapper());
        when(llm.ask(anyString(), anyString(), anyList()))
                .thenReturn("[{\"productId\":1,\"copy\":\"Only Rp10.000 today\"}]");

        RecommendationCopyResponse response = service.generate(request());

        assertTrue(response.getCopies().isEmpty());
    }

    @Test
    void returnsNothingWhenAiIsDisabled() {
        AiProperties properties = new AiProperties();
        properties.setEnabled(false);
        RecommendationCopyService service = new RecommendationCopyService(
                llm, properties, new ObjectMapper());

        assertTrue(service.generate(request()).getCopies().isEmpty());
    }

    private static RecommendationCopyRequest request() {
        RecommendationCopyRequest.Candidate candidate = new RecommendationCopyRequest.Candidate();
        candidate.setProductId(1);
        candidate.setName("Butter Croissant");
        candidate.setReason("FREQUENTLY_BOUGHT_WITH");
        RecommendationCopyRequest request = new RecommendationCopyRequest();
        request.setLanguage("en");
        request.setCartNames(List.of("Latte"));
        request.setCandidates(List.of(candidate));
        return request;
    }
}
