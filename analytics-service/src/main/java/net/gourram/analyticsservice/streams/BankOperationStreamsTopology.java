package net.gourram.analyticsservice.streams;

import net.gourram.analyticsservice.dto.AccountPeriodStats;
import net.gourram.analyticsservice.dto.BankOperationEvent;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.common.utils.Bytes;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.*;
import org.apache.kafka.streams.state.WindowStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;

@Configuration
public class BankOperationStreamsTopology {

    public static final String STORE_NAME = "operations-by-account-period-store";

    private final ObjectMapper objectMapper;
    private final String operationsTopic;
    private final long windowMinutes;

    public BankOperationStreamsTopology(
            ObjectMapper objectMapper,
            @Value("${app.kafka.topics.operations:bank-operations}") String operationsTopic,
            @Value("${app.analytics.window-minutes:5}") long windowMinutes
    ) {
        this.objectMapper = objectMapper;
        this.operationsTopic = operationsTopic;
        this.windowMinutes = windowMinutes;
    }

    @Autowired
    public void buildPipeline(StreamsBuilder streamsBuilder) {
        KStream<String, String> stream = streamsBuilder.stream(
                operationsTopic,
                Consumed.with(Serdes.String(), Serdes.String())
        );

        stream
                .map((key, value) -> {
                    BankOperationEvent event = deserializeEvent(value);
                    if (event == null || event.accountId() == null || event.accountId().isBlank()) {
                        return KeyValue.pair((String) null, (String) null);
                    }
                    return KeyValue.pair(event.accountId(), value);
                })
                .filter((accountId, value) -> accountId != null && value != null)
                .groupByKey(Grouped.with(Serdes.String(), Serdes.String()))
                .windowedBy(TimeWindows.ofSizeWithNoGrace(Duration.ofMinutes(windowMinutes)))
                .aggregate(
                        () -> serializeStats(AccountPeriodStats.empty("")),
                        (accountId, eventJson, currentStatsJson) -> {
                            BankOperationEvent event = deserializeEvent(eventJson);
                            AccountPeriodStats current = deserializeStats(currentStatsJson, accountId);
                            if (event == null) {
                                return currentStatsJson;
                            }
                            return serializeStats(current.accumulate(event));
                        },
                        Materialized.<String, String, WindowStore<Bytes, byte[]>>as(STORE_NAME)
                                .withKeySerde(Serdes.String())
                                .withValueSerde(Serdes.String())
                );
    }

    private BankOperationEvent deserializeEvent(String json) {
        try {
            return objectMapper.readValue(json, BankOperationEvent.class);
        } catch (Exception e) {
            return null;
        }
    }

    private AccountPeriodStats deserializeStats(String json, String accountId) {
        try {
            return objectMapper.readValue(json, AccountPeriodStats.class);
        } catch (Exception e) {
            return AccountPeriodStats.empty(accountId);
        }
    }

    private String serializeStats(AccountPeriodStats stats) {
        return objectMapper.writeValueAsString(stats);
    }
}
