package net.gourram.ebankservice.service;

import net.gourram.ebankservice.dto.BankOperationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class OperationProducerService {

    private static final Logger log = LoggerFactory.getLogger(OperationProducerService.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topicName;

    public OperationProducerService(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.kafka.topics.operations:bank-operations}") String topicName
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topicName = topicName;
    }

    public void publishOperation(BankOperationEvent event) {
        String payload = objectMapper.writeValueAsString(event);
        kafkaTemplate.send(topicName, event.accountId(), payload)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.warn("Impossible de publier l'opération {} sur Kafka : {}",
                                event.operationId(), ex.getMessage());
                    } else {
                        log.info("Événement publié sur {} [partition={}, offset={}] pour le compte {}",
                                topicName,
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset(),
                                event.accountId());
                    }
                });
    }
}
