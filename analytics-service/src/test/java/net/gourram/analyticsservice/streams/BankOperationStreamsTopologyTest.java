package net.gourram.analyticsservice.streams;

import net.gourram.analyticsservice.dto.AccountPeriodStats;
import net.gourram.analyticsservice.dto.BankOperationEvent;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.*;
import org.apache.kafka.streams.kstream.Windowed;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.state.WindowStore;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class BankOperationStreamsTopologyTest {

    @Test
    void aggregatesCreditsAndDebitsPerAccountAndWindow() {
        ObjectMapper objectMapper = new ObjectMapper();
        StreamsBuilder builder = new StreamsBuilder();
        BankOperationStreamsTopology topologyConfig = new BankOperationStreamsTopology(
                objectMapper,
                "bank-operations",
                5
        );
        topologyConfig.buildPipeline(builder);

        Properties props = new Properties();
        props.put(StreamsConfig.APPLICATION_ID_CONFIG, "analytics-test");
        props.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:9092");

        try (TopologyTestDriver driver = new TopologyTestDriver(builder.build(), props)) {
            TestInputTopic<String, String> input = driver.createInputTopic(
                    "bank-operations",
                    Serdes.String().serializer(),
                    Serdes.String().serializer()
            );

            Instant t0 = Instant.parse("2026-12-22T10:01:00Z");
            input.pipeInput("acc-1", objectMapper.writeValueAsString(
                    new BankOperationEvent("OP-1", "acc-1", 1L, "CREDIT", 1500.0, "Versement", t0)), t0);
            input.pipeInput("acc-1", objectMapper.writeValueAsString(
                    new BankOperationEvent("OP-2", "acc-1", 1L, "DEBIT", 400.0, "Retrait", t0.plusSeconds(30))), t0.plusSeconds(30));

            WindowStore<String, String> store = driver.getWindowStore(BankOperationStreamsTopology.STORE_NAME);
            try (KeyValueIterator<Windowed<String>, String> all = store.all()) {
                assertThat(all.hasNext()).isTrue();
                KeyValue<Windowed<String>, String> entry = all.next();
                AccountPeriodStats stats = objectMapper.readValue(entry.value, AccountPeriodStats.class);

                assertThat(entry.key.key()).isEqualTo("acc-1");
                assertThat(stats.operationCount()).isEqualTo(2);
                assertThat(stats.creditCount()).isEqualTo(1);
                assertThat(stats.debitCount()).isEqualTo(1);
                assertThat(stats.totalCredit()).isEqualTo(1500.0);
                assertThat(stats.totalDebit()).isEqualTo(400.0);
                assertThat(stats.netAmount()).isEqualTo(1100.0);
            }
        }
    }
}
