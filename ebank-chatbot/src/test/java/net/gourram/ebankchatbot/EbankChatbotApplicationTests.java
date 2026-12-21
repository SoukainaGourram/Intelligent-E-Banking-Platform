package net.gourram.ebankchatbot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.ai.mcp.client.initialized=false"
})
class EbankChatbotApplicationTests {

    @Test
    void contextLoads() {
    }

}
