package com.harmoni.pos.ai;

import com.harmoni.pos.ai.config.AiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test",
        "harmoni.ai.enabled=false",
        "harmoni.mcp.client.enabled=false"
})
class AiServiceApplicationTests {

    @Autowired
    private AiProperties properties;

    @Test
    void contextLoads() {
    }

    @Test
    void loadsAgentSystemPrompt() {
        assertThat(properties.getAgentSystemPrompt())
                .contains("Harmoni Business Operations AI Analyst")
                .contains("Do not invent sales");
    }
}
