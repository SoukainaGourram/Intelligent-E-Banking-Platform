package net.gourram.analyticsservice.service;

import net.gourram.analyticsservice.dto.AccountPeriodStats;
import net.gourram.analyticsservice.dto.AnalyticsSummaryResponse;
import net.gourram.analyticsservice.streams.BankOperationStreamsTopology;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.kstream.Windowed;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.apache.kafka.streams.state.ReadOnlyWindowStore;
import org.apache.kafka.streams.state.WindowStoreIterator;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class AnalyticsQueryService {

    private final StreamsBuilderFactoryBean streamsBuilderFactoryBean;
    private final ObjectMapper objectMapper;

    public AnalyticsQueryService(StreamsBuilderFactoryBean streamsBuilderFactoryBean, ObjectMapper objectMapper) {
        this.streamsBuilderFactoryBean = streamsBuilderFactoryBean;
        this.objectMapper = objectMapper;
    }

    public AnalyticsSummaryResponse getSummary() {
        List<AccountPeriodStats> periods = readAllPeriods();
        long totalOps = periods.stream().mapToLong(AccountPeriodStats::operationCount).sum();
        double totalDebit = periods.stream().mapToDouble(AccountPeriodStats::totalDebit).sum();
        double totalCredit = periods.stream().mapToDouble(AccountPeriodStats::totalCredit).sum();
        long activeAccounts = periods.stream().map(AccountPeriodStats::accountId).distinct().count();
        return new AnalyticsSummaryResponse(totalOps, totalDebit, totalCredit, activeAccounts, periods);
    }

    public List<AccountPeriodStats> getAccountPeriods(String accountId) {
        ReadOnlyWindowStore<String, String> store = getWindowStore();
        if (store == null) {
            return List.of();
        }
        List<AccountPeriodStats> result = new ArrayList<>();
        try (WindowStoreIterator<String> iterator = store.fetch(accountId, Instant.EPOCH, Instant.now().plusSeconds(3600))) {
            while (iterator.hasNext()) {
                KeyValue<Long, String> entry = iterator.next();
                AccountPeriodStats stats = parseStats(entry.value, accountId);
                Instant start = Instant.ofEpochMilli(entry.key);
                result.add(stats.withWindow(start, start.plusSeconds(300)));
            }
        } catch (InvalidStateStoreException ignored) {
            return List.of();
        }
        result.sort(Comparator.comparing(AccountPeriodStats::windowStart, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private List<AccountPeriodStats> readAllPeriods() {
        ReadOnlyWindowStore<String, String> store = getWindowStore();
        if (store == null) {
            return List.of();
        }
        List<AccountPeriodStats> periods = new ArrayList<>();
        try (KeyValueIterator<Windowed<String>, String> iterator = store.all()) {
            while (iterator.hasNext()) {
                KeyValue<Windowed<String>, String> entry = iterator.next();
                String accountId = entry.key.key();
                Instant start = entry.key.window().startTime();
                Instant end = entry.key.window().endTime();
                AccountPeriodStats stats = parseStats(entry.value, accountId).withWindow(start, end);
                periods.add(stats);
            }
        } catch (InvalidStateStoreException ignored) {
            return List.of();
        }
        periods.sort(Comparator
                .comparing(AccountPeriodStats::windowStart, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AccountPeriodStats::accountId));
        return periods;
    }

    private ReadOnlyWindowStore<String, String> getWindowStore() {
        KafkaStreams kafkaStreams = streamsBuilderFactoryBean.getKafkaStreams();
        if (kafkaStreams == null || kafkaStreams.state() != KafkaStreams.State.RUNNING) {
            return null;
        }
        try {
            return kafkaStreams.store(StoreQueryParameters.fromNameAndType(
                    BankOperationStreamsTopology.STORE_NAME,
                    QueryableStoreTypes.windowStore()
            ));
        } catch (InvalidStateStoreException e) {
            return null;
        }
    }

    private AccountPeriodStats parseStats(String json, String accountId) {
        try {
            return objectMapper.readValue(json, AccountPeriodStats.class);
        } catch (Exception e) {
            return AccountPeriodStats.empty(accountId);
        }
    }
}
