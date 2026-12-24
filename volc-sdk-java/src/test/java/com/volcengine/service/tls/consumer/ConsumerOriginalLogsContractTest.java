package com.volcengine.service.tls.consumer;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.google.protobuf.ByteString;
import com.volcengine.model.tls.ClientBuilder;
import com.volcengine.model.tls.ClientConfig;
import com.volcengine.model.tls.RetryPolicy;
import com.volcengine.model.tls.consumer.ConsumeShard;
import com.volcengine.model.tls.consumer.ConsumerConfig;
import com.volcengine.model.tls.consumer.ConsumerStatus;
import com.volcengine.model.tls.exception.LogException;
import com.volcengine.model.tls.pb.PutLogRequest;
import com.volcengine.model.tls.pb.RawLog;
import com.volcengine.model.tls.request.ConsumeLogsRequest;
import com.volcengine.model.tls.response.ConsumeLogsResponse;
import com.volcengine.service.tls.TLSLogClient;
import com.volcengine.util.EncodeUtil;
import org.apache.http.Header;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpVersion;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.conn.ClientConnectionManager;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.message.BasicHeader;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.util.EntityUtils;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import static com.volcengine.model.tls.Const.*;
import static org.junit.Assert.*;

public class ConsumerOriginalLogsContractTest {
    private static final String TOPIC = "01234567-0123-4123-8123-0123456789ab";
    private static final String GROUP = "mock-group";
    private static final String CONSUMER = "mock-consumer";
    private static final String ORIGINAL_DATA_TYPE = "x-tls-log-data-type";
    private static final String CLIENT_IP = "__tag____client_ip__";
    private static final String RECEIVE_TIME = "__tag____receive_time__";
    private static final String C0 = "cursor-start";
    private static final String C1 = "cursor-bad";
    private static final String C2 = "cursor-after-bad";
    private static final String C3 = "cursor-tail";
    private static final PutLogRequest.LogGroup BEFORE = group("before");
    private static final PutLogRequest.LogGroup AFTER = group("after");

    @Test
    public void repullsOnceWithIdenticalRequestAndUsesOnlyAuthoritativeGroupsAndCursor() throws Exception {
        try (Replay replay = new Replay("skip-client")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, mixed());
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-prefix", C1, BEFORE));
            replay.expect(CONSUME_ORIGIN_LOGS, C1, original("raw-from-bad", C3, bad(), raw(C2, AFTER)));
            replay.expect(CONSUME_LOGS, C1, ordinary("normal-resumed", C3, AFTER));

            ConsumeLogsRequest request = request();
            ConsumeLogsResponse prefix = replay.client.consumeLogs(request);
            replay.consumed(prefix);
            assertEquals(Collections.singletonList("before"), sources(prefix.getLogs()));
            assertEquals("normal-prefix", prefix.getRequestId());
            assertEquals(C1, prefix.getCursor());
            assertEquals(C0, request.getCursor());
            assertTrue(request.isOrigin());

            request.setCursor(prefix.getCursor());
            ConsumeLogsResponse resumed = replay.client.consumeLogs(request);
            replay.consumed(resumed);
            assertEquals(Collections.singletonList("after"), sources(resumed.getLogs()));
            assertEquals(C3, resumed.getCursor());
            replay.assertSameRequest(0, 1);
            replay.assertSameRequest(2, 3);
            assertEquals(JSON.parseObject("{\"Cursor\":\"cursor-start\",\"EndCursor\":\"cursor-end\","
                    + "\"LogGroupCount\":10,\"Compression\":\"lz4\",\"LogCount\":7,\"Size\":2048}"),
                    replay.consumes.get(0).get("body"));
            replay.assertFinished();
        }
    }

    @Test
    public void fallbackDecodesUppercaseLz4() throws Exception {
        assertFallbackWithCompression("LZ4");
    }

    @Test
    public void fallbackDecodesUppercaseZlib() throws Exception {
        assertFallbackWithCompression("ZLIB");
    }

    @Test
    public void fallbackKeepsUncompressedDataForEmptyOrMissingCompression() throws Exception {
        assertFallbackWithCompression("");
        assertFallbackWithCompression(null);
    }

    private void assertFallbackWithCompression(String compression) throws Exception {
        try (Replay replay = new Replay("fallback-compression-" + compression)) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, mixed());
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-prefix", C1, compression, BEFORE));

            ConsumeLogsRequest request = request();
            request.setCompression(compression);
            ConsumeLogsResponse response = replay.client.consumeLogs(request);
            assertEquals(Collections.singletonList(BEFORE), response.getLogs().getLogGroupsList());
            assertEquals(C1, response.getCursor());
            assertEquals("normal-prefix", response.getRequestId());
            assertEquals(C0, request.getCursor());
            assertEquals(compression, request.getCompression());
            replay.assertSameRequest(0, 1);
            replay.assertFinished();
        }
    }

    @Test
    public void strictServerErrorPreservesBothRequestIdsAndDoesNotRepeatFallback() throws Exception {
        try (Replay replay = new Replay("strict-client")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, mixed());
            replay.expect(CONSUME_LOGS, C0, error("normal-strict", 500, "InternalServerError", "invalid IO"));
            try {
                replay.client.consumeLogs(request());
                fail("strict storage error must propagate");
            } catch (LogException e) {
                assertEquals("InternalServerError", e.getErrorCode());
                assertEquals(500, e.getHttpCode());
                assertEquals("normal-strict", e.getRequestId());
                assertEquals("invalid IO", e.getErrorMessage());
                assertEquals(1, e.getSuppressed().length);
                LogException original = (LogException) e.getSuppressed()[0];
                assertEquals("raw-mixed", original.getRequestId());
                assertEquals("LogGroupList parse error", original.getErrorCode());
            }
            replay.assertSameRequest(0, 1);
            replay.assertFinished();
        }
    }

    @Test
    public void validProtobufPrefixWithIncompleteFrameCountFallsBackFromTheSameCursor() throws Exception {
        List<BasicHttpResponse> incomplete = Arrays.asList(
                original("raw-missing-second-frame", C3, raw(C0, BEFORE)),
                original("raw-missing-all-frames", C3),
                original("raw-unexpected-frame", C3, raw(C0, BEFORE)));
        incomplete.get(0).setHeader(X_TLS_COUNT, "2");
        incomplete.get(1).setHeader(X_TLS_COUNT, "1");
        incomplete.get(1).removeHeaders(ORIGINAL_DATA_TYPE);
        incomplete.get(2).setHeader(X_TLS_COUNT, "0");
        try (Replay replay = new Replay("incomplete-original-frames")) {
            for (BasicHttpResponse broken : incomplete) {
                replay.expect(CONSUME_ORIGIN_LOGS, C0, broken);
                replay.expect(CONSUME_LOGS, C0, ordinary("ordinary-prefix", C1, BEFORE));
            }
            for (int i = 0; i < incomplete.size(); i++) {
                ConsumeLogsResponse response = replay.client.consumeLogs(request());
                replay.consumed(response);
                assertEquals(C1, response.getCursor());
                assertEquals(Collections.singletonList("before"), sources(response.getLogs()));
                replay.assertSameRequest(2 * i, 2 * i + 1);
            }
            replay.assertFinished();
        }
    }

    @Test
    public void missingOriginalBodyWithPositiveCountFailsWithRequestId() throws Exception {
        BasicHttpResponse wire = original("raw-no-entity", C3);
        wire.setHeader(X_TLS_COUNT, "1");
        ConsumeLogsResponse response = new ConsumeLogsResponse(wire.getAllHeaders(), LZ4, true);
        try {
            response.deSerialize(null, ConsumeLogsResponse.class);
            fail("a missing body cannot fulfill a positive frame count");
        } catch (LogException failure) {
            assertEquals("raw-no-entity", failure.getRequestId());
            assertEquals("RawLogGroupListList parse error", failure.getErrorCode());
            assertNull(response.getLogs());
        }
    }

    @Test
    public void missingAlternateOriginalBodyWithPositiveCountReturnsDecodeError() throws Exception {
        BasicHttpResponse wire = original("raw-alternate-no-entity", C3);
        wire.setHeader(ORIGINAL_DATA_TYPE, "unknown");
        wire.setHeader(X_TLS_COUNT, "1");
        ConsumeLogsResponse response = new ConsumeLogsResponse(wire.getAllHeaders(), LZ4, true);
        try {
            response.deSerialize(null, ConsumeLogsResponse.class);
            fail("a missing original body cannot fulfill a positive count");
        } catch (LogException failure) {
            assertEquals("raw-alternate-no-entity", failure.getRequestId());
            assertEquals("RawLogGroupListList parse error", failure.getErrorCode());
        }
    }

    @Test
    public void singleValidOriginalFrameMayContainNoGroups() throws Exception {
        RawLog.RawLogGroupList empty = raw(C0);
        List<RawLog.RawLogGroupList> emptyFrames = Arrays.asList(empty,
                empty.toBuilder().setCompressType("LZ4").build(),
                empty.toBuilder().setCompressType("ZLIB")
                        .setData(ByteString.copyFrom(EncodeUtil.compressLog(new byte[0], ZLIB))).build());
        try (Replay replay = new Replay("original-frame-no-groups")) {
            for (RawLog.RawLogGroupList frame : emptyFrames) {
                replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-no-groups", C3, frame));
                ConsumeLogsResponse response = replay.client.consumeLogs(request());
                replay.consumed(response);
                assertEquals(1, response.getCount());
                assertTrue(sources(response.getLogs()).isEmpty());
                assertEquals(C3, response.getCursor());
                assertEquals("raw-no-groups", response.getRequestId());
            }
            replay.assertFinished();
        }
    }

    @Test
    public void legacyUncompressedFrameCanOmitLengthAndUseAnApproximateLogCount() throws Exception {
        RawLog.RawLogGroupList frame = raw(C0, BEFORE).toBuilder().clearOriginLen().setLogCount(7).build();
        try (Replay replay = new Replay("legacy-uncompressed-frame")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-legacy", C3, frame));
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            assertEquals(Collections.singletonList("before"), sources(response.getLogs()));
            assertEquals(C3, response.getCursor());
            replay.assertFinished();
        }
    }

    @Test
    public void conflictingFrameLengthOrEmptyLogCountFallsBackFromTheSameCursor() throws Exception {
        RawLog.RawLogGroupList nonEmpty = raw(C0, BEFORE);
        RawLog.RawLogGroupList empty = raw(C0);
        byte[] emptyGroup = logs(PutLogRequest.LogGroup.newBuilder().setSource("empty").build());
        List<RawLog.RawLogGroupList> contradictory = Arrays.asList(
                nonEmpty.toBuilder().setOriginLen(nonEmpty.getOriginLen() + 1).build(),
                empty.toBuilder().setLogCount(5).build(),
                empty.toBuilder().setCompressType("LZ4").setLogCount(5).build(),
                empty.toBuilder().setCompressType("ZLIB").setLogCount(5).setOriginLen(emptyGroup.length)
                        .setData(ByteString.copyFrom(EncodeUtil.compressLog(emptyGroup, ZLIB))).build());
        try (Replay replay = new Replay("contradictory-frames")) {
            for (int i = 0; i < contradictory.size(); i++) {
                replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-invalid", C3, contradictory.get(i)));
                replay.expect(CONSUME_LOGS, C0, ordinary("ordinary-recovery", C1, AFTER));
                ConsumeLogsResponse response = replay.client.consumeLogs(request());
                assertEquals("ordinary-recovery", response.getRequestId());
                assertEquals(Collections.singletonList("after"), sources(response.getLogs()));
                assertEquals(C1, response.getCursor());
                replay.assertSameRequest(2 * i, 2 * i + 1);
            }
            replay.assertFinished();
        }
    }

    @Test
    public void unknownOriginalTypeKeepsItsExistingDecoding() throws Exception {
        try (Replay replay = new Replay("original-unknown-type")) {
            BasicHttpResponse wire = original("raw-unknown", C3, raw(C0, BEFORE));
            wire.setHeader(ORIGINAL_DATA_TYPE, "unknown");
            wire.setHeader(X_TLS_COUNT, "2");
            replay.expect(CONSUME_ORIGIN_LOGS, C0, wire);
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            replay.consumed(response);
            assertEquals(Collections.singletonList("before"), sources(response.getLogs()));
            assertEquals(2, response.getCount());
            assertEquals(C3, response.getCursor());
            replay.assertFinished();
        }
    }

    @Test
    public void originalResponseDecoderRejectsInvalidProtobufInsteadOfReturningPartialSuccess() throws Exception {
        BasicHttpResponse wire = mixed();
        ConsumeLogsResponse response = new ConsumeLogsResponse(wire.getAllHeaders(), LZ4, true);
        try {
            response.deSerialize(EntityUtils.toByteArray(wire.getEntity()), ConsumeLogsResponse.class);
            fail("raw response must fail as a whole");
        } catch (LogException e) {
            assertEquals("raw-mixed", e.getRequestId());
            assertEquals("LogGroupList parse error", e.getErrorCode());
            assertNull(response.getLogs());
        }
    }

    @Test
    public void decompressionErrorUsesTheSameFallback() throws Exception {
        RawLog.RawLogGroupList corrupt = bad().toBuilder().setCompressType("LZ4")
                .setOriginLen(100).build();
        try (Replay replay = new Replay("decompress")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-lz4", C3, corrupt));
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-lz4", C3, AFTER));
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            replay.consumed(response);
            assertEquals(Collections.singletonList("after"), sources(response.getLogs()));
            replay.assertSameRequest(0, 1);
            replay.assertFinished();
        }
    }

    @Test(timeout = 5000)
    public void truncatedOriginalZlibFailsPromptlyAndUsesOriginalRequestForFallback() throws Exception {
        byte[] payload = logs(AFTER);
        byte[] compressed = EncodeUtil.compressLog(payload, ZLIB);
        byte[] truncated = Arrays.copyOf(compressed, compressed.length - 1);
        RawLog.RawLogGroupList block = bad().toBuilder().setCompressType("ZLIB").setOriginLen(payload.length)
                .setData(ByteString.copyFrom(truncated)).build();
        try (Replay replay = new Replay("truncated-zlib")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-zlib", C3, block));
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-zlib", C3, AFTER));
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            replay.consumed(response);
            assertEquals(Collections.singletonList("after"), sources(response.getLogs()));
            replay.assertSameRequest(0, 1);
            replay.assertFinished();
        }
    }

    @Test
    public void interruptionPreventsStartingTheFallbackRequest() throws Exception {
        try (Replay replay = new Replay("client-interrupt")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, mixed());
            replay.interruptAfterResponse = true;
            try {
                replay.client.consumeLogs(request());
                fail("interrupted call must not return a partial batch");
            } catch (LogException e) {
                assertEquals("raw-mixed", e.getRequestId());
                assertTrue(Thread.currentThread().isInterrupted());
            } finally {
                Thread.interrupted();
            }
            replay.assertFinished();
        }
    }

    @Test
    public void onlyOriginalDecodeFailuresCanTriggerFallback() throws Exception {
        try (Replay replay = new Replay("no-fallback")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, error("original-denied", 403, "AccessDenied", "denied"));
            ConsumeLogsRequest request = request();
            try {
                replay.client.consumeLogs(request);
                fail("original HTTP error must propagate");
            } catch (LogException e) {
                assertEquals(403, e.getHttpCode());
                assertEquals("original-denied", e.getRequestId());
                assertEquals(0, e.getSuppressed().length);
            }

            BasicHttpResponse invalidOrdinary = binary("normal-bad-protobuf", C3, 1, false,
                    new byte[]{10, 5, 1});
            invalidOrdinary.setHeader(TLS_ORIGINAL_HEADER, "false");
            replay.expect(CONSUME_ORIGIN_LOGS, C0, invalidOrdinary);
            request.setCompression("none");
            try {
                replay.client.consumeLogs(request);
                fail("ordinary-format response must fail directly");
            } catch (LogException e) {
                assertEquals("LogGroupList parse error", e.getErrorCode());
                assertEquals("normal-bad-protobuf", e.getRequestId());
                assertEquals(0, e.getSuppressed().length);
            }
            replay.assertFinished();
        }
    }

    @Test
    public void validOriginalDataRestoresAllExtendFieldsAndKeepsExistingValues() throws Exception {
        List<PutLogRequest.LogTag> existingTags = Arrays.asList(
                tag(CLIENT_IP, "existing"),
                tag("x-dup", "one"),
                tag("x-dup", "two"),
                tag("x-collide-empty", ""));
        PutLogRequest.LogGroup alreadyTagged = BEFORE.toBuilder()
                .addAllLogTags(existingTags).build();
        RawLog.RawLogGroupList tagged = raw(C0, alreadyTagged, AFTER).toBuilder()
                .putExtendFields(CLIENT_IP, "192.0.2.10")
                .putExtendFields(RECEIVE_TIME, "1700000000001")
                .putExtendFields("x-custom-key", "custom-value")
                .putExtendFields("x-empty-new", "")
                .putExtendFields("x-collide-empty", "server")
                .putExtendFields("x-dup", "server-dup")
                .build();
        try (Replay replay = new Replay("all-extend-fields")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-tags", C3, tagged));
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            replay.consumed(response);
            List<PutLogRequest.LogGroup> groups = response.getLogs().getLogGroupsList();

            // Existing tags keep their exact values, order and duplicates; only new keys are appended.
            List<PutLogRequest.LogTag> firstTags = groups.get(0).getLogTagsList();
            assertEquals(existingTags, firstTags.subList(0, existingTags.size()));
            assertTagsIgnoreOrder(Arrays.asList(
                    tag(RECEIVE_TIME, "1700000000001"),
                    tag("x-custom-key", "custom-value"),
                    tag("x-empty-new", "")),
                    firstTags.subList(existingTags.size(), firstTags.size()));

            // The same frame map is applied independently to every group, including empty values.
            assertTagsIgnoreOrder(Arrays.asList(
                    tag(CLIENT_IP, "192.0.2.10"),
                    tag(RECEIVE_TIME, "1700000000001"),
                    tag("x-custom-key", "custom-value"),
                    tag("x-empty-new", ""),
                    tag("x-collide-empty", "server"),
                    tag("x-dup", "server-dup")),
                    groups.get(1).getLogTagsList());
            assertEquals("raw-tags", response.getRequestId());
            replay.assertFinished();
        }
    }

    @Test
    public void arbitraryMapKeysAreAddedAndStayWithinTheirOwnFrame() throws Exception {
        RawLog.RawLogGroupList first = raw(C0, BEFORE).toBuilder()
                .putExtendFields("zone", "zone-a")
                .putExtendFields(RECEIVE_TIME, "1700000000001")
                .build();
        RawLog.RawLogGroupList second = raw(C2, AFTER).toBuilder()
                .putExtendFields("frame-only", "second")
                .build();
        try (Replay replay = new Replay("all-map-keys-frames")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-tags-frames", C3, first, second));
            ConsumeLogsResponse response = replay.client.consumeLogs(request());
            replay.consumed(response);
            List<PutLogRequest.LogGroup> groups = response.getLogs().getLogGroupsList();
            assertEquals(2, groups.size());
            assertTagsIgnoreOrder(Arrays.asList(
                    tag("zone", "zone-a"),
                    tag(RECEIVE_TIME, "1700000000001")),
                    groups.get(0).getLogTagsList());
            assertTagsIgnoreOrder(Collections.singletonList(tag("frame-only", "second")),
                    groups.get(1).getLogTagsList());
            replay.assertFinished();
        }
    }

    @Test
    public void workerRetriesFailedCallbackAndRestartsAtLastConfirmedCheckpoint() throws Exception {
        try (Replay replay = new Replay("worker-restart")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, mixed());
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-prefix", C1, BEFORE));
            replay.expect(CONSUME_ORIGIN_LOGS, C1, original("raw-strict", C3, bad(), raw(C2, AFTER)));
            replay.expect(CONSUME_LOGS, C1, error("normal-strict", 500, "InternalServerError", "invalid IO"));

            AtomicBoolean failOnce = new AtomicBoolean(true);
            try (Worker first = new Worker(replay, (topic, shard, logs) -> {
                assertEquals(TOPIC, topic);
                assertEquals(2, shard);
                replay.callback(logs, !failOnce.get());
                if (failOnce.getAndSet(false)) {
                    throw new IllegalStateException("mock callback failure");
                }
            })) {
                first.step(ConsumerStatus.READY_TO_FETCH);
                first.step(ConsumerStatus.READY_TO_CONSUME);
                first.step(ConsumerStatus.READY_TO_CONSUME);
                assertTrue(replay.checkpoints.isEmpty());
                first.step(ConsumerStatus.READY_TO_FETCH);
                first.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertEquals(Collections.singletonList(C1), replay.checkpoints);

            replay.expect(CONSUME_ORIGIN_LOGS, C1, original("raw-resume", C3, bad(), raw(C2, AFTER)));
            replay.expect(CONSUME_LOGS, C1, ordinary("normal-resume", C3, AFTER));
            replay.expect(CONSUME_ORIGIN_LOGS, C3, original("raw-empty", C3));
            try (Worker resumed = new Worker(replay, (topic, shard, logs) -> replay.callback(logs, true))) {
                resumed.step(ConsumerStatus.READY_TO_FETCH);
                resumed.step(ConsumerStatus.READY_TO_CONSUME);
                resumed.step(ConsumerStatus.READY_TO_FETCH);
                resumed.step(ConsumerStatus.READY_TO_CONSUME);
                resumed.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertEquals(Arrays.asList(C1, C3), replay.checkpoints);
            assertEquals(Arrays.asList("before:false", "before:true", "after:true"), replay.callbacks);
            replay.assertFinished();
        }
    }

    @Test
    public void stoppingWorkerDoesNotCheckpointFallbackBatchWithoutCallingProcessor() throws Exception {
        try (Replay replay = new Replay("worker-stop")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-before", C1, raw(C0, BEFORE)));
            replay.expect(CONSUME_ORIGIN_LOGS, C1, original("raw-after", C3, bad(), raw(C2, AFTER)));
            replay.expect(CONSUME_LOGS, C1, ordinary("normal-after", C3, AFTER));
            try (Worker worker = new Worker(replay, (topic, shard, logs) -> replay.callback(logs, true))) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                assertTrue(worker.worker.stop());
                worker.step(ConsumerStatus.READY_TO_CONSUME);
            }
            assertEquals(Collections.singletonList("before:true"), replay.callbacks);
            assertEquals(Collections.singletonList(C1), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void forceStoppedProcessorCannotConfirmInterruptedBatch() throws Exception {
        try (Replay replay = new Replay("worker-force-stop");
             InFlight worker = new InFlight(replay, 1, false)) {
            worker.start();
            worker.owner.stop();

            assertTrue("second callback did not experience forced cancellation", worker.interrupted.get());
            assertEquals(Arrays.asList("before:true", "after:false"), replay.callbacks);
            assertEquals(Collections.singletonList(C1), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void gracefulStopConfirmsTheCallbackThatCompletesDuringDrain() throws Exception {
        try (Replay replay = new Replay("worker-graceful-stop");
             InFlight worker = new InFlight(replay, 5, false)) {
            worker.start();
            LogConsumer shard = worker.currentShard();
            FutureTask<Void> stopping = new FutureTask<>(() -> {
                worker.owner.stop();
                return null;
            });
            new Thread(stopping).start();
            try {
                waitForTaskAdmissionToClose(shard);
            } finally {
                worker.release.countDown();
            }
            stopping.get(8, TimeUnit.SECONDS);
            assertFalse(worker.interrupted.get());
            assertEquals(Arrays.asList("before:true", "after:true"), replay.callbacks);
            assertEquals(Collections.singletonList(C3), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void revokedWorkerCannotSendItsQueuedCheckpointAfterAReplacementCommits() throws Exception {
        try (Replay replay = new Replay("worker-rebalance");
             InFlight worker = new InFlight(replay, 5, false)) {
            worker.start();
            LogConsumer shard = worker.currentShard();
            CheckpointTracker tracker = (CheckpointTracker) field(shard, "checkpointTracker");
            ScheduledExecutorService executor = (ScheduledExecutorService) field(tracker, "executorService");
            Future<?> queued;
            synchronized (field(tracker, "uploadLock")) {
                CountDownLatch waitingToUpload = new CountDownLatch(1);
                queued = executor.submit(() -> {
                    waitingToUpload.countDown();
                    tracker.uploadCheckpoint();
                    return null;
                });
                assertTrue(waitingToUpload.await(3, TimeUnit.SECONDS));

                replay.revoke();
                waitForTaskAdmissionToClose(shard);
                ConsumerConfig replacementConfig = workerConfig();
                replacementConfig.setOrigin(false);
                replacementConfig.setConsumerName("replacement-consumer");
                replay.expect(CONSUME_LOGS, C0, "replacement-consumer",
                        ordinary("replacement", C3, group("replacement")));
                try (Worker replacement = new Worker(replay,
                        (topic, id, logs) -> replay.callback(logs, true), replacementConfig)) {
                    replacement.step(ConsumerStatus.READY_TO_FETCH);
                    replacement.step(ConsumerStatus.READY_TO_CONSUME);
                    replacement.step(ConsumerStatus.READY_TO_FETCH);
                }
                assertEquals(Collections.singletonList(C3), replay.checkpoints);
            }
            queued.get(3, TimeUnit.SECONDS);
            worker.release.countDown();
            worker.owner.stop();

            assertFalse(worker.interrupted.get());
            assertEquals(Arrays.asList("before:true", "replacement:true", "after:true"), replay.callbacks);
            assertEquals(Collections.singletonList(C3), replay.checkpoints);
            assertEquals(C3, replay.storedCheckpoint);
            replay.assertFinished();
        }
    }

    @Test
    public void timeoutAndLateExitStillCannotConfirmInterruptedBatch() throws Exception {
        try (Replay replay = new Replay("worker-timeout");
             InFlight worker = new InFlight(replay, 1, true)) {
            worker.start();
            try {
                worker.owner.stop();
                fail("the processor is still running");
            } catch (IllegalStateException e) {
                assertTrue(e.getMessage().contains("still running"));
            }
            assertTrue(worker.interrupted.get());
            assertEquals(Collections.singletonList("before:true"), replay.callbacks);

            worker.release.countDown();
            assertTrue(worker.owner.executor.awaitTermination(5, TimeUnit.SECONDS));
            worker.owner.stop();
            assertEquals(Arrays.asList("before:true", "after:false"), replay.callbacks);
            assertEquals(Collections.singletonList(C1), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void emptyFallbackAdvanceIsCommittedAndRestoredWithoutACallback() throws Exception {
        try (Replay replay = new Replay("worker-empty-fallback")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0,
                    original("raw-all-bad", C3, bad().toBuilder().setCursor(C0).build()));
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-skip-all", C3));
            try (Worker worker = new Worker(replay, (topic, shard, logs) -> fail("empty page called processor"))) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
            }

            assertEquals(Collections.singletonList(C3), replay.checkpoints);
            replay.assertSameRequest(0, 1);
            replay.expect(CONSUME_ORIGIN_LOGS, C3, original("raw-eof", C3));
            try (Worker restored = new Worker(replay, (topic, shard, logs) -> fail("EOF called processor"))) {
                restored.step(ConsumerStatus.READY_TO_FETCH);
                restored.step(ConsumerStatus.READY_TO_CONSUME);
                restored.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertEquals(Collections.singletonList(C3), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void emptyOriginalFramesAdvanceCheckpointWithoutACallback() throws Exception {
        for (boolean includeDataType : new boolean[]{false, true}) {
            try (Replay replay = new Replay("worker-empty-raw-frame")) {
                BasicHttpResponse wire = original("raw-no-groups", C1, raw(C0));
                if (!includeDataType) {
                    wire.removeHeaders(ORIGINAL_DATA_TYPE);
                }
                replay.expect(CONSUME_ORIGIN_LOGS, C0, wire);
                try (Worker worker = new Worker(replay, (topic, shard, logs) -> fail("empty frame called processor"))) {
                    worker.step(ConsumerStatus.READY_TO_FETCH);
                    worker.step(ConsumerStatus.READY_TO_CONSUME);
                    worker.step(ConsumerStatus.READY_TO_FETCH);
                }
                assertEquals(Collections.singletonList(C1), replay.checkpoints);
                replay.assertFinished();
            }
        }
    }

    @Test
    public void contradictoryOriginalFrameCannotCommitItsCursorAfterFallbackFails() throws Exception {
        RawLog.RawLogGroupList broken = raw(C0).toBuilder().setOriginLen(32).setLogCount(5).build();
        try (Replay replay = new Replay("worker-conflicting-original-metadata")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-invalid", C3, broken));
            replay.expect(CONSUME_LOGS, C0, error("normal-strict", 500, "InternalServerError", "invalid IO"));
            try (Worker worker = new Worker(replay, (topic, shard, logs) -> fail("bad page called processor"))) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_FETCH);
            }
            replay.assertSameRequest(0, 1);
            assertTrue(replay.checkpoints.isEmpty());
            assertEquals(C0, replay.storedCheckpoint);
            replay.assertFinished();
        }
    }

    @Test
    public void ordinaryEmptyResponseWithoutCompressedBodyKeepsCursorAndCount() throws Exception {
        BasicHttpResponse wire = binary("normal-empty-body", C1, 0, false, new byte[0]);
        for (byte[] data : new byte[][]{null, new byte[0]}) {
            ConsumeLogsResponse response = new ConsumeLogsResponse(wire.getAllHeaders(), ZLIB, false)
                    .deSerialize(data, ConsumeLogsResponse.class);
            assertEquals(C1, response.getCursor());
            assertEquals(0, response.getCount());
            assertTrue(response.getLogs() == null || response.getLogs().getLogGroupsCount() == 0);
        }
    }

    @Test
    public void malformedAndMissingOrdinaryGroupsDoNotAdvanceCheckpoint() throws Exception {
        try (Replay replay = new Replay("worker-invalid-ordinary-page")) {
            ConsumerConfig config = workerConfig();
            config.setOrigin(false);
            config.setCompressType(ZLIB);
            replay.expect(CONSUME_LOGS, C0, binary("normal-invalid", C3, 0, false, new byte[]{1, 2, 3}));
            BasicHttpResponse missing = ordinary("normal-missing-groups", C3, ZLIB);
            missing.setHeader(X_TLS_COUNT, "1");
            replay.expect(CONSUME_LOGS, C0, missing);
            BasicHttpResponse undercount = ordinary("normal-undercount", C3, ZLIB, BEFORE);
            undercount.setHeader(X_TLS_COUNT, "0");
            replay.expect(CONSUME_LOGS, C0, undercount);
            BasicHttpResponse overcount = ordinary("normal-overcount", C3, ZLIB, BEFORE);
            overcount.setHeader(X_TLS_COUNT, "2");
            replay.expect(CONSUME_LOGS, C0, overcount);
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-empty", C1, ZLIB));
            try (Worker worker = new Worker(replay, (topic, shard, logs) -> fail("empty page called processor"),
                    config)) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertEquals(Collections.singletonList(C1), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void ordinaryEmptyPagesOnlyCheckpointWhenTheirCursorAdvances() throws Exception {
        try (Replay replay = new Replay("worker-ordinary-empty")) {
            ConsumerConfig config = workerConfig();
            config.setOrigin(false);
            replay.expect(CONSUME_LOGS, C0, ordinary("normal-eof", C0));
            try (Worker worker = new Worker(replay,
                    (topic, shard, logs) -> fail("EOF called processor"), config)) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertTrue("ordinary EOF must not rewrite the checkpoint", replay.checkpoints.isEmpty());

            replay.expect(CONSUME_LOGS, C0, ordinary("normal-filtered", C1));
            try (Worker worker = new Worker(replay,
                    (topic, shard, logs) -> fail("empty page called processor"), config)) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
            }
            assertEquals(Collections.singletonList(C1), replay.checkpoints);
            replay.assertFinished();
        }
    }

    @Test
    public void heartbeatExpiryDiscardsPendingCheckpointBeforeRestart() throws Exception {
        try (Replay replay = new Replay("worker-heartbeat-expired")) {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-before", C1, raw(C0, BEFORE)));
            replay.expect(CONSUME_ORIGIN_LOGS, C1,
                    error("expired", 400, "ConsumerHeartbeatExpired", "Consumer's heartbeat is out of data"));
            try (Worker worker = new Worker(replay, (topic, shard, logs) -> replay.callback(logs, true))) {
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.READY_TO_CONSUME);
                worker.step(ConsumerStatus.READY_TO_FETCH);
                worker.step(ConsumerStatus.WAIT_FOR_RESTART);
            }

            assertEquals(Collections.singletonList("before:true"), replay.callbacks);
            assertTrue("an expired owner cannot send its pending checkpoint", replay.checkpoints.isEmpty());
            replay.assertFinished();
        }
    }

    private static void waitForTaskAdmissionToClose(LogConsumer shard) throws Exception {
        Object lock = field(shard, "taskLifecycleLock");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (System.nanoTime() < deadline) {
            synchronized (lock) {
                if (Boolean.TRUE.equals(field(shard, "taskAdmissionClosed"))) {
                    return;
                }
            }
            Thread.sleep(1);
        }
        fail("shard task admission did not close");
    }

    private static ConsumeLogsRequest request() {
        ConsumeLogsRequest request = new ConsumeLogsRequest();
        request.setTopicId(TOPIC);
        request.setShardId(2);
        request.setCursor(C0);
        request.setEndCursor("cursor-end");
        request.setLogGroupCount(10);
        request.setLogCount(7);
        request.setSize(2048);
        request.setCompression(LZ4);
        request.setConsumerGroupName(GROUP);
        request.setConsumerName(CONSUMER);
        request.setOrigin(true);
        return request;
    }

    private static BasicHttpResponse mixed() {
        return original("raw-mixed", C3, raw(C0, BEFORE), bad(), raw(C2, AFTER));
    }

    private static RawLog.RawLogGroupList raw(String cursor, PutLogRequest.LogGroup... groups) {
        byte[] data = logs(groups);
        return RawLog.RawLogGroupList.newBuilder()
                .setData(ByteString.copyFrom(data)).setOriginLen(data.length)
                .setCompressType("NONE").setCursor(cursor).setLogCount(groups.length).build();
    }

    private static RawLog.RawLogGroupList bad() {
        return RawLog.RawLogGroupList.newBuilder()
                .setData(ByteString.copyFrom(new byte[]{10, 5, 1})).setOriginLen(3)
                .setCompressType("NONE").setCursor(C1).setLogCount(1).build();
    }

    private static byte[] logs(PutLogRequest.LogGroup... groups) {
        return PutLogRequest.LogGroupList.newBuilder().addAllLogGroups(Arrays.asList(groups)).build().toByteArray();
    }

    private static BasicHttpResponse original(String requestId, String cursor, RawLog.RawLogGroupList... blocks) {
        byte[] data = RawLog.RawLogGroupListList.newBuilder()
                .addAllRawLogGroupLists(Arrays.asList(blocks)).build().toByteArray();
        return binary(requestId, cursor, blocks.length, true, data);
    }

    private static BasicHttpResponse ordinary(String requestId, String cursor, PutLogRequest.LogGroup... groups) {
        return ordinary(requestId, cursor, LZ4, groups);
    }

    private static BasicHttpResponse ordinary(String requestId, String cursor, String compression,
                                              PutLogRequest.LogGroup... groups) {
        byte[] data = logs(groups);
        BasicHttpResponse response = binary(requestId, cursor, groups.length, false, EncodeUtil.compressLog(data, compression));
        response.setHeader(X_TLS_BODY_RAW_SIZE, Integer.toString(data.length));
        return response;
    }

    private static BasicHttpResponse binary(String requestId, String cursor, int count, boolean original, byte[] body) {
        BasicHttpResponse response = response(200, requestId, body);
        response.setHeader(X_TLS_CURSOR, cursor);
        response.setHeader(X_TLS_COUNT, Integer.toString(count));
        response.setHeader(X_TLS_BODY_RAW_SIZE, Integer.toString(body.length));
        if (original) {
            response.setHeader(TLS_ORIGINAL_HEADER, "true");
            response.setHeader(ORIGINAL_DATA_TYPE, "PB");
        }
        return response;
    }

    private static BasicHttpResponse error(String requestId, int code, String error, String message) {
        return json(code, requestId, new JSONObject().fluentPut("ErrorCode", error).fluentPut("ErrorMessage", message));
    }

    private static BasicHttpResponse json(int code, String requestId, JSONObject json) {
        return response(code, requestId, json.toJSONString().getBytes(StandardCharsets.UTF_8));
    }

    private static BasicHttpResponse response(int code, String requestId, byte[] body) {
        BasicHttpResponse response = new BasicHttpResponse(HttpVersion.HTTP_1_1, code, "mock");
        response.setHeader(X_TLS_REQUESTID, requestId);
        response.setEntity(new ByteArrayEntity(body));
        return response;
    }

    private static PutLogRequest.LogGroup group(String source) {
        return PutLogRequest.LogGroup.newBuilder().setSource(source)
                .addLogs(PutLogRequest.Log.newBuilder().setTime(1700000000)).build();
    }

    private static PutLogRequest.LogTag tag(String key, String value) {
        return PutLogRequest.LogTag.newBuilder().setKey(key).setValue(value).build();
    }

    private static void assertTagsIgnoreOrder(List<PutLogRequest.LogTag> expected,
                                               List<PutLogRequest.LogTag> actual) {
        Comparator<PutLogRequest.LogTag> byKeyThenValue = Comparator
                .comparing(PutLogRequest.LogTag::getKey)
                .thenComparing(PutLogRequest.LogTag::getValue);
        List<PutLogRequest.LogTag> expectedSorted = new ArrayList<>(expected);
        List<PutLogRequest.LogTag> actualSorted = new ArrayList<>(actual);
        expectedSorted.sort(byKeyThenValue);
        actualSorted.sort(byKeyThenValue);
        assertEquals(expectedSorted, actualSorted);
    }

    private static List<String> sources(PutLogRequest.LogGroupList logs) {
        return logs.getLogGroupsList().stream().map(PutLogRequest.LogGroup::getSource).collect(Collectors.toList());
    }

    private static void singleAttempt(ClientConfig config) {
        RetryPolicy retryPolicy = RetryPolicy.defaultPolicy();
        retryPolicy.setMaxAttempts(1);
        config.setRetryPolicy(retryPolicy);
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static String value(Header header) {
        return header == null ? null : header.getValue();
    }

    private static ConsumerConfig workerConfig() throws Exception {
        ConsumerConfig config = new ConsumerConfig("https://tls.local.validation", "cn-beijing",
                UUID.randomUUID().toString(), UUID.randomUUID().toString());
        config.setProjectID("mock-project");
        config.setTopicIDList(Collections.singletonList(TOPIC));
        config.setConsumerGroupName(GROUP);
        config.setConsumerName(CONSUMER);
        config.setFlushCheckpointIntervalInSecond(300);
        config.setStopTimeout(3);
        singleAttempt(config.getClientConfig());
        return config;
    }

    private static final class Worker implements AutoCloseable {
        final ConsumerImpl owner;
        final LogConsumer worker;

        Worker(Replay replay, LogProcessor processor) throws Exception {
            this(replay, processor, workerConfig());
        }

        Worker(Replay replay, LogProcessor processor, ConsumerConfig config) throws Exception {
            owner = new ConsumerImpl(config, processor);
            owner.tlsClient.setHttpClient(replay.transport);
            owner.executor = Executors.newSingleThreadExecutor();
            worker = new LogConsumer(owner, new ConsumeShard(TOPIC, 2));
        }

        void step(ConsumerStatus status) throws Exception {
            boolean initializing = worker.loadStatus() == ConsumerStatus.PENDING;
            worker.run();
            owner.executor.submit(() -> { }).get(5, TimeUnit.SECONDS);
            assertEquals(status, worker.loadStatus());
            if (initializing) {
                // Let the initial empty flush finish before the first fetch. Later flushes are
                // driven by worker.stop(), so assertions do not depend on timer scheduling.
                Object tracker = field(worker, "checkpointTracker");
                ((ScheduledExecutorService) field(tracker, "executorService"))
                        .submit(() -> { }).get(5, TimeUnit.SECONDS);
            }
        }

        @Override
        public void close() throws Exception {
            try {
                assertTrue(worker.stop());
            } finally {
                owner.executor.shutdownNow();
                owner.tlsClient.close();
            }
        }
    }

    private static final class InFlight implements AutoCloseable {
        final ConsumerImpl owner;
        final CountDownLatch processing = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicBoolean interrupted = new AtomicBoolean();

        InFlight(Replay replay, int stopTimeout, boolean ignoreInterrupt) throws Exception {
            replay.expect(CONSUME_ORIGIN_LOGS, C0, original("raw-before", C1, raw(C0, BEFORE)));
            replay.expect(CONSUME_ORIGIN_LOGS, C1, original("raw-after", C3, bad(), raw(C2, AFTER)));
            replay.expect(CONSUME_LOGS, C1, ordinary("normal-after", C3, AFTER));

            ConsumerConfig config = workerConfig();
            config.setStopTimeout(stopTimeout);
            config.setHeartbeatIntervalInSecond(1);
            config.setDataFetchIntervalInMillisecond(1);
            owner = new ConsumerImpl(config, (topic, shard, logs) -> {
                if (sources(logs).equals(Collections.singletonList("before"))) {
                    replay.callback(logs, true);
                    return;
                }
                processing.countDown();
                while (true) {
                    try {
                        release.await();
                        break;
                    } catch (InterruptedException e) {
                        interrupted.set(true);
                        if (!ignoreInterrupt) {
                            break;
                        }
                    }
                }
                replay.callback(logs, !interrupted.get());
            });
            owner.tlsClient.setHttpClient(replay.transport);
        }

        void start() throws Exception {
            owner.start();
            assertTrue("second callback did not enter", processing.await(5, TimeUnit.SECONDS));
        }

        LogConsumer currentShard() throws Exception {
            Map<?, ?> workers = (Map<?, ?>) field(owner, "workerMap");
            assertEquals(1, workers.size());
            return (LogConsumer) workers.values().iterator().next();
        }

        @Override
        public void close() {
            release.countDown();
            owner.stop();
        }
    }

    private static final class Replay implements AutoCloseable {
        final String name;
        final HttpClient transport;
        final TLSLogClient client;
        final Deque<Reply> replies = new ArrayDeque<>();
        final List<Map<String, Object>> consumes = new ArrayList<>();
        final List<Map<String, Object>> events = new ArrayList<>();
        final List<String> checkpoints = new ArrayList<>();
        final List<String> callbacks = new ArrayList<>();
        String storedCheckpoint = C0;
        boolean interruptAfterResponse;
        boolean assigned = true;

        Replay(String name) throws Exception {
            this.name = name;
            ClientConnectionManager connectionManager = (ClientConnectionManager) Proxy.newProxyInstance(
                    ClientConnectionManager.class.getClassLoader(), new Class<?>[]{ClientConnectionManager.class},
                    (proxy, method, args) -> {
                        assertEquals("shutdown", method.getName());
                        return null;
                    });
            transport = (HttpClient) Proxy.newProxyInstance(HttpClient.class.getClassLoader(),
                    new Class<?>[]{HttpClient.class}, (proxy, method, args) -> {
                        if ("getConnectionManager".equals(method.getName())) {
                            return connectionManager;
                        }
                        assertEquals("execute", method.getName());
                        return execute((HttpUriRequest) args[0]);
                    });
            ClientConfig config = new ClientConfig("https://tls.local.validation", "cn-beijing",
                    UUID.randomUUID().toString(), UUID.randomUUID().toString());
            singleAttempt(config);
            client = ClientBuilder.newClient(config);
            client.setHttpClient(transport);
        }

        synchronized void expect(String route, String cursor, BasicHttpResponse response) {
            expect(route, cursor, CONSUMER, response);
        }

        synchronized void expect(String route, String cursor, String consumer, BasicHttpResponse response) {
            replies.add(new Reply(route, cursor, consumer, response));
        }

        synchronized void revoke() {
            assigned = false;
        }

        synchronized BasicHttpResponse execute(HttpUriRequest request) throws IOException {
            String route = request.getURI().getPath();
            JSONObject body = JSON.parseObject(EntityUtils.toString(
                    ((HttpEntityEnclosingRequest) request).getEntity(), StandardCharsets.UTF_8));
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("route", route);
            event.put("method", request.getMethod());
            event.put("body", body);
            events.add(event);
            if (DESCRIBE_CONSUMER_GROUPS.equals(route)) {
                JSONObject group = new JSONObject().fluentPut(CONSUMER_GROUP_NAME, GROUP);
                return json(200, "describe-groups",
                        new JSONObject().fluentPut(CONSUMER_GROUPS, Collections.singletonList(group)));
            }
            if (CONSUMER_HEARTBEAT.equals(route)) {
                JSONObject shard = new JSONObject().fluentPut(TOPIC_ID_UPPERCASE, TOPIC)
                        .fluentPut(SHARD_ID_UPPERCASE, 2);
                return json(200, "heartbeat",
                        new JSONObject().fluentPut(SHARDS, assigned ? Collections.singletonList(shard) : Collections.emptyList()));
            }
            if (DESCRIBE_CHECKPOINT.equals(route)) {
                event.put("storedCheckpoint", storedCheckpoint);
                return json(200, "describe-checkpoint", new JSONObject().fluentPut(CHECKPOINT, storedCheckpoint));
            }
            if (MODIFY_CHECKPOINT.equals(route)) {
                storedCheckpoint = body.getString(CHECKPOINT);
                assertNotNull(storedCheckpoint);
                checkpoints.add(storedCheckpoint);
                return json(200, "modify-checkpoint", new JSONObject());
            }
            Map<String, String> query = URLEncodedUtils.parse(request.getURI(), StandardCharsets.UTF_8).stream()
                    .collect(Collectors.toMap(parameter -> parameter.getName(), parameter -> parameter.getValue()));
            event.put("query", query);
            event.put("group", value(request.getFirstHeader(CONSUMER_GROUP_NAME)));
            event.put("consumer", value(request.getFirstHeader(CONSUMER_NAME)));
            consumes.add(event);

            assertEquals("GET", request.getMethod());
            assertEquals(TOPIC, query.get(TOPIC_ID));
            assertEquals("2", query.get(SHARD_ID));
            assertEquals(GROUP, event.get("group"));
            Reply next = replies.poll();
            assertNotNull("unexpected request " + route, next);
            assertEquals(next.route, route);
            assertEquals(next.consumer, event.get("consumer"));
            assertEquals(next.cursor, body.getString(CURSOR));
            BasicHttpResponse response = next.response;
            event.put("status", response.getStatusLine().getStatusCode());
            event.put("responseRequestId", value(response.getFirstHeader(X_TLS_REQUESTID)));
            event.put("responseCursor", value(response.getFirstHeader(X_TLS_CURSOR)));
            event.put("responseCount", value(response.getFirstHeader(X_TLS_COUNT)));
            if (interruptAfterResponse) {
                Thread.currentThread().interrupt();
            }
            return response;
        }

        synchronized void callback(PutLogRequest.LogGroupList logs, boolean success) {
            List<String> groups = sources(logs);
            callbacks.add(String.join(",", groups) + ":" + success);
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("callback", groups);
            event.put("success", success);
            events.add(event);
        }

        synchronized void consumed(ConsumeLogsResponse response) {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("returnedGroups", sources(response.getLogs()));
            event.put("returnedCursor", response.getCursor());
            event.put("returnedRequestId", response.getRequestId());
            events.add(event);
        }

        void assertSameRequest(int rawIndex, int fallbackIndex) {
            for (String key : Arrays.asList("method", "body", "query", "group", "consumer")) {
                assertEquals(key, consumes.get(rawIndex).get(key), consumes.get(fallbackIndex).get(key));
            }
        }

        void assertFinished() {
            assertTrue("expected consumes remaining: " + replies.size(), replies.isEmpty());
        }

        @Override
        public void close() throws Exception {
            client.close();
            String directory = System.getProperty("tls.consumer.trace.dir");
            if (directory != null) {
                Path path = Paths.get(directory);
                Files.createDirectories(path);
                Files.write(path.resolve(name + ".json"),
                        JSON.toJSONString(events, true).getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private static final class Reply {
        final String route;
        final String cursor;
        final String consumer;
        final BasicHttpResponse response;

        Reply(String route, String cursor, String consumer, BasicHttpResponse response) {
            this.route = route;
            this.cursor = cursor;
            this.consumer = consumer;
            this.response = response;
        }
    }
}
