package com.volcengine.service.tls;

import com.volcengine.model.tls.LogItem;
import com.volcengine.model.tls.exception.LogException;
import com.volcengine.model.tls.pb.PutLogRequest;
import com.volcengine.model.tls.producer.CircuitBreakerConfig;
import com.volcengine.model.tls.producer.FailurePolicy;
import com.volcengine.model.tls.producer.FailureType;
import com.volcengine.model.tls.producer.MemoryLimiter;
import com.volcengine.model.tls.producer.ProducerConfig;
import com.volcengine.model.tls.producer.Result;
import com.volcengine.model.tls.stats.MetricsLevel;
import com.volcengine.model.tls.stats.StatsOptions;
import com.volcengine.model.tls.util.AdaptorUtil;
import com.volcengine.util.EncodeUtil;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpVersion;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.conn.ClientConnectionManager;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.util.EntityUtils;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class ProducerWriteContractTest {
    private static final String TOPIC = "22222222-2222-4222-8222-222222222222";
    private static final String OTHER_TOPIC = "33333333-3333-4333-8333-333333333333";
    private static final String HASH = "7fffffffffffffffffffffffffffffff";
    private static final String OTHER_HASH = "8fffffffffffffffffffffffffffffff";
    private static final long MILLIS = 1700000000123L;

    @Test
    public void legacyProtobufGroupKeepsOrderedTagsAcrossCountSplit() throws Exception {
        ProducerConfig config = config();
        config.setMaxBatchCount(ProducerConfig.MAX_BATCH_COUNT);
        List<PutLogRequest.LogTag> tags = tags("日志标签 🧪");
        PutLogRequest.LogGroup group = PutLogRequest.LogGroup.newBuilder()
                .setSource("source").setFileName("file")
                .addAllLogTags(tags)
                .addAllLogs(Collections.nCopies(ProducerConfig.MAX_LOG_GROUP_COUNT + 1,
                        AdaptorUtil.logItem2PbLog(item(MILLIS, "legacy")))).build();
        try (Fixture fixture = new Fixture(config, true)) {
            fixture.producer.sendLogGroup(HASH, TOPIC, "source", "file", group, null);
            fixture.drain();

            assertEquals(1, fixture.requests.size());
            WireRequest request = fixture.requests.get(0);
            assertEquals(2, request.body.getLogGroupsCount());
            assertEquals(ProducerConfig.MAX_LOG_GROUP_COUNT, request.body.getLogGroups(0).getLogsCount());
            assertEquals(1, request.body.getLogGroups(1).getLogsCount());
            for (PutLogRequest.LogGroup actual : request.body.getLogGroupsList()) {
                assertEquals(tags, actual.getLogTagsList());
            }
        }
    }

    @Test
    public void taggedV2CallsKeepEachGroupAndEmptyTagsRemainCompatible() throws Exception {
        ProducerConfig config = config();
        config.setEnableNanosecond(true);
        List<PutLogRequest.LogTag> firstTags = tags("单条 🧪");
        List<PutLogRequest.LogTag> secondTags = tags("批量");
        try (Fixture fixture = new Fixture(config, true)) {
            List<PutLogRequest.LogTag> sourceTags = new ArrayList<>(firstTags);
            sendWithTags(fixture.producer, item(0, "tagged-single"), sourceTags);
            sourceTags.clear();
            LogItem zero = item(0, "tagged-batch-zero");
            zero.setTimeNs(0);
            sendWithTags(fixture.producer, Arrays.asList(zero, item(MILLIS, "tagged-batch-absent")), secondTags);
            sendWithTags(fixture.producer, item(MILLIS, "null-tags"), null);
            sendWithTags(fixture.producer, Collections.singletonList(item(MILLIS, "empty-tags")),
                    Collections.emptyList());
            fixture.producer.sendLogV2(HASH, TOPIC, "source", "file", item(MILLIS, "old-signature"), null);
            fixture.drain();

            assertEquals(1, fixture.requests.size());
            WireRequest request = fixture.requests.get(0);
            assertEquals(5, request.body.getLogGroupsCount());
            assertEquals(firstTags, request.body.getLogGroups(0).getLogTagsList());
            assertTrue(request.body.getLogGroups(0).getLogs(0).hasTimeNs());
            PutLogRequest.LogGroup second = request.body.getLogGroups(1);
            assertEquals(secondTags, second.getLogTagsList());
            assertTrue(second.getLogs(0).hasTimeNs());
            assertEquals(0, second.getLogs(0).getTimeNs());
            assertFalse(second.getLogs(1).hasTimeNs());
            for (int i = 2; i < request.body.getLogGroupsCount(); i++) {
                assertEquals(0, request.body.getLogGroups(i).getLogTagsCount());
            }
        }
    }

    @Test
    public void taggedV2KeepsMetadataWhenSplittingByCountAndByteSize() throws Exception {
        List<PutLogRequest.LogTag> tags = tags("日志标签 🧪");
        ProducerConfig config = config();
        config.setMaxBatchCount(ProducerConfig.MAX_BATCH_COUNT);
        try (Fixture fixture = new Fixture(config, true)) {
            sendWithTags(fixture.producer, Collections.nCopies(ProducerConfig.MAX_LOG_GROUP_COUNT + 1,
                    item(MILLIS, "split count")), tags);
            fixture.drain();

            assertEquals(1, fixture.requests.size());
            WireRequest request = fixture.requests.get(0);
            assertEquals(2, request.body.getLogGroupsCount());
            assertEquals(ProducerConfig.MAX_LOG_GROUP_COUNT, request.body.getLogGroups(0).getLogsCount());
            assertEquals(1, request.body.getLogGroups(1).getLogsCount());
            for (PutLogRequest.LogGroup actual : request.body.getLogGroupsList()) {
                assertEquals(tags, actual.getLogTagsList());
            }
        }

        List<LogItem> nearLimit = new ArrayList<>(Collections.nCopies(9, item(MILLIS, repeated('a', 1_000_000))));
        nearLimit.add(item(MILLIS, repeated('b', 950_000)));
        int difference = ProducerConfig.MAX_BATCH_SIZE - PutLogRequest.LogGroupList.newBuilder()
                .addLogGroups(AdaptorUtil.logItems2PbGroup("file", "source", nearLimit)).build().getSerializedSize();
        nearLimit.set(9, item(MILLIS, repeated('b', 950_000 + difference)));
        assertEquals(ProducerConfig.MAX_BATCH_SIZE, PutLogRequest.LogGroupList.newBuilder()
                .addLogGroups(AdaptorUtil.logItems2PbGroup("file", "source", nearLimit)).build().getSerializedSize());
        try (Fixture fixture = new Fixture(config(), true)) {
            sendWithTags(fixture.producer, nearLimit, tags);
            fixture.drain();

            assertEquals(2, fixture.requests.size());
            int logs = 0;
            for (WireRequest request : fixture.requests) {
                assertTrue(request.rawSize <= ProducerConfig.MAX_BATCH_SIZE);
                assertEquals(1, request.body.getLogGroupsCount());
                PutLogRequest.LogGroup group = request.body.getLogGroups(0);
                assertEquals(tags, group.getLogTagsList());
                logs += group.getLogsCount();
            }
            assertEquals(10, logs);
        }
    }

    private static List<PutLogRequest.LogTag> tags(String value) {
        return Arrays.asList(
                PutLogRequest.LogTag.newBuilder().setKey("label").setValue("").build(),
                PutLogRequest.LogTag.newBuilder().setKey("label").setValue(value).build(),
                PutLogRequest.LogTag.newBuilder().setKey("env").setValue("test").build());
    }

    private static void sendWithTags(Producer producer, LogItem log, List<PutLogRequest.LogTag> tags) throws Exception {
        producer.sendLogV2(HASH, TOPIC, "source", "file", log, tags, null);
    }

    private static void sendWithTags(Producer producer, List<LogItem> logs, List<PutLogRequest.LogTag> tags) throws Exception {
        producer.sendLogsV2(HASH, TOPIC, "source", "file", logs, tags, null);
    }

    @Test
    public void producerGeneratesMissingNanosAndKeepsExplicitZero() throws Exception {
        ProducerConfig config = config();
        config.setEnableNanosecond(true);
        try (Fixture fixture = new Fixture(config, true)) {
            long before = System.currentTimeMillis();
            fixture.producer.sendLogV2(HASH, TOPIC, "source", "app.log", item(0, "auto"), null);
            LogItem explicit = item(0, "v2-zero");
            explicit.setTimeNs(0);
            fixture.producer.sendLogsV2(HASH, TOPIC, "source", "app.log",
                    Arrays.asList(explicit, item(MILLIS, "millis")), null);
            fixture.producer.sendLog(HASH, TOPIC, "source", "app.log",
                    AdaptorUtil.logItem2PbLog(item(MILLIS, "legacy-zero")).toBuilder()
                            .clearTime().setTimeNs(0).build(), null);
            fixture.drain();
            long after = System.currentTimeMillis();

            assertEquals(1, fixture.requests.size());
            WireRequest wire = fixture.requests.get(0);
            assertEquals("4", wire.request.getFirstHeader("log-count").getValue());
            assertEquals(Long.toString(MILLIS), wire.request.getFirstHeader("earliest-log-time").getValue());
            assertEquals(3, wire.body.getLogGroupsCount());
            List<PutLogRequest.Log> logs = new ArrayList<>();
            for (PutLogRequest.LogGroup group : wire.body.getLogGroupsList()) {
                assertEquals("source", group.getSource());
                assertEquals("app.log", group.getFileName());
                logs.addAll(group.getLogsList());
            }
            assertTrue(logs.get(0).hasTimeNs());
            assertTrue(logs.get(0).getTimeNs() >= 0 && logs.get(0).getTimeNs() < 1_000_000);
            assertTrue(logs.get(1).hasTimeNs());
            assertEquals(0, logs.get(1).getTimeNs());
            assertEquals(MILLIS, logs.get(2).getTime());
            assertFalse(logs.get(2).hasTimeNs());
            assertTrue(logs.get(3).hasTimeNs());
            assertEquals(0, logs.get(3).getTimeNs());
            for (int i : new int[]{0, 1, 3}) {
                assertTrue(logs.get(i).getTime() >= before && logs.get(i).getTime() <= after);
            }
            long latest = Math.max(logs.get(0).getTime(), Math.max(logs.get(1).getTime(), logs.get(3).getTime()));
            assertEquals(Long.toString(latest), wire.request.getFirstHeader("latest-log-time").getValue());
        }
    }

    @Test
    public void splittingAccountsForTheOuterProtobufAndAutomaticTime() throws Exception {
        LogItem regular = item(MILLIS, repeated('a', 1_000_000));
        List<LogItem> logs = new ArrayList<>(Collections.nCopies(9, regular));
        logs.add(item(MILLIS, repeated('b', 950_000)));
        int difference = ProducerConfig.MAX_BATCH_SIZE - AdaptorUtil.logItems2PbGroup("file", "source", logs)
                .getSerializedSize();
        logs.set(9, item(MILLIS, repeated('b', 950_000 + difference)));
        PutLogRequest.LogGroup legacy = AdaptorUtil.logItems2PbGroup("file", "source", logs);
        assertEquals(ProducerConfig.MAX_BATCH_SIZE, legacy.getSerializedSize());
        PutLogRequest.Log first = legacy.getLogs(0).toBuilder().clearTime().build();
        legacy = legacy.toBuilder().setLogs(0, first).build();

        try (Fixture fixture = new Fixture(config(), true)) {
            List<Result> results = Collections.synchronizedList(new ArrayList<>());
            fixture.producer.sendLogsV2(HASH, TOPIC, "source", "file", logs, results::add);
            fixture.producer.sendLogGroup(HASH, OTHER_TOPIC, "source", "file", legacy, results::add);
            fixture.drain();

            assertEquals(4, fixture.requests.size());
            int v2Count = 0;
            int legacyCount = 0;
            for (WireRequest wire : fixture.requests) {
                assertTrue(wire.rawSize <= ProducerConfig.MAX_BATCH_SIZE);
                assertEquals(1, wire.body.getLogGroupsCount());
                PutLogRequest.LogGroup group = wire.body.getLogGroups(0);
                if (TOPIC.equals(wire.topic)) {
                    v2Count += group.getLogsCount();
                } else {
                    assertEquals(OTHER_TOPIC, wire.topic);
                    legacyCount += group.getLogsCount();
                    assertTrue(group.getLogs(0).getTime() > 0);
                }
            }
            assertEquals(10, v2Count);
            assertEquals(10, legacyCount);
            assertEquals(4, results.size());
            assertTrue(results.stream().allMatch(Result::isSuccess));
        }
    }

    @Test
    public void deprecatedSingleAllowsOptionalSourceAndFilename() throws Exception {
        try (Fixture fixture = new Fixture(config(), true)) {
            fixture.producer.sendLog(null, TOPIC, null, null,
                    AdaptorUtil.logItem2PbLog(item(MILLIS, "no metadata")), null);
            fixture.drain();

            assertEquals(1, fixture.requests.size());
            WireRequest wire = fixture.requests.get(0);
            assertNull(wire.request.getFirstHeader("x-tls-hashkey"));
            assertEquals("", wire.body.getLogGroups(0).getSource());
            assertEquals("", wire.body.getLogGroups(0).getFileName());
            assertFalse(wire.body.getLogGroups(0).getLogs(0).hasTimeNs());
        }
    }

    @Test
    public void interruptedBackpressureReturnsTheHalfOpenPermit() throws Exception {
        ProducerConfig config = config();
        config.setFailurePolicy(FailurePolicy.FAIL_FAST);
        config.setMaxBlockMs(30_000);
        CircuitBreakerConfig breaker = new CircuitBreakerConfig();
        breaker.setEnabled(true);
        breaker.setConsecutiveFailuresThreshold(1);
        breaker.setHalfOpenMaxRequests(1);
        breaker.setOpenDurationMs(0);
        config.setCircuitBreakerConfig(breaker);
        try (Fixture fixture = new Fixture(config, true)) {
            MemoryLimiter limiter = fixture.dispatcher.getMemoryLimiter();
            long full = limiter.getPayloadCapacityBytes();
            fixture.dispatcher.getCircuitBreaker().recordFailure(FailureType.SERVER);
            assertTrue(limiter.acquirePayload(full, 0));
            AtomicReference<Throwable> sendFailure = new AtomicReference<>();
            Thread sender = new Thread(() -> {
                try {
                    fixture.producer.sendLogV2(null, TOPIC, null, null, item(MILLIS, "blocked"), null);
                } catch (InterruptedException | LogException e) {
                    sendFailure.set(e);
                }
            });
            sender.start();
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (sender.getState() != Thread.State.TIMED_WAITING && sender.isAlive()
                        && System.nanoTime() < deadline) {
                    Thread.sleep(1);
                }
                assertEquals(Thread.State.TIMED_WAITING, sender.getState());
            } finally {
                sender.interrupt();
                sender.join(3000);
                limiter.releasePayload(full);
            }
            assertFalse(sender.isAlive());
            assertTrue(sendFailure.get() instanceof InterruptedException);

            fixture.producer.sendLogV2(null, TOPIC, null, null, item(MILLIS, "next"), null);
            fixture.drain();
            assertEquals(1, fixture.requests.size());
            assertEquals(0L, limiter.getUsedBytes());
        }
    }

    @Test
    public void startupAfterClosingBeforeStartIsRejected() throws Exception {
        Fixture fixture = new Fixture(config(), false);
        fixture.drain();
        try {
            fixture.producer.start();
            fail("close must be terminal even before start");
        } catch (LogException expected) {
            assertTrue(expected.getErrorMessage().contains("closed"));
        } finally {
            fixture.producer.closeNow();
        }
        try {
            fixture.producer.sendLogV2(null, TOPIC, null, null, item(MILLIS, "closed"), null);
            fail("expected new admission to be closed");
        } catch (LogException expected) {
            assertTrue(expected.getErrorMessage().contains("closed"));
        }
        assertTrue(fixture.requests.isEmpty());
    }

    @Test
    public void batchKeysAndCountLimitReachTheWire() throws Exception {
        ProducerConfig config = config();
        config.setMaxBatchCount(ProducerConfig.MAX_BATCH_COUNT);
        try (Fixture fixture = new Fixture(config, true)) {
            List<Result> callbacks = Collections.synchronizedList(new ArrayList<>());
            fixture.producer.sendLogsV2(HASH, TOPIC, "source", "file",
                    Collections.nCopies(ProducerConfig.MAX_LOG_GROUP_COUNT + 1, item(MILLIS, "count")), callbacks::add);
            fixture.producer.sendLogV2(HASH, OTHER_TOPIC, "source", "file", item(MILLIS, "topic"), callbacks::add);
            fixture.producer.sendLogV2(OTHER_HASH, TOPIC, "source", "file", item(MILLIS, "hash"), callbacks::add);
            fixture.producer.sendLogV2(HASH, TOPIC, "other", "file", item(MILLIS, "source"), callbacks::add);
            fixture.producer.sendLogV2(HASH, TOPIC, "source", "other", item(MILLIS, "file"), callbacks::add);
            fixture.drain();

            assertEquals(5, fixture.requests.size());
            Set<String> keys = new HashSet<>();
            for (WireRequest wire : fixture.requests) {
                assertEquals("POST", wire.request.getMethod());
                assertEquals("/PutLogs", wire.request.getURI().getPath());
                assertEquals("application/x-protobuf", wire.request.getFirstHeader("Content-Type").getValue());
                assertEquals("lz4", wire.request.getFirstHeader("x-tls-compresstype").getValue());
                PutLogRequest.LogGroup first = wire.body.getLogGroups(0);
                String hash = wire.request.getFirstHeader("x-tls-hashkey").getValue();
                keys.add(wire.topic + "/" + hash + "/" + first.getSource() + "/" + first.getFileName());
                if (first.getLogsCount() > 1) {
                    assertEquals(2, wire.body.getLogGroupsCount());
                    assertEquals(ProducerConfig.MAX_LOG_GROUP_COUNT, first.getLogsCount());
                    assertEquals(1, wire.body.getLogGroups(1).getLogsCount());
                    assertEquals(Integer.toString(ProducerConfig.MAX_LOG_GROUP_COUNT + 1),
                            wire.request.getFirstHeader("log-count").getValue());
                }
            }
            assertEquals(5, keys.size());
            assertEquals(6, callbacks.size());
            assertTrue(callbacks.stream().allMatch(Result::isSuccess));
        }
    }

    @Test
    public void producerOwnsRetriesAndDeliversOneTerminalCallbackPerGroup() throws Exception {
        ProducerConfig config = config();
        config.setMaxBatchCount(1);
        config.setRetryCount(1);
        config.setMetricsLevel(MetricsLevel.CORE);
        try (Fixture fixture = new Fixture(config, true)) {
            fixture.statuses = Arrays.asList(503, 200, 400);
            CountDownLatch delivered = new CountDownLatch(1);
            List<Result> results = Collections.synchronizedList(new ArrayList<>());
            fixture.producer.sendLogV2(HASH, TOPIC, "source", "app.log", item(MILLIS, "retry"), result -> {
                results.add(result);
                delivered.countDown();
            });
            assertTrue(delivered.await(5, TimeUnit.SECONDS));
            fixture.producer.sendLogV2(HASH, TOPIC, "source", "app.log", item(MILLIS, "invalid"), results::add);
            fixture.drain();

            assertEquals(3, fixture.requests.size());
            assertArrayEquals(fixture.requests.get(0).compressed, fixture.requests.get(1).compressed);
            assertEquals(2, results.size());
            assertEquals(2, results.get(0).getAttemptCount());
            assertTrue(results.get(0).isSuccess());
            assertEquals(1, results.get(1).getAttemptCount());
            assertFalse(results.get(1).isSuccess());
            assertEquals(0L, fixture.dispatcher.getMemoryLimiter().getUsedBytes());
            assertEquals(2L, fixture.producer.getStats(StatsOptions.operational()).getOperational().get().getAcceptedLogsTotal());
        }
    }

    private static ProducerConfig config() throws LogException {
        ProducerConfig config = new ProducerConfig("https://producer.invalid", "offline",
                UUID.randomUUID().toString(), UUID.randomUUID().toString());
        config.setMaxThreadCount(1);
        config.setLingerMs(30_000);
        return config;
    }

    private static LogItem item(long time, String value) {
        LogItem item = new LogItem(time);
        item.addContent("message", value);
        return item;
    }

    private static String repeated(char value, int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, value);
        return new String(chars);
    }

    private static final class Fixture implements AutoCloseable {
        private final Producer producer;
        private final LogDispatcher dispatcher;
        private final List<WireRequest> requests = Collections.synchronizedList(new ArrayList<>());
        private final AtomicInteger attempts = new AtomicInteger();
        private volatile List<Integer> statuses = Collections.emptyList();
        private boolean closed;

        Fixture(ProducerConfig config, boolean start) throws Exception {
            producer = new ProducerImpl(config);
            Field field = ProducerImpl.class.getDeclaredField("dispatcher");
            field.setAccessible(true);
            dispatcher = (LogDispatcher) field.get(producer);
            HttpClient transport = (HttpClient) Proxy.newProxyInstance(HttpClient.class.getClassLoader(),
                    new Class<?>[]{HttpClient.class}, (proxy, method, args) -> {
                        if ("getConnectionManager".equals(method.getName())) {
                            return Proxy.newProxyInstance(ClientConnectionManager.class.getClassLoader(),
                                    new Class<?>[]{ClientConnectionManager.class}, (p, m, a) -> null);
                        }
                        if ("execute".equals(method.getName()) && args[0] instanceof HttpUriRequest) {
                            requests.add(new WireRequest((HttpUriRequest) args[0]));
                            int attempt = attempts.getAndIncrement();
                            int status = attempt < statuses.size() ? statuses.get(attempt) : 200;
                            BasicHttpResponse response = new BasicHttpResponse(HttpVersion.HTTP_1_1, status, "mock");
                            response.setHeader("x-tls-requestid", "request-" + attempt);
                            String responseBody = status == 200 ? "{}" : "{\"ErrorCode\":\"MockError\"}";
                            response.setEntity(new StringEntity(responseBody, StandardCharsets.UTF_8));
                            return response;
                        }
                        throw new AssertionError("unexpected HTTP method " + method.getName());
                    });
            dispatcher.getClient().setHttpClient(transport);
            if (start) {
                producer.start();
            }
        }

        void drain() throws Exception {
            producer.close(10_000);
            closed = true;
        }

        @Override
        public void close() throws Exception {
            if (!closed) {
                producer.closeNow();
            }
        }
    }

    private static final class WireRequest {
        private final HttpUriRequest request;
        private final int rawSize;
        private final byte[] compressed;
        private final PutLogRequest.LogGroupList body;
        private final String topic;

        WireRequest(HttpUriRequest request) throws Exception {
            this.request = request;
            rawSize = Integer.parseInt(request.getFirstHeader("x-tls-bodyrawsize").getValue());
            compressed = EntityUtils.toByteArray(((HttpEntityEnclosingRequest) request).getEntity());
            body = PutLogRequest.LogGroupList.parseFrom(EncodeUtil.lz4Decompress(compressed, rawSize));
            topic = URLEncodedUtils.parse(request.getURI(), StandardCharsets.UTF_8).stream()
                    .filter(pair -> "TopicId".equals(pair.getName())).findFirst().get().getValue();
        }
    }
}
