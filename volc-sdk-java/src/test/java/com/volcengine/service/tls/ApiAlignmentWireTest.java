package com.volcengine.service.tls;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.KeyValueInfo;
import com.volcengine.model.tls.ValueInfo;
import com.volcengine.model.tls.WebhookIntegrationInfo;
import com.volcengine.model.tls.LogItem;
import com.volcengine.model.tls.LogBackFlowETLTaskInfo;
import com.volcengine.model.tls.LogBackFlowTaskSource;
import com.volcengine.model.tls.LogBackFlowTaskTopicSource;
import com.volcengine.model.tls.LogBackFlowQueryField;
import com.volcengine.model.tls.LogBackFlowQueryFilter;
import com.volcengine.model.tls.LogBackFlowQueryParams;
import com.volcengine.model.tls.LogBackFlowScheduleSqlTaskInfo;
import com.volcengine.model.tls.LogBackFlowShipperToTosInfo;
import com.volcengine.model.tls.ContentInfo;
import com.volcengine.model.tls.JsonInfo;
import com.volcengine.model.tls.TosShipperInfo;
import com.volcengine.model.tls.ParquetField;
import com.volcengine.model.tls.ParquetInfo;
import com.volcengine.model.tls.PartitionFromValue;
import com.volcengine.model.tls.Receiver;
import com.volcengine.model.tls.RegionTopic;
import com.volcengine.model.tls.NoticeRule;
import com.volcengine.model.tls.TargetResource;
import com.volcengine.model.tls.TargetResources;
import com.volcengine.model.tls.ClientBuilder;
import com.volcengine.model.tls.ClientConfig;
import com.volcengine.model.tls.exception.LogException;
import com.volcengine.model.tls.pb.PutLogRequest;
import com.volcengine.model.tls.request.*;
import com.volcengine.model.tls.response.*;
import com.volcengine.util.EncodeUtil;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpVersion;
import org.apache.http.NameValuePair;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.message.BasicStatusLine;
import org.apache.http.util.EntityUtils;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class ApiAlignmentWireTest {
    private static final String MULTI_TOPIC_HEADER = "X-Tls-IsMultiTopicSearch";
    private TLSLogClient client;
    private HttpUriRequest captured;
    private JSONObject body;
    private byte[] capturedBytes;
    private String successBody;

    @Before public void setup() throws Exception {
        ClientConfig config = new ClientConfig("https://offline.invalid", "offline", "placeholder-id", "placeholder-secret");
        config.setRetryDecider(response -> false);
        client = ClientBuilder.newClient(config);
        HttpClient fake = (HttpClient) Proxy.newProxyInstance(HttpClient.class.getClassLoader(), new Class<?>[]{HttpClient.class},
            (proxy, method, args) -> {
                if ("getConnectionManager".equals(method.getName())) {
                    return Proxy.newProxyInstance(org.apache.http.conn.ClientConnectionManager.class.getClassLoader(),
                        new Class<?>[]{org.apache.http.conn.ClientConnectionManager.class}, (p, m, a) -> null);
                }
                if ("execute".equals(method.getName()) && args != null && args.length > 0 && args[0] instanceof HttpUriRequest) {
                    captured = (HttpUriRequest) args[0];
                    capturedBytes = EntityUtils.toByteArray(((HttpEntityEnclosingRequest) captured).getEntity());
                    String path = captured.getURI().getPath();
                    body = "/PutLogs".equals(path) || "/WebTracks".equals(path) ? null
                            : JSON.parseObject(new String(capturedBytes, StandardCharsets.UTF_8));
                    BasicHttpResponse response = new BasicHttpResponse(new BasicStatusLine(HttpVersion.HTTP_1_1, 200, "OK"));
                    String json = "{\"TaskId\":\"task\",\"Total\":1,\"Tasks\":[{\"TaskId\":\"listed-task\",\"Status\":0,\"SourceTopicID\":\"source-topic\",\"DestProjectID\":\"dest-project\"}],\"Projects\":[],\"TraceInfos\":[],\"CursorTime\":123,\"Shards\":[{\"TopicId\":\"topic\",\"ShardId\":0,\"StopWriteTime\":\"2020-01-01 00:00:00\"}]}";
                    response.addHeader("x-tls-cursor", "next");
                    response.addHeader("x-tls-count", "0");
                    response.addHeader("x-tls-bodyrawsize", "0");
                    boolean consume = "/ConsumeLogs".equals(captured.getURI().getPath())
                            || "/ConsumeOriginalLogs".equals(captured.getURI().getPath());
                    if ("/DescribeConsumerGroups".equals(captured.getURI().getPath())) {
                        json = "{\"Total\":3,\"ConsumerGroups\":["
                                + "{\"ProjectID\":\"project\",\"topic_id\":[\"current-topic\"]},"
                                + "{\"ProjectID\":\"project\",\"topic_id\":[]},"
                                + "{\"ProjectID\":\"project\",\"TopicId\":[\"legacy-topic\"]}]}";
                    }
                    response.setEntity(new StringEntity(consume ? "" : (successBody != null ? successBody : json),
                            StandardCharsets.UTF_8));
                    return response;
                }
                throw new AssertionError("Unexpected HttpClient method " + method.getName());
            });
        client.setHttpClient(fake);
    }

    @After public void cleanup() throws Exception { if (client != null) client.close(); }

    private void wire(String method, String path) {
        Assert.assertNotNull(captured);
        Assert.assertEquals(method, captured.getMethod());
        Assert.assertEquals(path, captured.getURI().getPath());
        Assert.assertNotNull("request must be signed", captured.getFirstHeader("Authorization"));
        Assert.assertEquals("application/json", captured.getFirstHeader("Content-Type").getValue());
    }
    private List<String> query(String name) {
        List<String> result = new ArrayList<>();
        for (NameValuePair p : URLEncodedUtils.parse(captured.getURI(), StandardCharsets.UTF_8))
            if (name.equals(p.getName())) result.add(p.getValue());
        return result;
    }
    private void queryIs(String name, String... values) { Assert.assertEquals(name, Arrays.asList(values), query(name)); }


    @Test public void searchVersionsKeepResponseJsonAndPageContext() throws Exception {
        String context = "0,1700000000124,9007199254740993,1";
        successBody = "{\"ResultStatus\":\"complete\",\"Analysis\":true,\"ListOver\":false,\"Count\":1,"
                + "\"Limit\":2,\"Context\":\"" + context + "\",\"ElapsedMillisecond\":19,"
                + "\"Logs\":[{\"__time__\":1700000000124,\"__package_offset__\":\"9007199254740993\"}],"
                + "\"AnalysisResult\":{\"Schema\":[\"count\",\"note\"],\"Type\":{\"count\":\"long\",\"note\":\"text\"},"
                + "\"Data\":[{\"count\":9007199254740993,\"note\":null}]},"
                + "\"HighLight\":[{\"message\":[\"<em>error</em>\"]}]}";
        SearchLogsRequest request = searchRequest();
        SearchLogsResponse first = client.searchLogs(request);
        wire("POST", "/SearchLogs");
        assertSearchHeaders("0.2.0", null);
        Assert.assertFalse(body.containsKey("Context"));
        Assert.assertFalse(body.containsKey("Offset"));
        Assert.assertFalse(body.containsKey("HighLight"));
        Assert.assertFalse(body.containsKey("AccurateQuery"));
        Assert.assertFalse(body.containsKey("MustComplete"));

        Assert.assertFalse(first.isListOver());
        Assert.assertEquals(context, first.getContext());
        Assert.assertEquals("1700000000124", first.getLogs().get(0).get("__time__"));
        Assert.assertEquals(1700000000124L, first.getRawLogs().get(0).get("__time__"));
        Assert.assertEquals("9007199254740993", first.getAnalysisResult().getData().get(0).get("count"));
        Assert.assertEquals(9007199254740993L, first.getAnalysisResult().getRawData().get(0).get("count"));
        Assert.assertTrue(first.getAnalysisResult().getRawData().get(0).containsKey("note"));
        Assert.assertNull(first.getAnalysisResult().getRawData().get(0).get("note"));

        request.setContext(first.getContext());
        client.searchLogs(request);
        Assert.assertEquals(context, body.getString("Context"));

        request.setContext(null);
        request.setSort("asc");
        request.setHighLight(true);
        request.setAccurateQuery(true);
        request.setMustComplete(true);
        request.setOffsetLong(8589934601L);
        SearchLogsResponseV2 second = client.searchLogsV2(request);
        wire("POST", "/SearchLogs");
        assertSearchHeaders("0.3.0", "front");
        Assert.assertEquals(Long.valueOf(8589934601L), body.getLong("Offset"));
        Assert.assertFalse(body.containsKey("OffsetLong"));
        Assert.assertEquals("asc", body.getString("Sort"));
        Assert.assertEquals(Boolean.TRUE, body.getBoolean("HighLight"));
        Assert.assertEquals(1700000000124L, second.getLogs().get(0).get("__time__"));
        Assert.assertEquals(Arrays.asList("<em>error</em>"), second.getHighLight().get(0).get("message"));
        Assert.assertEquals(Integer.valueOf(19), second.getElapsedMillisecond());
        Assert.assertEquals("long", second.getAnalysisResult().getType().get("count"));
        Assert.assertEquals(Arrays.asList("count", "note"), second.getAnalysisResult().getSchema());
        Assert.assertEquals(9007199254740993L, second.getAnalysisResult().getRawData().get(0).get("count"));
    }

    @Test public void searchKeepsExplicitZeroFalseAndLegacyOffsetSetter() throws Exception {
        successBody = "{\"Logs\":[],\"AnalysisResult\":{\"Schema\":[],\"Type\":{},\"Data\":[]}}";
        SearchLogsRequest request = searchRequest();
        request.setHighLight(false);
        request.setAccurateQuery(false);
        request.setMustComplete(false);
        request.setLimit(0);
        request.setOffset(Integer.valueOf(0));
        Assert.assertEquals(Integer.valueOf(0), request.getOffset());
        Assert.assertEquals(Long.valueOf(0L), request.getOffsetLong());

        SearchLogsResponseV2 response = client.searchLogsV2(request);
        wire("POST", "/SearchLogs");
        assertSearchHeaders("0.3.0", null);
        Assert.assertEquals(Boolean.FALSE, body.getBoolean("HighLight"));
        Assert.assertEquals(Boolean.FALSE, body.getBoolean("AccurateQuery"));
        Assert.assertEquals(Boolean.FALSE, body.getBoolean("MustComplete"));
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("Offset"));
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("Limit"));
        Assert.assertTrue(response.getLogs().isEmpty());
        Assert.assertTrue(response.getAnalysisResult().getRawData().isEmpty());

        request.setOffset(null);
        client.searchLogsV2(request);
        Assert.assertFalse(body.containsKey("Offset"));
        Assert.assertNull(request.getOffsetLong());
        SearchLogsRequest deserialized = JSON.parseObject("{\"Offset\":8589934601}", SearchLogsRequest.class);
        Assert.assertEquals(Long.valueOf(8589934601L), deserialized.getOffsetLong());
    }

    @Test public void searchVersionsKeepPartialErrorsAlongsideCompletedResults() throws Exception {
        successBody = "{\"ResultStatus\":\"complete\",\"Count\":1,\"Logs\":[{\"message\":\"found\"}],"
                + "\"AnalysisResult\":null,\"Errors\":[{\"TopicId\":\"failed-topic\",\"ErrorMsg\":\"query timed out\"}]}";
        SearchLogsResponse first = client.searchLogs(searchRequest());
        Assert.assertEquals("complete", first.getResultStatus());
        Assert.assertEquals("found", first.getLogs().get(0).get("message"));
        Assert.assertNull(first.getAnalysisResult());
        Assert.assertEquals(1, first.getErrors().size());
        Assert.assertEquals("failed-topic", first.getErrors().get(0).getTopicId());
        Assert.assertEquals("query timed out", first.getErrors().get(0).getErrorMsg());

        SearchLogsResponseV2 second = client.searchLogsV2(searchRequest());
        Assert.assertEquals("complete", second.getResultStatus());
        Assert.assertEquals("found", second.getLogs().get(0).get("message"));
        Assert.assertNull(second.getAnalysisResult());
        Assert.assertEquals(first.getErrors(), second.getErrors());
    }

    @Test public void searchVersionsSelectMultiTopicModePerRequest() throws Exception {
        SearchLogsRequest request = searchRequest();
        request.setRegionTopics(regionTopics());
        String topicId = request.getTopicId();
        for (String topic : Arrays.asList(topicId, null)) {
            request.setTopicId(topic);
            client.searchLogs(request);
            wire("POST", "/SearchLogs");
            assertSearchHeaders("0.2.0", null);
            assertMultiTopicHeader("true");
            Assert.assertEquals(topic, body.getString("TopicId"));
            Assert.assertEquals(2, body.getJSONArray("RegionTopics").size());

            client.searchLogsV2(request);
            wire("POST", "/SearchLogs");
            assertSearchHeaders("0.3.0", null);
            assertMultiTopicHeader("true");
            Assert.assertEquals(topic != null, body.containsKey("TopicId"));
            Assert.assertEquals(2, body.getJSONArray("RegionTopics").size());
        }

        request.setTopicId(topicId);
        request.setRegionTopics(Collections.emptyList());
        client.searchLogs(request);
        assertMultiTopicHeader(null);
        client.searchLogsV2(request);
        assertMultiTopicHeader(null);
        request.setTopicId(null);
        Assert.assertFalse(request.CheckValidation());
    }

    @Test public void histogramV1UsesRegionTopicsAndKeepsCustomHeadersPerClient() throws Exception {
        String customKey = "x-tls-ismultitopicsearch";
        client.setCustomHeaders(Collections.singletonMap(customKey, "false"));
        DescribeHistogramV1Request request = new DescribeHistogramV1Request();
        request.setQuery("error");
        request.setStartTime(1700000000L);
        request.setEndTime(1700003600L);
        request.setRegionTopics(regionTopics());

        client.describeHistogramV1(request);
        wire("POST", "/DescribeHistogramV1");
        assertMultiTopicHeader("true");
        Assert.assertFalse(body.containsKey("TopicId"));
        Assert.assertEquals(2, body.getJSONArray("RegionTopics").size());

        request.setRegionTopics(null);
        request.setTopicId("22222222-2222-4222-8222-222222222222");
        client.describeHistogramV1(request);
        assertMultiTopicHeader("false");
        Assert.assertEquals(Collections.singletonMap(customKey, "false"), client.getCustomHeaders());
    }

    @Test public void describeLogContextKeepsWideOffsetAndBothLogViews() throws Exception {
        String contextFlow = "1700000000124#e61050c909dcccc3-f7b3a4bfaf6af941-2";
        successBody = "{\"PrevOver\":true,\"NextOver\":false,\"LogContextInfos\":[{"
                + "\"__context_flow__\":\"" + contextFlow + "\","
                + "\"__package_offset__\":\"9007199254740993\",\"__time__\":1700000000124}]}";
        DescribeLogContextRequest request = new DescribeLogContextRequest();
        request.setTopicId("22222222-2222-4222-8222-222222222222");
        request.setContextFlow(contextFlow);
        request.setSource("192.0.2.30");
        request.setPackageOffset(9007199254740993L);
        DescribeLogContextResponse response = client.describeLogContext(request);
        wire("POST", "/DescribeLogContext");
        assertSearchHeaders("0.3.0", null);
        Assert.assertEquals(Long.valueOf(9007199254740993L), body.getLong("PackageOffset"));
        Assert.assertEquals("192.0.2.30", body.getString("Source"));
        Assert.assertFalse(body.containsKey("PrevLogs"));
        Assert.assertFalse(body.containsKey("NextLogs"));
        Assert.assertEquals(Boolean.TRUE, response.getPrevOver());
        Assert.assertEquals(Boolean.FALSE, response.getNextOver());
        Assert.assertEquals(contextFlow, response.getLogContextInfos().get(0).get("__context_flow__"));
        Assert.assertEquals("9007199254740993", response.getLogContextInfos().get(0).get("__package_offset__"));
        Assert.assertEquals("1700000000124", response.getLogContextInfos().get(0).get("__time__"));
        Assert.assertEquals(1700000000124L, response.getRawLogContextInfos().get(0).get("__time__"));

        request.setPackageOffset(0L);
        request.setPrevLogs(0);
        request.setNextLogs(2);
        client.describeLogContext(request);
        Assert.assertEquals(Long.valueOf(0), body.getLong("PackageOffset"));
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("PrevLogs"));
        Assert.assertEquals(Integer.valueOf(2), body.getInteger("NextLogs"));

        request.setSource(null);
        client.describeLogContext(request);
        Assert.assertFalse(body.containsKey("Source"));
        request.setSource("");
        client.describeLogContext(request);
        Assert.assertTrue(body.containsKey("Source"));
        Assert.assertEquals("", body.getString("Source"));
    }


    @Test public void describeDownloadTasksDecodesMustCompleteAndWideCounts() throws Exception {
        successBody = "{\"Total\":2,\"Tasks\":[{\"TaskId\":\"current\",\"MustComplete\":false,"
                + "\"LogCount\":0,\"LogSize\":9007199254740993},{\"TaskId\":\"legacy\"}]}";
        DescribeDownloadTasksRequest request = new DescribeDownloadTasksRequest();
        request.setTopicId("22222222-2222-4222-8222-222222222222");
        DescribeDownloadTasksResponse result = client.describeDownloadTasks(request);
        wire("GET", "/DescribeDownloadTasks");
        Assert.assertEquals(Boolean.FALSE, result.getTasks().get(0).getMustComplete());
        Assert.assertEquals("0", result.getTasks().get(0).getLogCount().toString());
        Assert.assertEquals("9007199254740993", result.getTasks().get(0).getLogSize().toString());
        Assert.assertNull(result.getTasks().get(1).getMustComplete());
    }


    @Test public void processorMutationsDecodePublicMessage() throws Exception {
        successBody = "{\"Message\":\"success\"}";
        DeleteProcessorRequest delete = new DeleteProcessorRequest();
        delete.setProcessorId("processor");
        Assert.assertEquals("success", client.deleteProcessor(delete).getMessage());
        wire("DELETE", "/DeleteProcessor");
        OperateProcessorRequest operate = new OperateProcessorRequest();
        operate.setProcessorId("processor");
        operate.setOperateAction("enable");
        Assert.assertEquals("success", client.operateProcessor(operate).getMessage());
        BindTopicProcessorRequest bind = new BindTopicProcessorRequest();
        bind.setProcessorId("processor");
        bind.setTopicId("topic");
        Assert.assertEquals("success", client.bindTopicProcessor(bind).getMessage());
        BatchBindTopicsRequest batch = new BatchBindTopicsRequest();
        batch.setProcessorId("processor");
        batch.setTopicIds(Arrays.asList("topic"));
        Assert.assertEquals("success", client.batchBindTopics(batch).getMessage());
        UnbindTopicProcessorRequest unbind = new UnbindTopicProcessorRequest();
        unbind.setTopicId("topic");
        Assert.assertEquals("success", client.unbindTopicProcessor(unbind).getMessage());
    }

    @Test public void processorExecutionKeepsAllLogsAndLegacyMap() throws Exception {
        successBody = "{\"ExecStatus\":\"success\",\"ProcessedLog\":[{\"value\":0,\"note\":null},{\"value\":false}]}";
        ExecProcessorRequest request = new ExecProcessorRequest();
        request.setExecAction("debug");
        request.setProcessorType("ingester");
        request.setDslContent("f_set(\"key\",\"value\")");
        request.setLogSample(java.util.Collections.singletonMap("key", "value"));
        ExecProcessorResponse result = client.execProcessor(request);
        wire("POST", "/ExecProcessor");
        Assert.assertEquals("success", result.getExecStatus());
        Assert.assertEquals(2, result.getProcessedLogs().size());
        Assert.assertEquals(Integer.valueOf(0), result.getProcessedLog().get("value"));
        Assert.assertTrue(result.getProcessedLogs().get(0).containsKey("note"));
        Assert.assertEquals(Boolean.FALSE, result.getProcessedLogs().get(1).get("value"));

        successBody = "{\"ExecStatus\":\"success\",\"ProcessedLog\":{\"value\":1}}";
        result = client.execProcessor(request);
        Assert.assertEquals(Integer.valueOf(1), result.getProcessedLog().get("value"));
        Assert.assertEquals(1, result.getProcessedLogs().size());

        successBody = "{\"ExecStatus\":\"success\",\"ProcessedLog\":[]}";
        result = client.execProcessor(request);
        Assert.assertTrue(result.getProcessedLogs().isEmpty());
        Assert.assertNull(result.getProcessedLog());
    }

    @Test public void searchTracesSendsDefaultAndExplicitLimitsWithinQuery() throws Exception {
        SearchTracesRequest request = new SearchTracesRequest();
        request.setTraceInstanceId("22222222-2222-4222-8222-222222222222");
        TraceQueryParameters query = new TraceQueryParameters();
        query.setAsc(false);
        query.setOffset(0);
        request.setQuery(query);
        for (Integer limit : Arrays.asList(null, 0, 42)) {
            query.setLimit(limit);
            client.searchTraces(request);
            wire("POST", "/SearchTraces");
            Assert.assertNull(captured.getURI().getRawQuery());
            Assert.assertEquals(Integer.valueOf(limit == null ? 10 : limit), body.getJSONObject("Query").getInteger("Limit"));
            Assert.assertEquals(Boolean.FALSE, body.getJSONObject("Query").getBoolean("Asc"));
            Assert.assertEquals(Integer.valueOf(0), body.getJSONObject("Query").getInteger("Offset"));
        }
    }


    @Test public void shipperParquetAndPartitionOptionsUseCurrentModels() throws Exception {
        ParquetField column = new ParquetField();
        column.setKey("status");
        column.setTransType("string");
        ParquetInfo schema = new ParquetInfo();
        schema.setFields(Arrays.asList(column));
        com.volcengine.model.tls.request.ContentInfo content = new com.volcengine.model.tls.request.ContentInfo();
        content.setFormat("parquet");
        content.setParquetInfo(schema);
        PartitionFromValue partition = new PartitionFromValue();
        partition.setPosition("before_time");
        partition.setKey("status");
        partition.setRegex("^[0-9a-zA-Z]+$");
        com.volcengine.model.tls.request.TosShipperInfo tos = new com.volcengine.model.tls.request.TosShipperInfo();
        tos.setBucket("sdk-bucket");
        tos.setEnablePartitionKV(true);
        tos.setPartitionFromValue(partition);
        CreateShipperRequest create = new CreateShipperRequest();
        create.setTopicId("topic");
        create.setShipperName("sdk-test");
        create.setShipperType("tos");
        create.setTosShipperInfo(tos);
        create.setContentInfo(content);
        create.setShipperStartTime(1723709602496L);
        create.setShipperEndTime(1723709712496L);
        create.setServiceTrn("TLS");
        create.setRoleTrn("trn:iam::2100000001:role/TLSETLAccessForUserA");
        client.createShipper(create);
        wire("POST", "/CreateShipper");
        Assert.assertEquals("TLS", body.getString("ServiceTrn"));
        Assert.assertEquals("string", body.getJSONObject("ContentInfo").getJSONObject("ParquetInfo")
                .getJSONArray("Fields").getJSONObject(0).getString("TransType"));
        Assert.assertEquals(Boolean.TRUE, body.getJSONObject("TosShipperInfo").getBoolean("EnablePartitionKV"));
        Assert.assertEquals("before_time", body.getJSONObject("TosShipperInfo").getJSONObject("PartitionFromValue")
                .getString("Position"));

        tos.setEnablePartitionKV(false);
        ModifyShipperRequest modify = new ModifyShipperRequest();
        modify.setShipperId("shipper");
        modify.setTosShipperInfo(tos);
        modify.setContentInfo(content);
        modify.setShipperStartTime(create.getShipperStartTime());
        modify.setShipperEndTime(create.getShipperEndTime());
        modify.setServiceTrn("TLS");
        modify.setRoleTrn(create.getRoleTrn());
        client.modifyShipper(modify);
        wire("PUT", "/ModifyShipper");
        Assert.assertEquals(create.getShipperStartTime(), body.getLong("ShipperStartTime"));
        Assert.assertEquals(create.getShipperEndTime(), body.getLong("ShipperEndTime"));
        Assert.assertEquals("TLS", body.getString("ServiceTrn"));
        Assert.assertEquals(Boolean.FALSE, body.getJSONObject("TosShipperInfo").getBoolean("EnablePartitionKV"));

        successBody = JSON.toJSONString(body);
        DescribeShipperResponse described = client.describeShipper(new DescribeShipperRequest("shipper"));
        Assert.assertEquals(Boolean.FALSE, described.getTosShipperInfo().getEnablePartitionKV());
        Assert.assertEquals("status", described.getTosShipperInfo().getPartitionFromValue().getKey());
        Assert.assertEquals("string", described.getContentInfo().getParquetInfo().getFields().get(0).getTransType());
    }


    @Test public void alarmGroupMutationsSendLowercaseWebhookHeaders() throws Exception {
        Receiver receiver = new Receiver();
        receiver.setReceiverType("User");
        receiver.setReceiverNames(Arrays.asList("owner"));
        receiver.setReceiverChannels(Arrays.asList("GeneralWebhook"));
        receiver.setStartTime("00:00:00");
        receiver.setEndTime("23:59:59");
        receiver.setGeneralWebhookUrl("https://example.invalid");
        receiver.setGeneralWebhookMethod("POST");
        receiver.setGeneralWebhookHeaders(Arrays.asList(new com.volcengine.model.tls.GeneralWebhookHeaderKV("X-Test", "value")));
        client.createAlarmNotifyGroup(new CreateAlarmNotifyGroupRequest("group-name", Arrays.asList("Trigger"),
                Arrays.asList(receiver)));
        wire("POST", "/CreateAlarmNotifyGroup");
        JSONObject lowercase = JSON.parseObject("{\"key\":\"X-Test\",\"value\":\"value\"}");
        Assert.assertEquals(lowercase, body.getJSONArray("Receivers").getJSONObject(0)
                .getJSONArray("GeneralWebhookHeaders").getJSONObject(0));

        ModifyAlarmNotifyGroupRequest modify = new ModifyAlarmNotifyGroupRequest();
        modify.setAlarmNotifyGroupId("group");
        modify.setNoticeRules(Arrays.asList(new NoticeRule(false, null, true, Arrays.asList(receiver))));
        client.modifyAlarmNotifyGroup(modify);
        wire("PUT", "/ModifyAlarmNotifyGroup");
        Assert.assertEquals(lowercase, body.getJSONArray("NoticeRules").getJSONObject(0).getJSONArray("ReceiverInfos")
                .getJSONObject(0).getJSONArray("GeneralWebhookHeaders").getJSONObject(0));
        for (String header : Arrays.asList(lowercase.toJSONString(), "{\"Key\":\"X-Test\",\"Value\":\"value\"}")) {
            Assert.assertEquals("X-Test", JSON.parseObject(header,
                    com.volcengine.model.tls.GeneralWebhookHeaderKV.class).getKey());
        }
    }

    @Test public void readsServiceTrnInBothShipperQueries() throws Exception {
        String shipper = "{\"ShipperId\":\"shipper\",\"ServiceTrn\":\"TLS\",\"RoleTrn\":\"shipper-role\","
                + "\"ShipperEndTime\":null}";
        successBody = shipper;
        DescribeShipperResponse detail = client.describeShipper(new DescribeShipperRequest("shipper"));
        wire("GET", "/DescribeShipper");
        Assert.assertEquals("TLS", detail.getServiceTrn());
        Assert.assertEquals("shipper-role", detail.getRoleTrn());

        successBody = "{\"Total\":1,\"Shippers\":[" + shipper + "]}";
        ShipperInfo listed = client.describeShippers(new DescribeShippersRequest()).getShippers().get(0);
        wire("GET", "/DescribeShippers");
        Assert.assertEquals("TLS", listed.getServiceTrn());
        Assert.assertEquals("shipper-role", listed.getRoleTrn());
        Assert.assertNull(listed.getShipperEndTime());
    }

    @Test public void modifyShipperCanReuseLegacyEndTimeForOpenEndedTask() throws Exception {
        successBody = "{\"ShipperId\":\"shipper\",\"ShipperEndTime\":null}";
        DescribeShipperResponse detail = client.describeShipper(new DescribeShipperRequest("shipper"));
        Assert.assertEquals(0L, detail.getShipperEndTime());
        ModifyShipperRequest request = new ModifyShipperRequest();
        request.setShipperId(detail.getShipperId());
        request.setStatus(false);
        request.setShipperEndTime(detail.getShipperEndTime());
        client.modifyShipper(request);
        wire("PUT", "/ModifyShipper");
        Assert.assertEquals(Boolean.FALSE, body.getBoolean("Status"));
        Assert.assertFalse(body.containsKey("ShipperEndTime"));
        Assert.assertEquals(Long.valueOf(0), request.getShipperEndTime());

        request.setShipperEndTime(1723709712496L);
        client.modifyShipper(request);
        Assert.assertEquals(Long.valueOf(1723709712496L), body.getLong("ShipperEndTime"));
    }

    @Test public void putLogsPreservesFixed32NanosecondPresenceAndDelegatedWrite() throws Exception {
        PutLogRequest.Log legacy = PutLogRequest.Log.newBuilder().setTime(1700000000123L)
                .addContents(PutLogRequest.LogContent.newBuilder().setKey("message").setValue("日志")).build();
        PutLogRequest.Log explicitZero = legacy.toBuilder().setTimeNs(0).build();
        PutLogRequest.Log explicitNs = legacy.toBuilder().setTimeNs(987654).build();
        PutLogRequest.LogGroup group = PutLogRequest.LogGroup.newBuilder().setFileName("test.log").setSource("probe")
                .addLogTags(PutLogRequest.LogTag.newBuilder().setKey("environment").setValue("test"))
                .addLogs(legacy).addLogs(explicitZero).addLogs(explicitNs).build();
        PutLogRequest.LogGroupList list = PutLogRequest.LogGroupList.newBuilder().addLogGroups(group).build();
        PutLogsRequest request = new PutLogsRequest(list, "22222222-2222-4222-8222-222222222222",
                "7fffffffffffffffffffffffffffffff", "lz4");
        client.putLogs(request);
        Assert.assertEquals("POST", captured.getMethod());
        Assert.assertEquals("/PutLogs", captured.getURI().getPath());
        Assert.assertNotNull(captured.getFirstHeader("Authorization"));
        Assert.assertEquals("application/x-protobuf", captured.getFirstHeader("Content-Type").getValue());
        Assert.assertEquals("lz4", captured.getFirstHeader("x-tls-compresstype").getValue());
        Assert.assertEquals(Integer.toString(list.getSerializedSize()), captured.getFirstHeader("x-tls-bodyrawsize").getValue());
        byte[] decoded = EncodeUtil.lz4Decompress(capturedBytes, list.getSerializedSize());
        Assert.assertArrayEquals(list.toByteArray(), decoded);
        PutLogRequest.LogGroup parsed = PutLogRequest.LogGroupList.parseFrom(decoded).getLogGroups(0);
        Assert.assertFalse(parsed.getLogs(0).hasTimeNs());
        Assert.assertTrue(parsed.getLogs(1).hasTimeNs());
        Assert.assertEquals(0, parsed.getLogs(1).getTimeNs());
        Assert.assertEquals(987654, parsed.getLogs(2).getTimeNs());
        Assert.assertEquals(list, PutLogRequest.LogGroupList.parseFrom(decoded).toBuilder().build());
        Assert.assertFalse(parsed.getLogs(1).toBuilder().clearOptionalTimeNs().build().hasTimeNs());
        Assert.assertEquals("OptionalTimeNs", PutLogRequest.Log.getDescriptor()
                .findFieldByNumber(3).getContainingOneof().getName());
        Assert.assertEquals(com.google.protobuf.Descriptors.FieldDescriptor.Type.FIXED32,
                PutLogRequest.Log.getDescriptor().findFieldByNumber(3).getType());

        LogItem item = new LogItem(1700000000123L);
        item.setTimeNs(0);
        item.addContent("message", "日志");
        client.putLogsV2(new PutLogsRequestV2(Arrays.asList(item), request.getTopicId()));
        int byteSize = Integer.parseInt(captured.getFirstHeader("x-tls-bodyrawsize").getValue());
        PutLogRequest.Log v2 = PutLogRequest.LogGroupList.parseFrom(EncodeUtil.lz4Decompress(capturedBytes, byteSize))
                .getLogGroups(0).getLogs(0);
        Assert.assertTrue(v2.hasTimeNs());
        Assert.assertEquals(0, v2.getTimeNs());
    }

    @Test public void logProtoKeepsExistingMalformedValueReadBehavior() throws Exception {
        byte[] raw = new byte[]{0x12, 0x06, 0x0A, 0x01, 0x6B, 0x12, 0x01, (byte) 0xFF,
                0x1D, 0x20, (byte) 0xA1, 0x07, 0x00};
        PutLogRequest.Log parsed = PutLogRequest.Log.parseFrom(raw);
        Assert.assertEquals("k", parsed.getContents(0).getKey());
        Assert.assertEquals("\uFFFD", parsed.getContents(0).getValue());
        Assert.assertTrue(parsed.hasTimeNs());
        Assert.assertEquals(500000, parsed.getTimeNs());
        Assert.assertEquals(parsed, PutLogRequest.Log.parseFrom(parsed.toByteArray()));
    }

    @Test public void webTracksCountsUtf8BytesBeforeCompression() throws Exception {
        WebTracksRequest request = new WebTracksRequest();
        request.setProjectId("33333333-3333-4333-8333-333333333333");
        request.setTopicId("22222222-2222-4222-8222-222222222222");
        request.setSource("192.0.2.30");
        request.setLogs(Arrays.asList(java.util.Collections.singletonMap("message", "日志 🧪")));
        client.webTracks(request);
        wire("POST", "/WebTracks");
        queryIs("ProjectId", request.getProjectId());
        queryIs("TopicId", request.getTopicId());
        Assert.assertEquals("lz4", captured.getFirstHeader("x-tls-compresstype").getValue());
        int rawSize = Integer.parseInt(captured.getFirstHeader("x-tls-bodyrawsize").getValue());
        byte[] decoded = EncodeUtil.lz4Decompress(capturedBytes, rawSize);
        String json = new String(decoded, StandardCharsets.UTF_8);
        Assert.assertEquals(decoded.length, rawSize);
        Assert.assertTrue(rawSize > json.length());
        Assert.assertEquals("日志 🧪", JSON.parseObject(json).getJSONArray("Logs").getJSONObject(0).getString("message"));
    }

    @Test public void describesTopicPageWithExistingCursorAndRegionsFields() throws Exception {
        successBody = "{\"Total\":2,\"Topics\":[],\"Cursor\":\"next-sample\","
                + "\"Regions\":[\"cn-beijing\",\"cn-shanghai\"]}";
        DescribeTopicsRequest request = new DescribeTopicsRequest();
        request.setOrderByProject(false);
        DescribeTopicsResponse response = client.describeTopics(request);
        wire("GET", "/DescribeTopics");
        Assert.assertEquals(Arrays.asList("false"), query("OrderByProject"));
        Assert.assertEquals("next-sample", response.getCursor());
        Assert.assertEquals(Arrays.asList("cn-beijing", "cn-shanghai"), response.getRegions());
    }

    @Test public void describeTopicsEnablesRegionAndCursorRequestsOnly() throws Exception {
        DescribeTopicsRequest request = new DescribeTopicsRequest();
        request.setRegion("cn-beijing,cn-shanghai");
        client.describeTopics(request);
        wire("GET", "/DescribeTopics");
        assertMultiTopicHeader("true");
        queryIs("Region", "cn-beijing,cn-shanghai");
        queryIs("Cursor");

        request.setRegion(null);
        request.setCursor("next,2022-07-08 11:46:20");
        client.describeTopics(request);
        assertMultiTopicHeader("true");
        queryIs("Region");
        queryIs("Cursor", "next,2022-07-08 11:46:20");

        request.setCursor("");
        request.setPageNumber(2);
        client.describeTopics(request);
        queryIs("PageNumber", "2");
        assertMultiTopicHeader(null);
    }

    @Test public void readsCurrentAndLegacyAlarmContentTemplates() throws Exception {
        successBody = "{\"Total\":2,\"AlarmContentTemplates\":[{\"AlarmContentTemplateId\":\"new\","
                + "\"Sms\":{\"Locale\":\"zh-CN\",\"Content\":\"sms\"},"
                + "\"Email\":{\"Subject\":\"subject\",\"Content\":\"email\"},\"IsDefault\":false},"
                + "{\"AlarmContentTemplateId\":\"old\",\"SmsContent\":\"old content\"}]}";
        DescribeAlarmContentTemplatesResponse result =
                client.describeAlarmContentTemplates(new DescribeAlarmContentTemplatesRequest());
        wire("GET", "/DescribeAlarmContentTemplates");
        Assert.assertTrue(query("ProjectId").isEmpty());
        Assert.assertEquals("zh-CN", result.getAlarmContentTemplates().get(0).getSms().getLocale());
        Assert.assertEquals("sms", result.getAlarmContentTemplates().get(0).getSmsContent());
        Assert.assertEquals("subject", result.getAlarmContentTemplates().get(0).getEmail().getSubject());
        Assert.assertEquals(Boolean.FALSE, result.getAlarmContentTemplates().get(0).getIsDefault());
        Assert.assertEquals("old content", result.getAlarmContentTemplates().get(1).getSmsContent());
    }

    @Test public void describesAlarmsAcrossProjectsAndReadsCronTimeZone() throws Exception {
        successBody = "{\"Total\":1,\"Alarms\":[{\"RequestCycle\":{\"Type\":\"Cron\","
                + "\"CronTab\":\"0 * * * *\",\"CronTimeZone\":\"GMT+0800\"}}]}";
        DescribeAlarmsRequest request = new DescribeAlarmsRequest();
        request.setAlarmDisabled(false);
        DescribeAlarmsResponse response = client.describeAlarms(request);
        wire("GET", "/DescribeAlarms");
        Assert.assertTrue(query("ProjectId").isEmpty());
        Assert.assertEquals(Arrays.asList("false"), query("AlarmDisabled"));
        Assert.assertEquals("GMT+0800", response.getAlarms().get(0).getRequestCycle().getCronTimeZone());

        ModifyAlarmRequest modify = new ModifyAlarmRequest();
        modify.setAlarmId("33333333-3333-4333-8333-333333333333");
        com.volcengine.model.tls.RequestCycle cycle = new com.volcengine.model.tls.RequestCycle();
        cycle.setType("Cron");
        cycle.setCronTab("0 * * * *");
        cycle.setCronTimeZone("GMT+0800");
        modify.setRequestCycle(cycle);
        client.modifyAlarm(modify);
        wire("PUT", "/ModifyAlarm");
        Assert.assertEquals("GMT+0800", body.getJSONObject("RequestCycle").getString("CronTimeZone"));
    }

    @Test public void modifiesExistingEtlDestinationWithCrossRegionFields() throws Exception {
        ModifyETLTaskRequest modify = new ModifyETLTaskRequest();
        modify.setTaskId("33333333-3333-4333-8333-333333333333");
        com.volcengine.model.tls.request.TargetResource target = new com.volcengine.model.tls.request.TargetResource();
        target.setTopicId("22222222-2222-4222-8222-222222222222");
        target.setAlias("output");
        target.setRegion("cn-shanghai");
        target.setEndpoint("https://example.invalid");
        target.setProxyPoint("sdk-proxy");
        target.setServiceTrn("trn:iam::123456789:role/sdk-service");
        modify.setTargetResources(Arrays.asList(target));
        client.modifyETLTask(modify);
        wire("PUT", "/ModifyETLTask");
        JSONObject wireTarget = body.getJSONArray("TargetResources").getJSONObject(0);
        Assert.assertEquals(target.getEndpoint(), wireTarget.getString("Endpoint"));
        Assert.assertEquals(target.getProxyPoint(), wireTarget.getString("ProxyPoint"));
        Assert.assertEquals(target.getServiceTrn(), wireTarget.getString("ServiceTrn"));
    }

    @Test public void importTaskSendsAndDecodesCurrentConfiguration() throws Exception {
        CreateImportTaskRequest create = new CreateImportTaskRequest();
        create.setTaskName("sdk-import");
        create.setTopicID("22222222-2222-4222-8222-222222222222");
        create.setSourceType("tos");
        com.volcengine.model.tls.request.importtask.TosSourceInfo tos =
                new com.volcengine.model.tls.request.importtask.TosSourceInfo();
        tos.setBucket("sdk-bucket");
        tos.setRegion("cn-beijing");
        tos.setCompressType("none");
        tos.setIncremental(false);
        tos.setImportArchived(true);
        com.volcengine.model.tls.request.importtask.ImportSourceInfo source =
                new com.volcengine.model.tls.request.importtask.ImportSourceInfo();
        source.setTosSourceInfo(tos);
        create.setImportSourceInfo(source);
        com.volcengine.model.tls.request.importtask.TargetInfo target =
                new com.volcengine.model.tls.request.importtask.TargetInfo();
        target.setRegion("cn-beijing");
        target.setLogType("json_log");
        create.setTargetInfo(target);
        client.createImportTask(create);
        wire("POST", "/CreateImportTask");
        Assert.assertFalse(body.containsKey("ProjectID"));
        JSONObject config = body.getJSONObject("ImportSourceInfo").getJSONObject("TosSourceInfo");
        Assert.assertEquals("cn-beijing", config.getString("region"));
        Assert.assertEquals(Boolean.FALSE, config.getBoolean("incremental"));
        Assert.assertEquals(Boolean.TRUE, config.getBoolean("import_archived"));

        Assert.assertEquals("cn-beijing", body.getJSONObject("TargetInfo").getString("Region"));
        Assert.assertFalse(body.getJSONObject("ImportSourceInfo").containsKey("KafkaSourceInfo"));

        create.setSourceType("kafka");
        create.setProjectID("33333333-3333-4333-8333-333333333333");
        com.volcengine.model.tls.request.importtask.KafkaSourceInfo kafka =
                new com.volcengine.model.tls.request.importtask.KafkaSourceInfo();
        kafka.setHost("192.0.2.1:9092");
        kafka.setGroup("sdk-audit");
        kafka.setTopic("test-logs");
        kafka.setEncode("UTF-8");
        kafka.setInitialOffset(0);
        String kafkaSample = UUID.randomUUID().toString();
        kafka.setPassword(kafkaSample);
        source.setTosSourceInfo(null);
        source.setKafkaSourceInfo(kafka);
        client.createImportTask(create);
        wire("POST", "/CreateImportTask");
        Assert.assertEquals(create.getProjectID(), body.getString("ProjectID"));
        Assert.assertFalse(body.getJSONObject("ImportSourceInfo").containsKey("TosSourceInfo"));
        JSONObject kafkaWire = body.getJSONObject("ImportSourceInfo").getJSONObject("KafkaSourceInfo");
        Assert.assertEquals(kafka.getHost(), kafkaWire.getString("host"));
        Assert.assertEquals(kafka.getGroup(), kafkaWire.getString("group"));
        Assert.assertEquals(Integer.valueOf(0), kafkaWire.getInteger("initial_offset"));
        Assert.assertEquals(kafkaSample, kafkaWire.getString("password"));

        successBody = "{\"TaskInfo\":{\"TaskId\":\"task\",\"status\":0,\"SourceType\":\"tos\","
                + "\"ImportSourceInfo\":{\"TosSourceInfo\":" + config.toJSONString() + "},"
                + "\"TaskStatistics\":{\"BytesTotal\":9007199254740993}}}";
        DescribeImportTaskRequest describe = new DescribeImportTaskRequest();
        describe.setTaskId("task");
        DescribeImportTaskResponse response = client.describeImportTask(describe);
        Assert.assertEquals("0", response.getTaskInfo().getStatus());
        Assert.assertEquals(Integer.valueOf(0), response.getTaskInfo().getStatusCode());
        Assert.assertEquals(Long.valueOf(9007199254740993L), response.getTaskInfo().getTaskStatistics().getBytesTotal());
        Assert.assertEquals(Boolean.FALSE, response.getTaskInfo().getImportSourceInfo().getTosSourceInfo().getIncremental());
    }

    private static JSONObject kafkaImportTaskFixture(String sample) {
        JSONObject kafka = new JSONObject();
        kafka.put("topic", "fixture-topic");
        kafka.put("password", sample);

        JSONObject source = new JSONObject();
        source.put("KafkaSourceInfo", kafka);

        JSONObject task = new JSONObject();
        task.put("TaskId", "task");
        task.put("SourceType", "kafka");
        task.put("ImportSourceInfo", source);
        return task;
    }

    @Test public void kafkaImportTaskDetailPasswordStaysOutOfToString() throws Exception {
        String sample = UUID.randomUUID().toString();
        JSONObject responseFixture = new JSONObject();
        responseFixture.put("TaskInfo", kafkaImportTaskFixture(sample));
        successBody = responseFixture.toJSONString();

        DescribeImportTaskRequest request = new DescribeImportTaskRequest();
        request.setTaskId("task");
        DescribeImportTaskResponse response = client.describeImportTask(request);
        wire("GET", "/DescribeImportTask");
        Assert.assertEquals(sample,
                response.getTaskInfo().getImportSourceInfo().getKafkaSourceInfo().getPassword());
        Assert.assertTrue(response.toString().contains("fixture-topic"));
        Assert.assertFalse(response.toString().contains(sample));
    }

    @Test public void kafkaImportTaskListPasswordStaysOutOfToString() throws Exception {
        String sample = UUID.randomUUID().toString();
        JSONObject responseFixture = new JSONObject();
        responseFixture.put("Total", 1);
        responseFixture.put("TaskInfo", Arrays.asList(kafkaImportTaskFixture(sample)));
        successBody = responseFixture.toJSONString();

        DescribeImportTasksResponse response = client.describeImportTasks(new DescribeImportTasksRequest());
        wire("GET", "/DescribeImportTasks");
        Assert.assertEquals(sample,
                response.getTasks().get(0).getImportSourceInfo().getKafkaSourceInfo().getPassword());
        Assert.assertTrue(response.toString().contains("fixture-topic"));
        Assert.assertFalse(response.toString().contains(sample));
    }

    @Test public void importTaskSendsAndReadsExistingElasticsearchFields() throws Exception {
        LogTimeConfig times = new LogTimeConfig();
        times.setLogTimeField("@timestamp");
        times.setLogTimeFormat("epoch_millis");
        times.setLogTimeZone("+0000");
        times.setQueryStartTimeLong(1700000000123L);
        times.setQueryEndTime(42);
        Assert.assertEquals(Integer.valueOf(42), times.getQueryEndTime());
        times.setQueryEndTimeLong(1700003600123L);

        EsSourceInfo es = new EsSourceInfo();
        es.setEndpoint("https://es.example.invalid:9200");
        es.setIndex("sdk-audit");
        es.setQueryString("*");
        es.setUsername("test-user");
        es.setPassword("test-password");
        es.setImportMode("historical_import");
        es.setMaxImportTimeDelaySecond(0);
        es.setLogTimeConfig(times);
        CreateImportTaskRequest create = new CreateImportTaskRequest();
        create.setTaskName("sdk-import-es");
        create.setTopicID("22222222-2222-4222-8222-222222222222");
        create.setSourceType("elasticsearch");
        com.volcengine.model.tls.request.importtask.ImportSourceInfo source =
                new com.volcengine.model.tls.request.importtask.ImportSourceInfo();
        source.setEsSourceInfo(es);
        create.setImportSourceInfo(source);
        com.volcengine.model.tls.request.importtask.TargetInfo target =
                new com.volcengine.model.tls.request.importtask.TargetInfo();
        target.setRegion("cn-beijing");
        target.setLogType("json_log");
        create.setTargetInfo(target);

        client.createImportTask(create);
        wire("POST", "/CreateImportTask");
        JSONObject sourceWire = body.getJSONObject("ImportSourceInfo");
        Assert.assertEquals(1, sourceWire.size());
        Assert.assertEquals(es.getEndpoint(), sourceWire.getJSONObject("EsSourceInfo").getString("endpoint"));
        JSONObject timeWire = sourceWire.getJSONObject("EsSourceInfo").getJSONObject("log_time_config");
        Assert.assertEquals(Long.valueOf(1700000000123L), timeWire.getLong("query_start_time"));
        Assert.assertEquals(Long.valueOf(1700003600123L), timeWire.getLong("query_end_time"));
        Assert.assertEquals(5, timeWire.size());

        String task = "{\"TaskId\":\"task\",\"SourceType\":\"elasticsearch\","
                + "\"ImportSourceInfo\":" + sourceWire.toJSONString() + "}";
        successBody = "{\"TaskInfo\":" + task + "}";
        DescribeImportTaskRequest describe = new DescribeImportTaskRequest();
        describe.setTaskId("task");
        EsSourceInfo detail = client.describeImportTask(describe).getTaskInfo().getImportSourceInfo().getEsSourceInfo();
        Assert.assertEquals(Long.valueOf(1700000000123L), detail.getLogTimeConfig().getQueryStartTimeLong());

        successBody = "{\"Total\":1,\"TaskInfo\":[" + task + "]}";
        DescribeImportTasksResponse listed = client.describeImportTasks(new DescribeImportTasksRequest());
        EsSourceInfo row = listed.getTasks().get(0).getImportSourceInfo().getEsSourceInfo();
        Assert.assertEquals(es.getIndex(), row.getIndex());
        Assert.assertEquals(Long.valueOf(1700003600123L), row.getLogTimeConfig().getQueryEndTimeLong());
    }

    @Test public void modifyKafkaImportSendsPublicExtractRuleFields() throws Exception {
        ModifyImportTaskRequest request = new ModifyImportTaskRequest();
        request.setTaskId("33333333-3333-4333-8333-333333333333");
        request.setTaskName("sdk-import-kafka");
        request.setTopicID("22222222-2222-4222-8222-222222222222");
        request.setSourceType("kafka");
        request.setStatus(4);
        KafkaSourceInfo source = new KafkaSourceInfo();
        source.setHost("192.0.2.1:9092");
        source.setTopic("sdk-source");
        source.setEncode("UTF-8");
        String sourceSample = UUID.randomUUID().toString();
        source.setPassword(sourceSample);
        ImportSourceInfo input = new ImportSourceInfo();
        input.setKafkaSourceInfo(source);
        request.setImportSourceInfo(input);
        TargetExtractRule extract = new TargetExtractRule();
        extract.setEnableNanosecond(false);
        extract.setFilterKeyRegex(Arrays.asList(new com.volcengine.model.tls.FilterKeyRegex("message", ".*")));
        extract.setLogRegex("^(.*)$");
        TargetInfo target = new TargetInfo();
        target.setRegion("cn-beijing");
        target.setLogType("fullregex_log");
        target.setExtractRule(extract);
        request.setTargetInfo(target);

        client.modifyImportTask(request);
        wire("PUT", "/ModifyImportTask");
        Assert.assertEquals(sourceSample,
                body.getJSONObject("ImportSourceInfo").getJSONObject("KafkaSourceInfo").getString("password"));
        Assert.assertFalse(request.toString().contains(sourceSample));
        Assert.assertFalse(body.containsKey("ProjectID"));
        JSONObject wireRule = body.getJSONObject("TargetInfo").getJSONObject("ExtractRule");
        Assert.assertEquals(Boolean.FALSE, wireRule.getBoolean("EnableNanosecond"));
        Assert.assertEquals("message", wireRule.getJSONArray("FilterKeyRegex").getJSONObject(0).getString("Key"));
        Assert.assertEquals("^(.*)$", wireRule.getString("LogRegex"));
    }

    private SearchLogsRequest searchRequest() {
        SearchLogsRequest request = new SearchLogsRequest();
        request.setTopicId("22222222-2222-4222-8222-222222222222");
        request.setStartTime(1700000000000L);
        request.setEndTime(1700003600000L);
        request.setQuery("error");
        request.setLimit(2);
        return request;
    }

    private List<RegionTopic> regionTopics() {
        RegionTopic local = new RegionTopic();
        local.setRegion("cn-beijing");
        local.setTopic("22222222-2222-4222-8222-222222222222");
        RegionTopic remote = new RegionTopic();
        remote.setRegion("cn-shanghai");
        remote.setTopic("33333333-3333-4333-8333-333333333333");
        return Arrays.asList(local, remote);
    }

    private void assertMultiTopicHeader(String value) {
        Assert.assertEquals(value == null ? 0 : 1, captured.getHeaders(MULTI_TOPIC_HEADER).length);
        if (value != null) {
            Assert.assertEquals(value, captured.getFirstHeader(MULTI_TOPIC_HEADER).getValue());
        }
    }

    private void assertSearchHeaders(String version, String sourceType) {
        Assert.assertEquals(1, captured.getHeaders("x-tls-apiversion").length);
        Assert.assertEquals(version, captured.getFirstHeader("x-tls-apiversion").getValue());
        Assert.assertEquals(sourceType == null ? 0 : 1, captured.getHeaders("SourceType").length);
        if (sourceType != null) {
            Assert.assertEquals(sourceType, captured.getFirstHeader("SourceType").getValue());
        }
        Assert.assertNull(captured.getURI().getRawQuery());
    }

    @Test public void cursorTimeUsesQueryAndJsonBody() throws Exception {
        DescribeCursorTimeResponse response = client.describeCursorTime(new DescribeCursorTimeRequest("topic", 0, "cursor+ /="));
        wire("POST", "/DescribeCursorTime");
        queryIs("TopicId", "topic"); queryIs("ShardId", "0"); queryIs("Cursor");
        Assert.assertEquals("cursor+ /=", body.getString("Cursor"));
        Assert.assertEquals(1, body.size());
        Assert.assertEquals(Long.valueOf(123), response.getCursorTime());
    }
    @Test public void consumeOmitsZeroOffsetAndRejectsNonzero() throws Exception {
        for (boolean original : new boolean[] {false, true}) {
            ConsumeLogsRequest request = new ConsumeLogsRequest();
            request.setTopicId("topic");
            request.setShardId(0);
            request.setCursor("cursor");
            request.setOrigin(original);
            for (Long offset : new Long[] {null, 0L}) {
                request.setOffset(offset);
                client.consumeLogs(request);
                wire("GET", original ? "/ConsumeOriginalLogs" : "/ConsumeLogs");
                Assert.assertFalse(body.containsKey("Offset"));
            }
            request.setOffset(1L);
            captured = null;
            try {
                client.consumeLogs(request);
                Assert.fail("Nonzero offset must fail before sending");
            } catch (LogException e) {
                Assert.assertEquals("InvalidArgument", e.getErrorCode());
                Assert.assertTrue(e.getErrorMessage().contains("Offset"));
            }
            Assert.assertNull(captured);
        }
    }
    @Test public void describeTraceUsesPostBody() throws Exception {
        DescribeTraceRequest r = new DescribeTraceRequest(); r.setTraceId("trace"); r.setTraceInstanceId("instance");
        client.describeTrace(r);
        wire("POST", "/DescribeTrace");
        Assert.assertEquals("trace", body.getString("TraceId"));
        Assert.assertEquals("instance", body.getString("TraceInstanceId"));
    }
    @Test public void alarmWebhookMutationsUseLowercaseHeaderFields() throws Exception {
        List<GeneralWebhookHeaderKV> headers = Arrays.asList(new GeneralWebhookHeaderKV("X-Example", "v"));
        JSONObject expected = JSON.parseObject("{\"key\":\"X-Example\",\"value\":\"v\"}");
        CreateAlarmWebhookIntegrationRequest create = new CreateAlarmWebhookIntegrationRequest(
                "integration", "GeneralWebhook", "https://example.invalid");
        create.setWebhookHeaders(headers);
        client.createAlarmWebhookIntegration(create);
        wire("POST", "/CreateAlarmWebhookIntegration");
        Assert.assertEquals(expected, body.getJSONArray("WebhookHeaders").getJSONObject(0));

        ModifyAlarmWebhookIntegrationRequest modify = new ModifyAlarmWebhookIntegrationRequest(
                "webhook", "integration", "GeneralWebhook", "https://example.invalid");
        modify.setWebhookHeaders(headers);
        client.modifyAlarmWebhookIntegration(modify);
        wire("PUT", "/ModifyAlarmWebhookIntegration");
        Assert.assertEquals(expected, body.getJSONArray("WebhookHeaders").getJSONObject(0));
    }
    @Test public void webhookIntegrationAcceptsCurrentAndLegacyResponseHeaders() {
        WebhookIntegrationInfo response = JSON.parseObject(
                "{\"WebhookHeaders\":[{\"key\":\"current\",\"value\":\"v1\"},{\"Key\":\"legacy\",\"Value\":\"v2\"}]}",
                WebhookIntegrationInfo.class);
        Assert.assertEquals("current", response.getWebhookHeaders().get(0).getKey());
        Assert.assertEquals("v1", response.getWebhookHeaders().get(0).getValue());
        Assert.assertEquals("legacy", response.getWebhookHeaders().get(1).getKey());
        Assert.assertEquals("v2", response.getWebhookHeaders().get(1).getValue());
    }
    @Test public void listTagsPreservesDefaultAndExplicitPageSize() throws Exception {
        ListTagsForResourcesRequest request = new ListTagsForResourcesRequest();
        request.setResourceType("project");
        client.listTagsForResources(request);
        wire("POST", "/ListTagsForResources");
        Assert.assertEquals(Integer.valueOf(100), body.getInteger("MaxResults"));

        request.setMaxResults(30);
        client.listTagsForResources(request);
        Assert.assertEquals(Integer.valueOf(30), body.getInteger("MaxResults"));

        request.setMaxResults(null);
        client.listTagsForResources(request);
        Assert.assertEquals(Integer.valueOf(100), body.getInteger("MaxResults"));
    }
    @Test public void manualMergeSupportsZeroAndParsesShards() throws Exception {
        Class<?> type = Class.forName("com.volcengine.model.tls.request.ManualMergeShardRequest");
        Object r = type.getConstructor(String.class, Integer.class).newInstance("topic", 0);
        Object response = TLSLogClient.class.getMethod("manualMergeShard", type).invoke(client, r);
        wire("POST", "/ManualMergeShard");
        Assert.assertEquals("topic", body.getString("TopicId")); Assert.assertEquals(Integer.valueOf(0), body.getInteger("ShardId"));
        List<?> shards = (List<?>) response.getClass().getMethod("getShards").invoke(response);
        Assert.assertEquals(1, shards.size());
        Assert.assertEquals("2020-01-01 00:00:00", shards.get(0).getClass().getMethod("getStopWriteTime").invoke(shards.get(0)));
    }
    @Test public void createScheduleSql() throws Exception {
        com.volcengine.model.tls.request.RequestCycle cycle = new com.volcengine.model.tls.request.RequestCycle(); cycle.setType("Period"); cycle.setTime(5);
        CreateScheduleSqlTaskRequest r = new CreateScheduleSqlTaskRequest("name", "source", "dest", 1L, "-5m,0m", "*", cycle, 0);
        CreateScheduleSqlTaskResponse response = client.createScheduleSqlTask(r);
        wire("POST", "/CreateScheduleSqlTask");
        Assert.assertEquals("source", body.getString("TopicID")); Assert.assertEquals("dest", body.getString("DestTopicID"));
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("Status")); Assert.assertEquals(Integer.valueOf(0), body.getInteger("TaskType"));
        Assert.assertEquals("task", response.getTaskId());
    }
    @Test public void deleteScheduleSqlPreservesAliasWithoutExtraJsonField() throws Exception {
        DeleteScheduleSqlTaskRequest r = new DeleteScheduleSqlTaskRequest(); r.setScheduleSqlTaskId("task");
        Assert.assertEquals("task", r.getScheduleSqlTaskId()); Assert.assertEquals("task", r.getTaskId());
        client.deleteScheduleSqlTask(r);
        wire("DELETE", "/DeleteScheduleSqlTask");
        Assert.assertEquals(1, body.size()); Assert.assertEquals("task", body.getString("TaskId"));
    }
    @Test public void describeScheduleSqlReadsTaskIdFromQuery() throws Exception {
        DescribeScheduleSqlTaskRequest r = new DescribeScheduleSqlTaskRequest(); r.setTaskId("task");
        DescribeScheduleSqlTaskResponse response = client.describeScheduleSqlTask(r);
        wire("GET", "/DescribeScheduleSqlTask"); queryIs("TaskId", "task"); Assert.assertTrue(body.isEmpty());
        Assert.assertEquals("task", response.getTaskId());
    }
    @Test public void describeScheduleSqlListReadsQueryAndResponse() throws Exception {
        DescribeScheduleSqlTasksRequest r = new DescribeScheduleSqlTasksRequest();
        r.setProjectId("project"); r.setProjectName("name"); r.setTopicId("source"); r.setSourceTopicName("source-name");
        r.setTaskId("task"); r.setTaskName("task-name"); r.setStatus("0"); r.setPageNumber(1); r.setPageSize(20);
        DescribeScheduleSqlTasksResponse response = client.describeScheduleSqlTasks(r);
        wire("GET", "/DescribeScheduleSqlTasks");
        queryIs("ProjectId", "project"); queryIs("ProjectName", "name"); queryIs("TopicId", "source");
        queryIs("SourceTopicName", "source-name"); queryIs("TaskId", "task"); queryIs("TaskName", "task-name");
        queryIs("Status", "0"); queryIs("PageNumber", "1"); queryIs("PageSize", "20");
        Assert.assertTrue(body.isEmpty()); Assert.assertEquals(1, response.getTotal());
        Assert.assertEquals(1, response.getTasks().size());
        Assert.assertEquals("listed-task", response.getTasks().get(0).getTaskId());
        Assert.assertEquals(Integer.valueOf(0), response.getTasks().get(0).getStatus());
        Assert.assertEquals("source-topic", response.getTasks().get(0).getSourceTopicId());
        Assert.assertEquals("dest-project", response.getTasks().get(0).getDestProjectId());
    }
    @Test public void searchTracesSendsBodyAndReadsResponse() throws Exception {
        TraceQueryParameters q = new TraceQueryParameters(); q.setLimit(10);
        SearchTracesRequest r = new SearchTracesRequest(); r.setTraceInstanceId("instance"); r.setQuery(q);
        SearchTracesResponse response = client.searchTraces(r);
        wire("POST", "/SearchTraces");
        Assert.assertEquals("instance", body.getString("TraceInstanceId")); Assert.assertEquals(Integer.valueOf(10), body.getJSONObject("Query").getInteger("Limit"));
        Assert.assertEquals(Integer.valueOf(1), response.getTotal());
    }
    @Test public void etlListReadsTargetConnectionAndMediaSettings() throws Exception {
        successBody = "{\"Total\":1,\"Tasks\":[{\"TaskId\":\"task\",\"TargetResources\":["
                + "{\"Alias\":\"remote\",\"TopicId\":\"remote-topic\",\"Region\":\"cn-shanghai\","
                + "\"RoleTrn\":\"trn:iam::123:role/tls\",\"ServiceTrn\":\"trn:iam::123:role/service\","
                + "\"ProxyPoint\":\"fixture-proxy\",\"Endpoint\":\"https://offline.invalid\",\"EnableMedia\":false},"
                + "{\"Alias\":\"local\",\"TopicId\":\"local-topic\",\"Region\":\"cn-beijing\",\"EnableMedia\":true},"
                + "{\"Alias\":\"legacy\",\"TopicId\":\"legacy-topic\",\"Region\":\"cn-beijing\"}]}]}";
        DescribeETLTasksResponse response = client.describeETLTasks(new DescribeETLTasksRequest());
        wire("GET", "/DescribeETLTasks");
        List<TargetResources> targets = response.getTasks().get(0).getTargetResources();
        Assert.assertEquals(3, targets.size());
        TargetResources remote = targets.get(0);
        Assert.assertEquals("remote", remote.getAlias());
        Assert.assertEquals("remote-topic", remote.getTopicId());
        Assert.assertEquals("cn-shanghai", remote.getRegion());
        Assert.assertEquals("trn:iam::123:role/tls", remote.getRoleTrn());
        Assert.assertEquals("trn:iam::123:role/service", remote.getServiceTrn());
        Assert.assertEquals("fixture-proxy", remote.getProxyPoint());
        Assert.assertEquals("https://offline.invalid", remote.getEndpoint());
        Assert.assertEquals(Boolean.FALSE, remote.getEnableMedia());
        Assert.assertEquals(Boolean.TRUE, targets.get(1).getEnableMedia());
        Assert.assertNull(targets.get(2).getEnableMedia());
    }

    @Test public void etlFiltersAreSentInQuery() throws Exception {
        DescribeETLTasksRequest r = new DescribeETLTasksRequest();
        r.setProjectId("project"); r.setProjectName("name"); r.setIamProjectName("iam"); r.setSourceTopicId("source"); r.setSourceTopicName("source-name");
        client.describeETLTasks(r);
        wire("GET", "/DescribeETLTasks");
        queryIs("ProjectId", "project"); queryIs("ProjectName", "name"); queryIs("IamProjectName", "iam");
        queryIs("SourceTopicId", "source"); queryIs("SourceTopicName", "source-name");
    }
    @Test public void consumerGroupsSendsOnlyProvidedFilters() throws Exception {
        DescribeConsumerGroupsRequest request = new DescribeConsumerGroupsRequest();
        client.describeConsumerGroups(request);
        wire("GET", "/DescribeConsumerGroups");
        Assert.assertTrue(URLEncodedUtils.parse(captured.getURI(), StandardCharsets.UTF_8).isEmpty());
        Assert.assertTrue(body.isEmpty());

        request.setTopicId("topic");
        client.describeConsumerGroups(request);
        wire("GET", "/DescribeConsumerGroups");
        queryIs("ProjectId");
        queryIs("TopicId", "topic");
        Assert.assertEquals(1, URLEncodedUtils.parse(captured.getURI(), StandardCharsets.UTF_8).size());

        request.setProjectID("project");
        request.setProjectName("project name");
        request.setTopicName("topic name");
        request.setConsumerGroupName("consumer group");
        request.setIamProjectName("iam");
        request.setPageNumber(2);
        request.setPageSize(30);
        DescribeConsumerGroupsResponse result = client.describeConsumerGroups(request);
        wire("GET", "/DescribeConsumerGroups");
        queryIs("ProjectId", "project");
        queryIs("ProjectName", "project name");
        queryIs("TopicId", "topic");
        queryIs("TopicName", "topic name");
        queryIs("ConsumerGroupName", "consumer group");
        queryIs("IamProjectName", "iam");
        queryIs("PageNumber", "2");
        queryIs("PageSize", "30");
        Assert.assertEquals(8, URLEncodedUtils.parse(captured.getURI(), StandardCharsets.UTF_8).size());
        Assert.assertEquals(Integer.valueOf(3), result.getTotal());
        Assert.assertEquals("project", result.getConsumerGroups().get(0).getProjectID());
        Assert.assertEquals(Arrays.asList("current-topic"), result.getConsumerGroups().get(0).getTopicId());
        Assert.assertNotNull(result.getConsumerGroups().get(1).getTopicId());
        Assert.assertTrue(result.getConsumerGroups().get(1).getTopicId().isEmpty());
        Assert.assertEquals(Arrays.asList("legacy-topic"), result.getConsumerGroups().get(2).getTopicId());
    }
    public static class LegacyProjects extends DescribeProjectsRequest {
        @JSONField(name = "TopicTypes") public String getTopicTypes() { return "log,metric"; }
    }
    @Test public void projectLegacyStringGetterRemainsCompatible() throws Exception {
        LegacyProjects r = new LegacyProjects(); r.setTopicTypes(Arrays.asList(0, 2));
        Assert.assertEquals("log,metric", r.getTopicTypes());
        client.describeProjects(r); wire("GET", "/DescribeProjects"); queryIs("TopicTypes", "0", "2");
    }
    @Test public void projectTopicTypesRepeatIntegerQuery() throws Exception {
        DescribeProjectsRequest r = new DescribeProjectsRequest();
        Method setter = r.getClass().getMethod("setTopicTypes", List.class);
        setter.invoke(r, Arrays.asList(0, 2));
        client.describeProjects(r); wire("GET", "/DescribeProjects"); queryIs("TopicTypes", "0", "2");
    }
    @Test public void modifyTopicOmittedAndExplicitFalseAreDistinct() throws Exception {
        ModifyTopicRequest r = new ModifyTopicRequest(); r.setTopicId("topic"); r.setDescription("changed");
        Assert.assertFalse(r.isEnableHotTtl()); client.modifyTopic(r); wire("PUT", "/ModifyTopic");
        Assert.assertFalse("unset flag", body.containsKey("EnableHotTtl"));
        r.setEnableHotTtl(false); Assert.assertFalse(r.isEnableHotTtl()); client.modifyTopic(r);
        Assert.assertEquals(Boolean.FALSE, body.getBoolean("EnableHotTtl")); Assert.assertTrue(body.containsKey("EnableHotTtl"));
        r.setEnableHotTtl(true); Assert.assertTrue(r.isEnableHotTtl()); client.modifyTopic(r);
        Assert.assertEquals(Boolean.TRUE, body.getBoolean("EnableHotTtl"));
        Assert.assertEquals(3, body.size());
    }
    public static class LegacyEnabledTopic extends ModifyTopicRequest {
        @Override public boolean isEnableHotTtl() { return true; }
    }
    @Test public void modifyTopicKeepsOverriddenTrueGetter() throws Exception {
        LegacyEnabledTopic r = new LegacyEnabledTopic(); r.setTopicId("topic");
        client.modifyTopic(r); wire("PUT", "/ModifyTopic");
        Assert.assertEquals(Boolean.TRUE, body.getBoolean("EnableHotTtl"));
    }
    public static class LegacyConsume extends ConsumeLogsRequest {
        @JSONField(name = "LogCount") public int getLogCount() { return 100; }
        @JSONField(name = "Size") public int getSize() { return 1048576; }
    }
    @Test public void consumeLegacySubclassGettersRemainUsable() throws Exception {
        LegacyConsume r = new LegacyConsume();
        r.setTopicId("topic"); r.setShardId(0); r.setCursor("cursor"); r.setOrigin(false);
        JSONObject legacyJson = JSON.parseObject(JSON.toJSONString(r));
        Assert.assertEquals(Integer.valueOf(100), legacyJson.getInteger("LogCount"));
        Assert.assertEquals(Integer.valueOf(1048576), legacyJson.getInteger("Size"));
        client.consumeLogs(r); wire("GET", "/ConsumeLogs");
        Assert.assertEquals(Integer.valueOf(100), body.getInteger("LogCount"));
        Assert.assertEquals(Integer.valueOf(1048576), body.getInteger("Size"));
        r.setLogCount(0); r.setSize(0); client.consumeLogs(r);
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("LogCount"));
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("Size"));
    }
    @Test public void indexValueCarriesDocumentedFieldsAndFalse() throws Exception {
        ValueInfo value = new ValueInfo(); value.setValueType("json");
        value.getClass().getMethod("setIndexSQLAll", Boolean.class).invoke(value, false);
        value.getClass().getMethod("setAutoIndexFlag", Boolean.class).invoke(value, false);
        value.getClass().getMethod("setDescription", String.class).invoke(value, "field description");
        CreateIndexRequest r = new CreateIndexRequest("topic", null, Arrays.asList(new KeyValueInfo("key", value)));
        client.createIndex(r); wire("POST", "/CreateIndex");
        JSONObject v = body.getJSONArray("KeyValue").getJSONObject(0).getJSONObject("Value");
        Assert.assertEquals(Boolean.FALSE, v.getBoolean("IndexSQLAll"));
        Assert.assertEquals(Boolean.FALSE, v.getBoolean("AutoIndexFlag"));
        Assert.assertEquals("field description", v.getString("Description"));
    }
    private CreateLogBackFlowTaskRequest backflowCreateRequest() {
        LogBackFlowTaskTopicSource topic = new LogBackFlowTaskTopicSource();
        topic.setProjectId("11111111-1111-4111-8111-111111111111");
        topic.setTopicId("22222222-2222-4222-8222-222222222222");
        LogBackFlowTaskSource source = new LogBackFlowTaskSource();
        source.setSourceType("Topic"); source.setLogBackFlowTaskTopicSource(topic);
        LogBackFlowETLTaskInfo etl = new LogBackFlowETLTaskInfo();
        etl.setScript("f_set(\"status\", \"ok\")");
        etl.setTargetResources(Arrays.asList(new TargetResource("target", "33333333-3333-4333-8333-333333333333", null)));
        CreateLogBackFlowTaskRequest create = new CreateLogBackFlowTaskRequest();
        create.setTaskName("sdk-backflow-test");
        create.setBackFlowStartTime(1700000000L);
        create.setLogBackFlowTaskSource(source);
        create.setEtlTaskInfo(etl);
        return create;
    }

    @Test public void backflowListSendsOptionalIamProjectAsQuery() throws Exception {
        for (String project : Arrays.asList(null, "", "specific-project")) {
            DescribeLogBackFlowTasksRequest request = new DescribeLogBackFlowTasksRequest();
            request.setIamProjectName(project);
            client.describeLogBackFlowTasks(request);
            wire("GET", "/DescribeLogBackFlowTasks");
            if (project == null) {
                queryIs("IamProjectName");
            } else {
                queryIs("IamProjectName", project);
            }
            Assert.assertFalse(body.containsKey("IamProjectName"));
        }
    }
    @Test public void backflowCreateAndModifyUseCurrentEtlWireField() throws Exception {
        CreateLogBackFlowTaskRequest create = backflowCreateRequest();
        LogBackFlowETLTaskInfo etl = create.getEtlTaskInfo();
        client.createLogBackFlowTask(create); wire("POST", "/CreateLogBackFlowTask");
        JSONObject etlBody = body.getJSONObject("ETLTaskInfo");
        Assert.assertEquals(etl.getScript(), etlBody.getString("Script"));
        Assert.assertFalse(etlBody.getJSONArray("TargetResources").getJSONObject(0).containsKey("Region"));
        Assert.assertFalse(etlBody.getJSONArray("TargetResources").getJSONObject(0).containsKey("EnableMedia"));
        Assert.assertFalse(body.containsKey("ScheduleSqlTaskInfo"));
        Assert.assertFalse(body.containsKey("QueryParams"));
        Assert.assertFalse(body.containsKey("ShipperToTosInfo"));
        ModifyLogBackFlowTaskRequest modify = new ModifyLogBackFlowTaskRequest(); modify.setTaskId("task"); modify.setEtlTaskInfo(etl);
        client.modifyLogBackFlowTask(modify); wire("PUT", "/ModifyLogBackFlowTask");
        Assert.assertEquals(etl.getScript(), body.getJSONObject("ETLTaskInfo").getString("Script"));
        Assert.assertFalse(body.containsKey("ScheduleSqlTaskInfo"));
    }
    @Test public void backflowCreatePreservesOptionalQueriesAndTos() throws Exception {
        CreateLogBackFlowTaskRequest request = backflowCreateRequest();
        request.setDescription("");
        TargetResource target = request.getEtlTaskInfo().getTargetResources().get(0);
        target.setRegion("cn-beijing");
        target.setEnableMedia(true);
        LogBackFlowQueryField field = new LogBackFlowQueryField();
        field.setColumn("status"); field.setAlias("status");
        LogBackFlowQueryFilter filter = new LogBackFlowQueryFilter();
        filter.setField("status"); filter.setOperator("IN"); filter.setValuesAny(Arrays.<Object>asList(0, false, "ok"));
        LogBackFlowQueryFilter exact = new LogBackFlowQueryFilter();
        exact.setField("status"); exact.setOperator("="); exact.setValue(false);
        LogBackFlowQueryParams params = new LogBackFlowQueryParams();
        params.setFields(Arrays.asList(field)); params.setFilters(Arrays.asList(filter, exact));
        params.setAsc(false); params.setLimit(0); params.setOrder("status");
        request.setQueryParams(params);
        TosShipperInfo tos = new TosShipperInfo();
        tos.setBucket("sdk-backflow-bucket");
        tos.setPrefix("logs/backflow"); tos.setMaxSize(5); tos.setInterval(300);
        tos.setCompress("snappy"); tos.setPartitionFormat("%Y/%m/%d");
        JsonInfo json = new JsonInfo(); json.setEnable(true); json.setEscape(false);
        ContentInfo content = new ContentInfo(); content.setFormat("json"); content.setJsonInfo(json);
        LogBackFlowShipperToTosInfo shipper = new LogBackFlowShipperToTosInfo();
        shipper.setTosShipperInfo(tos); shipper.setContentInfo(content);
        request.setShipperToTosInfo(shipper);
        client.createLogBackFlowTask(request);
        wire("POST", "/CreateLogBackFlowTask");
        Assert.assertEquals("", body.getString("Description"));
        JSONObject wireTarget = body.getJSONObject("ETLTaskInfo").getJSONArray("TargetResources").getJSONObject(0);
        Assert.assertEquals("cn-beijing", wireTarget.getString("Region"));
        Assert.assertEquals(Boolean.TRUE, wireTarget.getBoolean("EnableMedia"));
        Assert.assertFalse(wireTarget.containsKey("ProxyPoint"));
        Assert.assertFalse(wireTarget.containsKey("Endpoint"));
        Assert.assertEquals(JSON.parseObject("{\"Asc\":false,\"Limit\":0,\"Order\":\"status\","
                + "\"Fields\":[{\"Column\":\"status\",\"Alias\":\"status\"}],"
                + "\"Filters\":[{\"Field\":\"status\",\"Operator\":\"IN\",\"Values\":[0,false,\"ok\"]},"
                + "{\"Field\":\"status\",\"Operator\":\"=\",\"Value\":false}]}"),
                body.getJSONObject("QueryParams"));
        Assert.assertEquals(JSON.parseObject("{\"TosShipperInfo\":{\"Bucket\":\"sdk-backflow-bucket\","
                + "\"Prefix\":\"logs/backflow\",\"MaxSize\":5,\"Interval\":300,\"Compress\":\"snappy\","
                + "\"PartitionFormat\":\"%Y/%m/%d\"},"
                + "\"ContentInfo\":{\"Format\":\"json\",\"JsonInfo\":{\"Enable\":true,\"Escape\":false}}}"),
                body.getJSONObject("ShipperToTosInfo"));
    }
    @Test public void backflowCreateRejectsRetiredSqlAndRoleTrnBeforeSending() throws Exception {
        CreateLogBackFlowTaskRequest request = backflowCreateRequest();
        LogBackFlowETLTaskInfo etl = request.getEtlTaskInfo();
        request.setScheduleSqlTaskInfo(new LogBackFlowScheduleSqlTaskInfo());
        for (LogBackFlowETLTaskInfo suppliedEtl : Arrays.asList(null, etl)) {
            request.setEtlTaskInfo(suppliedEtl);
            assertBackflowCreateRejected(request, "ScheduleSqlTaskInfo");
        }
        request.setScheduleSqlTaskInfo(null);
        request.setEtlTaskInfo(etl);
        TargetResource target = etl.getTargetResources().get(0);
        for (String role : Arrays.asList("", "trn:iam::123:role/backflow")) {
            target.setRoleTrn(role);
            assertBackflowCreateRejected(request, null);
        }
        target.setRoleTrn(null);
        etl.setTargetResources(Arrays.asList(target, new TargetResource("second",
                "44444444-4444-4444-8444-444444444444", null)));
        assertBackflowCreateRejected(request, null);
    }

    private void assertBackflowCreateRejected(CreateLogBackFlowTaskRequest request, String field) throws Exception {
        Assert.assertFalse(request.CheckValidation());
        try {
            client.createLogBackFlowTask(request);
            Assert.fail("Invalid backflow create must fail before signing");
        } catch (LogException e) {
            Assert.assertEquals("InvalidArgument", e.getErrorCode());
            if (field != null) {
                Assert.assertTrue(e.getErrorMessage(), e.getErrorMessage().contains(field));
            }
        }
        Assert.assertNull(captured);
    }
    @Test public void consumeLimitsOmitNullAndPreserveZero() throws Exception {
        ConsumeLogsRequest r = new ConsumeLogsRequest(); r.setTopicId("topic"); r.setShardId(0); r.setCursor("cursor"); r.setOrigin(false);
        client.consumeLogs(r); wire("GET", "/ConsumeLogs");
        Assert.assertFalse(body.containsKey("LogCount")); Assert.assertFalse(body.containsKey("Size"));
        r.getClass().getMethod("setLogCount", Integer.class).invoke(r, 0);
        r.getClass().getMethod("setSize", Integer.class).invoke(r, 0);
        client.consumeLogs(r); wire("GET", "/ConsumeLogs");
        Assert.assertEquals(Integer.valueOf(0), body.getInteger("LogCount")); Assert.assertEquals(Integer.valueOf(0), body.getInteger("Size"));
        r.getClass().getMethod("setLogCount", Integer.class).invoke(r, new Object[] {null});
        r.getClass().getMethod("setSize", Integer.class).invoke(r, new Object[] {null});
        client.consumeLogs(r); Assert.assertFalse(body.containsKey("LogCount")); Assert.assertFalse(body.containsKey("Size"));
    }
}
