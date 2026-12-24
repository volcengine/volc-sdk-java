package com.volcengine.service.tls;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.serializer.NameFilter;
import com.alibaba.fastjson.serializer.PropertyFilter;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.volcengine.error.SdkError;
import com.volcengine.model.ApiInfo;
import com.volcengine.model.response.RawResponse;
import com.volcengine.model.tls.ClientConfig;
import com.volcengine.model.tls.Const;
import com.volcengine.model.tls.DescribeRulesRequest;
import com.volcengine.model.tls.exception.LogException;
import com.volcengine.model.tls.pb.PutLogRequest;
import com.volcengine.model.tls.request.*;
import com.volcengine.model.tls.response.*;
import com.volcengine.model.tls.RetryDecider;
import com.volcengine.model.tls.RetryPolicy;
import com.volcengine.model.tls.util.AdaptorUtil;
import com.volcengine.model.tls.util.MessageUtil;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.http.Header;
import org.apache.http.NameValuePair;
import org.apache.http.client.HttpClient;
import org.apache.http.conn.HttpClientConnectionManager;
import org.apache.http.message.BasicHeader;
import org.apache.http.message.BasicNameValuePair;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import static com.volcengine.model.tls.Const.*;
import static com.volcengine.model.tls.producer.ProducerConfig.EXTERNAL_ERROR;
import static com.volcengine.model.tls.producer.ProducerConfig.TOO_MANY_REQUEST_ERROR;

public class TLSLogClientImpl implements TLSLogClient {
    private static final Log LOG = LogFactory.getLog(TLSLogClientImpl.class);
    private static final String TLS_LOG_DATA_TYPE = "x-tls-log-data-type";
    private static final String TLS_MULTI_TOPIC_SEARCH = "X-Tls-IsMultiTopicSearch";
    private static final NameFilter ALARM_RECEIVER_WEBHOOK_HEADERS =
            (object, name, value) -> object instanceof com.volcengine.model.tls.GeneralWebhookHeaderKV
                    ? name.toLowerCase(Locale.ROOT) : name;

    static {
        JSON.DEFAULT_GENERATE_FEATURE |= SerializerFeature.DisableCircularReferenceDetect.getMask();
    }

    /**
     * L4-D5：改为 static final，杜绝 setTimeout 改写静态字段造成的跨实例污染。
     * 重试总预算的兜底优先使用 httpRequest.getSocketTimeoutMs() 实例域。
     */
    public static final int DEFAULT_REQUEST_TIMEOUT_MS = 90 * 1000;
    private ClientConfig config;
    private final TLSHttpUtil httpRequest;
    private boolean localValidationOnly;
    private boolean producerOwnsPutLogsRetry;

    /**
     * L4-D10：用户自定义 HTTP header 容器，与 Go SDK CommonRequest.Headers 对齐。
     * 合并语义：user-first → SDK overrides——用户 header 先写入，SDK 内部 header
     * （API 版本、Content-Type、SourceType、Authorization 等）后写覆盖，
     * 用户无法借此绕过 SDK 必要协议字段。
     * 多线程可见性：使用 volatile 引用 + 不可变快照（每次 setter 整体替换），
     * 中途读到旧/新快照都自洽。
     */
    private volatile Map<String, String> customHeaders = java.util.Collections.emptyMap();

    public TLSLogClientImpl(TLSHttpUtil util, ClientConfig config) {
        this.httpRequest = util;
        this.config = config;
        this.localValidationOnly = config.isLocalValidationOnly();
        this.httpRequest.setApiKey(config.getApiKey());

        this.httpRequest.setSocketTimeout(60000);
        this.httpRequest.setConnectionTimeout(60000);
    }

    void useProducerManagedRetryOwner() {
        this.producerOwnsPutLogsRetry = true;
    }

    @Override
    public void configClient(ClientConfig config) {
        this.config = config;
        this.localValidationOnly = config.isLocalValidationOnly();
        httpRequest.setServiceInfo(ClientConfig.initServiceInfo(config));
        httpRequest.setApiKey(config.getApiKey());
    }

    @Override
    public void setHttpClient(HttpClient httpClient) {
        httpRequest.setHttpClient(httpClient);
    }

    @Override
    public void setHttpClientConnectionManager(HttpClientConnectionManager connectionManager,
                                               boolean disableContentCompression) {
        httpRequest.setHttpClientConnectionManager(connectionManager, disableContentCompression);
    }

    @Override
    public void close() {
        httpRequest.destroy();
        httpRequest.getHttpClient().getConnectionManager().shutdown();
    }

    @Override
    public void resetAccessKeyToken(String accessKeyID, String accessKeySecret, String securityToken) {
        httpRequest.setAccessKey(accessKeyID);
        httpRequest.setSecretKey(accessKeySecret);
        httpRequest.setSessionToken(securityToken);
    }

    @Override
    public void setApiKey(String apiKey) {
        config.setApiKey(apiKey);
        httpRequest.setApiKey(apiKey);
    }

    /**
     * @param socketTimeout     time ms
     * @param connectionTimeout time ms
     */
    @Override
    public void setTimeout(int socketTimeout, int connectionTimeout) {
        httpRequest.setSocketTimeout(socketTimeout);
        httpRequest.setConnectionTimeout(connectionTimeout);
        // L4-D5：不再改写 DEFAULT_REQUEST_TIMEOUT_MS，避免污染其他实例。
    }

    @Override
    public PutLogsResponse putLogs(PutLogsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        int logCnt = 0;
        long maxLogTime = Long.MIN_VALUE;
        long minLogTime = Long.MAX_VALUE;
        boolean useProvidedStats = request.getLogCount() != null
                && request.getEarliestLogTime() != null
                && request.getLatestLogTime() != null;

        if (useProvidedStats) {
            logCnt = request.getLogCount();
            minLogTime = request.getEarliestLogTime();
            maxLogTime = request.getLatestLogTime();
        } else {
            PutLogRequest.LogGroupList.Builder listBuilder = request.getLogGroupList().toBuilder();
            for (int groupIndex = 0; groupIndex < listBuilder.getLogGroupsCount(); groupIndex++) {
                PutLogRequest.LogGroup.Builder groupBuilder = listBuilder.getLogGroupsBuilder(groupIndex);
                for (int logIndex = 0; logIndex < groupBuilder.getLogsCount(); logIndex++) {
                    PutLogRequest.Log log = groupBuilder.getLogs(logIndex);
                    long time = log.getTime();
                    if (time <= 0) {
                        time = System.currentTimeMillis();
                        groupBuilder.setLogs(logIndex, log.toBuilder().setTime(time).build());
                    }
                    long normalizedTime;
                    if (time < 1e10) { // s
                        normalizedTime = time * 1000;
                    } else if (time < 1e15) { // ms
                        normalizedTime = time;
                    } else { // ns
                        normalizedTime = time / 1_000_000;
                    }
                    maxLogTime = Math.max(maxLogTime, normalizedTime);
                    minLogTime = Math.min(minLogTime, normalizedTime);
                    logCnt++;
                }
            }
            request.setLogGroupList(listBuilder.build());
        }

        if (logCnt == 0) {
            throw new LogException("InvalidArgument", "Invalid log num, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        HashMap<String, String> headers = new HashMap<>();
        if (request.getHashKey() != null) {
            headers.put(X_TLS_HASHKEY, request.getHashKey());
        }
        String compressType = request.getCompressType();
        if (compressType != null) {
            headers.put(X_TLS_COMPRESS_TYPE, compressType);
        }
        
        // 设置请求体原始大小
        if (request.getBodyRawSize() != null) {
            headers.put(X_TLS_BODY_RAW_SIZE, request.getBodyRawSize());
        } else if (compressType != null) {
            headers.put(X_TLS_BODY_RAW_SIZE, String.valueOf(request.getLogGroupList().toByteArray().length));
        }
        
        // 设置Content-MD5
        if (request.getContentMd5() != null) {
            headers.put(HEADER_CONTENT_MD5, request.getContentMd5());
        }

        headers.put(Log_Count_Header, String.valueOf(logCnt));
        headers.put(Earliest_Log_Time_Header, String.valueOf(minLogTime));
        headers.put(Latest_Log_Time_Header, String.valueOf(maxLogTime));

        // 2、check sum and sendRequest
        RawResponse rawResponse = doProtoRetryRequest(PUT_LOGS, params, headers, request.getLogGroupList().toByteArray(), compressType);
        // 3、parse response
        return new PutLogsResponse(rawResponse.getHeaders());
    }

    @Override
    public PutLogsResponse putLogsV2(PutLogsRequestV2 request) throws LogException {
        // 1、check params, topic id is required params
        if (request == null || StringUtils.isEmpty(request.getTopicId()) || request.getLogs() == null || request.getLogs().isEmpty()) {
            throw new LogException("InvalidArgument", "Request is:" + request, null);
        }

        PutLogRequest.LogGroupList logGroupList = AdaptorUtil.logItems2PbGroupList(
            request.getPath(),
            request.getSource(),
            request.getLogs()
        );

        PutLogsRequest putlogsRequest = new PutLogsRequest(logGroupList, request.getTopicId());
        putlogsRequest.setHashKey(request.getHashKey());
        putlogsRequest.setCompressType(request.getCompressType());

        return putLogs(putlogsRequest);
    }

    @Override
    public DeleteShipperResponse deleteShipper(DeleteShipperRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_SHIPPER, new ArrayList<>(), requestBody);
        // 3、parse response
        return new DeleteShipperResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeShipperResponse describeShipper(DescribeShipperRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair("ShipperId", request.getShipperId()));
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_SHIPPER, params, Const.EMPTY_JSON);
        // 3、parse response
        return new DescribeShipperResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeShipperResponse.class);
    }

    @Override
    public CreateShipperResponse createShipper(CreateShipperRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_SHIPPER, new ArrayList<>(), requestBody);
        // 3、parse response
        return new CreateShipperResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateShipperResponse.class);
    }

    @Override
    public DescribeShippersResponse describeShippers(DescribeShippersRequest request) throws LogException {
        // 1. validate request
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (request.getProjectId() != null) {
                params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
            }
            if (request.getProjectName() != null) {
                params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
            }
            if (request.getIamProjectName() != null) {
                params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
            }
            if (request.getPageNumber() != null) {
                params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
            }
            if (request.getPageSize() != null) {
                params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
            }
            if (request.getShipperName() != null) {
                params.add(new BasicNameValuePair(SHIPPER_NAME, request.getShipperName()));
            }
            if (request.getShipperId() != null) {
                params.add(new BasicNameValuePair(SHIPPER_ID, request.getShipperId()));
            }
            if (request.getTopicName() != null) {
                params.add(new BasicNameValuePair(TOPIC_NAME, request.getTopicName()));
            }
            if (request.getTopicId() != null) {
                params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
            }
            if (request.getShipperType() != null) {
                params.add(new BasicNameValuePair(SHIPPER_TYPE, request.getShipperType()));
            }
        }

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_SHIPPERS, params, Const.EMPTY_JSON);
        // 4. parse response
        return new DescribeShippersResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeShippersResponse.class);
    }

    @Override
    public ModifyShipperResponse modifyShipper(ModifyShipperRequest request) throws LogException {
        // 1. validate request
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 2. prepare request
        // DescribeShipper's primitive getter exposes an open-ended task as zero.
        String requestBody = Long.valueOf(0L).equals(request.getShipperEndTime())
                ? JSON.toJSONString(request, (PropertyFilter) (source, name, value) ->
                        source != request || !SHIPPER_END_TIME.equals(name))
                : JSONObject.toJSONString(request);
        // 3. send request
        RawResponse rawResponse = sendJsonRequest(MODIFY_SHIPPER, new ArrayList<>(), requestBody);
        // 4. parse response
        return new ModifyShipperResponse(rawResponse.getHeaders());
    }

    @Override
    public TagResourcesResponse tagResources(TagResourcesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.TAG_RESOURCES, new ArrayList<>(), requestBody);

        // 3、parse response
        return new TagResourcesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), TagResourcesResponse.class);
    }

    @Override
    public AddTagsToResourceResponse addTagsToResource(AddTagsToResourceRequest request) throws LogException {
        if (request == null || !request.checkValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.ADD_TAGS_TO_RESOURCE, new ArrayList<>(), requestBody);
        // 3、parse response
        return new AddTagsToResourceResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), AddTagsToResourceResponse.class);
    }

    @Override
    public UntagResourcesResponse untagResources(UntagResourcesRequest request) throws LogException {
        if (request == null || !request.checkValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(UNTAG_RESOURCES, new ArrayList<>(), requestBody);
        // 3、parse response
        return new UntagResourcesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), UntagResourcesResponse.class);
    }

    @Override
    public ListTagsForResourcesResponse listTagsForResources(ListTagsForResourcesRequest request) throws LogException {
        if (request == null || !request.checkValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.LIST_TAGS_FOR_RESOURCES, new ArrayList<>(), requestBody);
        // 3、parse response
        return new ListTagsForResourcesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ListTagsForResourcesResponse.class);
    }


    @Override
    public DescribeCursorResponse describeCursor(DescribeCursorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        params.add(new BasicNameValuePair(SHARD_ID, String.valueOf(request.getShardId())));
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_CURSOR, params, requestBody);
        // 3、parse response
        return new DescribeCursorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeCursorResponse.class);
    }

    @Override
    public DescribeCursorTimeResponse describeCursorTime(DescribeCursorTimeRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        params.add(new BasicNameValuePair(SHARD_ID, String.valueOf(request.getShardId())));
        JSONObject body = new JSONObject();
        body.put(CURSOR, request.getCursor());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_CURSOR_TIME, params, body.toJSONString());
        return new DescribeCursorTimeResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeCursorTimeResponse.class);
    }

    @Override
    public ConsumeLogsResponse consumeLogs(ConsumeLogsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        Long offset = request.getOffset();
        if (offset != null && offset != 0L) {
            throw new LogException("InvalidArgument", "Offset is not supported for cursor consumption", null);
        }
        if (request.getProcessorId() != null && Boolean.TRUE.equals(request.isOrigin())) {
            throw new LogException("InvalidArgument", "ProcessorId cannot be used with original consumption", null);
        }
        boolean origin = Boolean.TRUE.equals(request.isOrigin());

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        params.add(new BasicNameValuePair(SHARD_ID, String.valueOf(request.getShardId())));
        String requestBody = JSONObject.toJSONString(request);
        Integer logCount = request.logCountLimit();
        Integer size = request.sizeLimit();
        if (offset != null || logCount != null || size != null) {
            JSONObject body = JSON.parseObject(requestBody);
            body.remove(OFFSET);
            if (logCount != null) {
                body.put(LOG_COUNT, logCount);
            }
            if (size != null) {
                body.put("Size", size);
            }
            requestBody = body.toJSONString();
        }

        HashMap<String, String> headers = new HashMap<>();
        if (request.getConsumerGroupName() != null) {
            headers.put(CONSUMER_GROUP_NAME, request.getConsumerGroupName());
        }
        if (request.getConsumerName() != null) {
            headers.put(CONSUMER_NAME, request.getConsumerName());
        }

        String compression = request.getCompression();
        RawResponse rawResponse = sendJsonRequest(origin ? CONSUME_ORIGIN_LOGS : CONSUME_LOGS,
                params, requestBody, headers);
        ConsumeLogsResponse response = new ConsumeLogsResponse(rawResponse.getHeaders(), compression, origin);
        try {
            return response.deSerialize(rawResponse.getData(), ConsumeLogsResponse.class);
        } catch (LogException decodeFailure) {
            String dataType = response.getFirstHeader(TLS_LOG_DATA_TYPE);
            if (!response.isOrigin() || (dataType != null && !"PB".equals(dataType))
                    || Thread.currentThread().isInterrupted()) {
                throw decodeFailure;
            }
            // Start at the same cursor. ConsumeLogs applies the server's current invalid IO policy.
            try {
                RawResponse fallback = sendJsonRequest(CONSUME_LOGS, params, requestBody, headers);
                ConsumeLogsResponse recovered = new ConsumeLogsResponse(fallback.getHeaders(), compression, false)
                        .deSerialize(fallback.getData(), ConsumeLogsResponse.class);
                LOG.warn("Read original response " + decodeFailure.getRequestId()
                        + " again through ConsumeLogs response " + recovered.getRequestId(), decodeFailure);
                return recovered;
            } catch (LogException fallbackFailure) {
                fallbackFailure.addSuppressed(decodeFailure);
                throw fallbackFailure;
            }
        }
    }

    @Override
    public SearchLogsResponse searchLogs(SearchLogsRequest request) throws LogException {
        RawResponse rawResponse = sendSearchLogsRequest(request, API_VERSION_V_0_2_0);
        return new SearchLogsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), SearchLogsResponse.class);
    }

    @Override
    public SearchLogsResponseV2 searchLogsV2(SearchLogsRequest request) throws LogException {
        RawResponse rawResponse = sendSearchLogsRequest(request, API_VERSION_V_0_3_0);
        return new SearchLogsResponseV2(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), SearchLogsResponseV2.class);
    }

    private RawResponse sendSearchLogsRequest(SearchLogsRequest request, String apiVersion) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        Map<String, String> headers = new HashMap<>();
        headers.put(HEADER_API_VERSION, apiVersion);
        if (Boolean.TRUE.equals(request.getHighLight())) {
            headers.put(SOURCE_TYPE, "front");
        }
        if (request.getRegionTopics() != null && !request.getRegionTopics().isEmpty()) {
            headers.put(TLS_MULTI_TOPIC_SEARCH, "true");
        }
        return sendJsonRequest(SEARCH_LOGS, new ArrayList<>(), JSONObject.toJSONString(request), headers);
    }

    @Override
    public DescribeShardsResponse describeShards(DescribeShardsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_SHARDS, params, Const.EMPTY_JSON);
        // 3、parse response
        return new DescribeShardsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeShardsResponse.class);
    }

    @Override
    public DescribeLogContextResponse describeLogContext(DescribeLogContextRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 2. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_LOG_CONTEXT, params, requestBody);

        // 3. parse response
        return new DescribeLogContextResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeLogContextResponse.class);
    }

    @Override
    public WebTracksResponse webTracks(WebTracksRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String compressType = request.getCompressType();
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (StringUtils.isNotEmpty(request.getTopicId())) {
                params.add(new BasicNameValuePair(TOPIC_ID, String.valueOf(request.getTopicId())));
            }
            if (StringUtils.isNotEmpty(request.getProjectId())) {
                params.add(new BasicNameValuePair(PROJECT_ID, String.valueOf(request.getProjectId())));
            }
        }
        byte[] requestBody = JSONObject.toJSONString(request).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        HashMap<String, String> headers = new HashMap<>();
        {
            headers.put("Content-Type", "application/json");
            headers.put(X_TLS_BODY_RAW_SIZE, String.valueOf(requestBody.length));
            if (compressType != null) {
                headers.put(X_TLS_COMPRESS_TYPE, compressType);
            }
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = doProtoRetryRequest(WEB_TRACKS, params, headers, requestBody, compressType);

        // 3、parse response
        return new WebTracksResponse(rawResponse.getHeaders());
    }

    @Override
    @Deprecated
    public DescribeHistogramResponse describeHistogram(DescribeHistogramRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 2. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HISTOGRAM, params, requestBody);

        // 3. parse response
        return new DescribeHistogramResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHistogramResponse.class);
    }

    public DescribeHistogramV1Response describeHistogramV1(DescribeHistogramV1Request request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);
        Map<String, String> headers = new HashMap<>();
        if (request.getRegionTopics() != null && !request.getRegionTopics().isEmpty()) {
            headers.put(TLS_MULTI_TOPIC_SEARCH, "true");
        }

        // 2. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HISTOGRAM_V1, params, requestBody, headers);
        // 3. parse response
        return new DescribeHistogramV1Response(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHistogramV1Response.class);
    }

    /**
     * @param request:projectName、region are required，description of project is optional
     * @return CreateProjectResponse:requestId and projectId
     * @throws LogException
     */
    @Override
    public CreateProjectResponse createProject(CreateProjectRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_PROJECT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateProjectResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateProjectResponse.class);
    }

    private RawResponse sendJsonRequest(String path, ArrayList<NameValuePair> query, String requestBody) throws LogException {
        return sendJsonRequest(path, query, requestBody, new HashMap<>());
    }

    private void addParam(ArrayList<NameValuePair> params, String name, Object value) {
        if (value != null) {
            params.add(new BasicNameValuePair(name, String.valueOf(value)));
        }
    }

    private RawResponse sendJsonRequest(String path, ArrayList<NameValuePair> query, String requestBody, Map<String, String> headers) throws LogException {
        if (requestBody != null) {
            checkMd5(path, requestBody.getBytes(), headers);
        }

        if (headers == null) {
            headers = new HashMap<>();
        }
        // L4-D10：与 Go SDK assembleHeader 对齐：user-first → SDK overrides。
        // 用户自定义 header 先写入，SDK 内部 header（HEADER_API_VERSION、SourceType、Content-Type 等）
        // 后写覆盖，确保协议字段不被业务覆盖。
        Map<String, String> userHeaders = this.customHeaders;
        if (!userHeaders.isEmpty()) {
            Map<String, String> merged = new HashMap<>(userHeaders);
            if (headers.containsKey(TLS_MULTI_TOPIC_SEARCH)) {
                merged.keySet().removeIf(TLS_MULTI_TOPIC_SEARCH::equalsIgnoreCase);
            }
            merged.putAll(headers);
            headers = merged;
        }
        // 默认api版本0.3.0，如果用户有header使用用户自定义的
        if (!headers.containsKey(HEADER_API_VERSION)) {
            headers.put(HEADER_API_VERSION, this.config.getApiVersion());
        }
        ensureCredentialForRequest(path);

        if (localValidationOnly) {
            return new RawResponse(EMPTY_JSON.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    SdkError.SUCCESS.getNumber(), null, null, HTTP_STATUS_OK);
        }

        RawResponse rawResponse = doRetryRequest(path, query, requestBody, headers);
        if (rawResponse.getCode() != SdkError.SUCCESS.getNumber()) {
            String[] error = getError(rawResponse);
            throw new LogException(rawResponse.getHttpCode(), error[0], error[1], rawResponse.getFirstHeader(X_TLS_REQUESTID));
        }
        return rawResponse;
    }

    private void mergeHeaders(String path, Map<String, String> headers) {
        if (headers == null) {
            headers = new HashMap<>();
        }
        // 默认api版本0.3.0，如果用户有header使用用户自定义的
        if (!headers.containsKey(HEADER_API_VERSION)) {
            headers.put(HEADER_API_VERSION, this.config.getApiVersion());
        }
        Map<String, ApiInfo> apiInfoList = this.httpRequest.getApiInfoList();
        ApiInfo apiInfo = apiInfoList.get(path);
        List<Header> apiHeader = new ArrayList<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            apiHeader.add(new BasicHeader(entry.getKey(), entry.getValue()));
        }
        apiInfo.setHeader(apiHeader);
    }

    private RetryPolicy getRetryPolicy() {
        RetryPolicy p = this.config == null ? null : this.config.getRetryPolicy();
        boolean fromDefault = false;
        if (p == null) {
            p = RetryPolicy.defaultPolicy();
            fromDefault = true;
        }
        RetryPolicy normalized = p.normalize();
        if (fromDefault || p.getTotalTimeoutMs() <= 0) {
            // L4-D5：优先使用本实例的 socketTimeout 作为重试总预算兜底，
            // 仅当实例值非正时回退到 final 默认，避免静态字段污染跨实例语义。
            int instanceSocket = httpRequest == null ? 0 : httpRequest.getSocketTimeoutMs();
            normalized.setTotalTimeoutMs(instanceSocket > 0 ? instanceSocket : DEFAULT_REQUEST_TIMEOUT_MS);
            normalized = normalized.normalize();
        }
        return normalized;
    }

    private RetryDecider getRetryDecider() {
        RetryDecider decider = this.config == null ? null : this.config.getRetryDecider();
        if (decider == null) {
            decider = new DefaultRetryDecider();
        }
        return decider;
    }

    /**
     * L4-D10：设置/替换用户自定义 HTTP header，与 Go SDK CommonRequest.Headers 对齐。
     *
     * 语义（与 Go SDK assembleHeader 一致）：
     *   - 客户端实例级生效，覆盖所有 API 调用。
     *   - 合并顺序为 user-first → SDK overrides：用户 header 先写入，
     *     SDK 内部 header（HEADER_API_VERSION、SourceType、Content-Type、Authorization 等）后写覆盖；
     *     用户无法借此绕过 SDK 必要协议字段。
     *   - 传入 null 视为清空。
     */
    public void setCustomHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            this.customHeaders = java.util.Collections.emptyMap();
            return;
        }
        Map<String, String> snapshot = new HashMap<>(headers.size());
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey() == null || e.getKey().isEmpty()) {
                throw new IllegalArgumentException("custom header key must be non-empty");
            }
            snapshot.put(e.getKey(), e.getValue());
        }
        this.customHeaders = java.util.Collections.unmodifiableMap(snapshot);
    }

    /**
     * L4-D10：单条追加自定义 header。线程语义：copy-on-write，最后一次写入获胜。
     */
    public void addCustomHeader(String key, String value) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("custom header key must be non-empty");
        }
        Map<String, String> snapshot = new HashMap<>(this.customHeaders);
        snapshot.put(key, value);
        this.customHeaders = java.util.Collections.unmodifiableMap(snapshot);
    }

    /**
     * L4-D10：返回当前自定义 header 的只读视图。
     */
    public Map<String, String> getCustomHeaders() {
        return this.customHeaders;
    }

    private RawResponse executeWithRetry(Supplier<RawResponse> op) throws LogException {
        RetryPolicy policy = getRetryPolicy();
        RetryDecider decider = getRetryDecider();
        RetryPolicy.Backoff backoff = policy.newBackoff();
        long deadlineMs = System.currentTimeMillis() + policy.getTotalTimeoutMs();
        int attempts = 0;
        RawResponse last = null;
        while (true) {
            attempts++;
            last = op.get();
            if (last != null && last.getCode() == SdkError.SUCCESS.getNumber()) {
                return last;
            }
            if (!decider.shouldRetry(last)) {
                break;
            }
            if (policy.getMaxAttempts() > 0 && attempts >= policy.getMaxAttempts()) {
                break;
            }
            long remainingMs = deadlineMs - System.currentTimeMillis();
            if (remainingMs <= 0) {
                break;
            }
            long sleepMs = backoff.nextDelayMs();
            if (sleepMs > remainingMs) {
                sleepMs = remainingMs;
            }
            if (sleepMs <= 0) {
                continue;
            }
            try {
                Thread.sleep(sleepMs);
            } catch (InterruptedException e) {
                throw new LogException("sdk error", "retry thread interrupt exception", null);
            }
        }
        return last;
    }

    private RawResponse doRetryRequest(String path, ArrayList<NameValuePair> params, String requestBody, Map<String, String> headers) throws LogException {
        RawResponse rawResponse = executeWithRetry(() -> httpRequest.json(path, params, requestBody, headers));
        //throw exception
        if (rawResponse.getCode() != SdkError.SUCCESS.getNumber()) {
            String[] error = getError(rawResponse);
            throw new LogException(rawResponse.getHttpCode(), error[0], error[1], rawResponse.getFirstHeader(X_TLS_REQUESTID));
        }
        return rawResponse;
    }

    /**
     * @param request:projectId is required
     * @return DeleteProjectResponse:requestId
     * @throws LogException
     */
    @Override
    public DeleteProjectResponse deleteProject(DeleteProjectRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_PROJECT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteProjectResponse(rawResponse.getHeaders());
    }

    /**
     * @param request:projectId required,name and description optional
     * @return ModifyProjectResponse:requestId
     * @throws LogException
     */
    @Override
    public ModifyProjectResponse modifyProject(ModifyProjectRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_PROJECT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyProjectResponse(rawResponse.getHeaders());
    }

    /**
     * @param request:requestId is required
     * @return DescribeProjectResponse:List of ProjectInfo，detail see {@link com.volcengine.model.tls.ProjectInfo}
     * @throws LogException
     */
    @Override
    public DescribeProjectResponse describeProject(DescribeProjectRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROJECT, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeProjectResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProjectResponse.class);
    }

    /**
     * @param request isFullName:true for exactly match , false for fuzzy match
     *                project id or name、page size and number are all optional detail see
     *                {@link com.volcengine.model.tls.request.DescribeProjectsRequest}
     * @return DescribeProjectsResponse:list of {@link com.volcengine.model.tls.ProjectInfo} and project count
     * @throws LogException
     */
    @Override
    public DescribeProjectsResponse describeProjects(DescribeProjectsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getIsFullName() != null)
            params.add(new BasicNameValuePair(IS_FULL_NAME, String.valueOf(request.getIsFullName())));
        if (StringUtils.isNotEmpty(request.getProjectId())) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (StringUtils.isNotEmpty(request.getProjectName())) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (request.getTags() != null && !request.getTags().isEmpty()) {
            params.add(new BasicNameValuePair(TAGS, JSON.toJSONString(request.getTags())));
        }
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }

        if (request.topicTypeFilters() != null) {
            for (Integer topicType : request.topicTypeFilters()) {
                params.add(new BasicNameValuePair("TopicTypes", String.valueOf(topicType)));
            }
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_PROJECTS, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeProjectsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProjectsResponse.class);

    }


    @Override
    public CreateTopicResponse createTopic(CreateTopicRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_TOPIC, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateTopicResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateTopicResponse.class);
    }

    @Override
    public DeleteTopicResponse deleteTopic(DeleteTopicRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_TOPIC, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteTopicResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyTopicResponse modifyTopic(ModifyTopicRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = request.hotTtlSpecified()
                ? JSONObject.toJSONString(request)
                : JSON.toJSONString(request, (PropertyFilter) (source, name, value) ->
                        source != request || !ENABLE_HOT_TTL.equals(name) || !Boolean.FALSE.equals(value));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_TOPIC, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyTopicResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeTopicResponse describeTopic(DescribeTopicRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_TOPIC, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeTopicResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTopicResponse.class);

    }

    @Override
    public DescribeTopicsResponse describeTopics(DescribeTopicsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        Map<String, String> headers = new HashMap<>();
        if (StringUtils.isNotEmpty(request.getProjectId())) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (request.getProjectName() != null) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (StringUtils.isNotEmpty(request.getCursor())) {
            params.add(new BasicNameValuePair(CURSOR, request.getCursor()));
            headers.put(TLS_MULTI_TOPIC_SEARCH, "true");
        }
        if (StringUtils.isNotEmpty(request.getRegion())) {
            params.add(new BasicNameValuePair(REGION, request.getRegion()));
            headers.put(TLS_MULTI_TOPIC_SEARCH, "true");
        }
        if (request.getIsFullName() != null)
            params.add(new BasicNameValuePair(IS_FULL_NAME, String.valueOf(request.getIsFullName())));
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getTopicId())) {
            params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        }
        if (StringUtils.isNotEmpty(request.getTopicName())) {
            params.add(new BasicNameValuePair(TOPIC_NAME, request.getTopicName()));
        }
        if (StringUtils.isNotEmpty(request.getFuzzySearchKey())) {
            params.add(new BasicNameValuePair(FUZZY_SEARCH_KEY, request.getFuzzySearchKey()));
        }
        if (StringUtils.isNotEmpty(request.getDescription())) {
            params.add(new BasicNameValuePair(DESCRIPTION, request.getDescription()));
        }
        if (request.getTags() != null) {
            params.add(new BasicNameValuePair(TAGS, JSONObject.toJSONString(request.getTags())));
        }
        if (request.getOrderByProject() != null) {
            params.add(new BasicNameValuePair(ORDER_BY_PROJECT, String.valueOf(request.getOrderByProject())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_TOPICS, params, Const.EMPTY_JSON, headers);

        // 3、parse response
        return new DescribeTopicsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTopicsResponse.class);
    }

    @Override
    public CreateIndexResponse createIndex(CreateIndexRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_INDEX, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateIndexResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateIndexResponse.class);
    }

    @Override
    public DeleteIndexResponse deleteIndex(DeleteIndexRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_INDEX, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteIndexResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyIndexResponse modifyIndex(ModifyIndexRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_INDEX, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyIndexResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeIndexResponse describeIndex(DescribeIndexRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_INDEX, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeIndexResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeIndexResponse.class);
    }

    @Override
    public CreateProcessorResponse createProcessor(CreateProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(CREATE_PROCESSOR, new ArrayList<>(), requestBody);
        return new CreateProcessorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateProcessorResponse.class);
    }

    @Override
    public DeleteProcessorResponse deleteProcessor(DeleteProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(DELETE_PROCESSOR, new ArrayList<>(), requestBody);
        return new DeleteProcessorResponse(rawResponse.getHeaders(), rawResponse.getData());
    }

    @Override
    public ModifyProcessorResponse modifyProcessor(ModifyProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(MODIFY_PROCESSOR, new ArrayList<>(), requestBody);
        return new ModifyProcessorResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeProcessorResponse describeProcessor(DescribeProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PROCESSOR_ID_HUMP, request.getProcessorId());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROCESSOR, params, Const.EMPTY_JSON);
        return new DescribeProcessorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProcessorResponse.class);
    }

    @Override
    public DescribeProcessorsResponse describeProcessors(DescribeProcessorsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, IAM_PROJECT_NAME, request.getIamProjectName());
        addParam(params, PROJECT_ID, request.getProjectId());
        addParam(params, PROJECT_NAME, request.getProjectName());
        addParam(params, PROCESSOR_ID_HUMP, request.getProcessorId());
        addParam(params, PROCESSOR_NAME, request.getProcessorName());
        addParam(params, PROCESSOR_TYPE, request.getProcessorType());
        addParam(params, PROCESSOR_STATUS, request.getProcessorStatus());
        addParam(params, PROCESSOR_DSL_TYPE, request.getProcessorDSLType());
        addParam(params, ORDER_BY_PROJECT, request.getOrderByProject());
        addParam(params, PAGE_NUMBER, request.getPageNumber());
        addParam(params, PAGE_SIZE, request.getPageSize());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROCESSORS, params, Const.EMPTY_JSON);
        return new DescribeProcessorsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProcessorsResponse.class);
    }

    @Override
    public ExecProcessorResponse execProcessor(ExecProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(EXEC_PROCESSOR, new ArrayList<>(), requestBody);
        return new ExecProcessorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ExecProcessorResponse.class);
    }

    @Override
    public OperateProcessorResponse operateProcessor(OperateProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(OPERATE_PROCESSOR, new ArrayList<>(), requestBody);
        return new OperateProcessorResponse(rawResponse.getHeaders(), rawResponse.getData());
    }

    @Override
    public DescribeTopicsByProcessorResponse describeTopicsByProcessor(DescribeTopicsByProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PROCESSOR_ID_HUMP, request.getProcessorId());
        addParam(params, PAGE_NUMBER, request.getPageNumber());
        addParam(params, PAGE_SIZE, request.getPageSize());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_TOPICS_BY_PROCESSOR, params, Const.EMPTY_JSON);
        return new DescribeTopicsByProcessorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTopicsByProcessorResponse.class);
    }

    @Override
    public BindTopicProcessorResponse bindTopicProcessor(BindTopicProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(BIND_TOPIC_PROCESSOR, new ArrayList<>(), requestBody);
        return new BindTopicProcessorResponse(rawResponse.getHeaders(), rawResponse.getData());
    }

    @Override
    public BatchBindTopicsResponse batchBindTopics(BatchBindTopicsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(BATCH_BIND_TOPICS, new ArrayList<>(), requestBody);
        return new BatchBindTopicsResponse(rawResponse.getHeaders(), rawResponse.getData());
    }

    @Override
    public UnbindTopicProcessorResponse unbindTopicProcessor(UnbindTopicProcessorRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(UNBIND_TOPIC_PROCESSOR, new ArrayList<>(), requestBody);
        return new UnbindTopicProcessorResponse(rawResponse.getHeaders(), rawResponse.getData());
    }

    @Override
    public DescribeProcessorResponse describeProcessorByTopic(DescribeProcessorByTopicRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, TOPIC_ID, request.getTopicId());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROCESSOR_BY_TOPIC, params, Const.EMPTY_JSON);
        return new DescribeProcessorResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProcessorResponse.class);
    }

    @Override
    public DescribeProcessorBindingsResponse describeProcessorBindings(DescribeProcessorBindingsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PROJECT_ID, request.getProjectId());
        addParam(params, PAGE_NUMBER, request.getPageNumber());
        addParam(params, PAGE_SIZE, request.getPageSize());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROCESSOR_BINDINGS, params, Const.EMPTY_JSON);
        return new DescribeProcessorBindingsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProcessorBindingsResponse.class);
    }

    @Override
    public DescribeProcessorFunctionsResponse describeProcessorFunctions(DescribeProcessorFunctionsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PROCESSOR_TYPE, request.getProcessorType());
        addParam(params, PROCESSOR_DSL_TYPE, request.getProcessorDSLType());
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_PROCESSOR_FUNCTIONS, params, Const.EMPTY_JSON);
        return new DescribeProcessorFunctionsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeProcessorFunctionsResponse.class);
    }

    @Override
    public CreateRuleResponse createRule(CreateRuleRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_RULE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateRuleResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateRuleResponse.class);

    }

    @Override
    public DeleteRuleResponse deleteRule(DeleteRuleRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_RULE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteRuleResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyRuleResponse modifyRule(ModifyRuleRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_RULE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyRuleResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeETLTasksResponse describeETLTasks(DescribeETLTasksRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (request.getProjectId() != null) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (request.getTaskName() != null) {
            params.add(new BasicNameValuePair("TaskName", request.getTaskName()));
        }
        if (request.getTaskId() != null) {
            params.add(new BasicNameValuePair("TaskId", request.getTaskId()));
        }
        if (request.getStatus() != null) {
            params.add(new BasicNameValuePair(STATUS, request.getStatus()));
        }
        if (request.getCreateTimeStart() != null) {
            params.add(new BasicNameValuePair("CreateTimeStart", String.valueOf(request.getCreateTimeStart())));
        }
        if (request.getCreateTimeEnd() != null) {
            params.add(new BasicNameValuePair("CreateTimeEnd", String.valueOf(request.getCreateTimeEnd())));
        }
        addParam(params, PROJECT_NAME, request.getProjectName());
        addParam(params, IAM_PROJECT_NAME, request.getIamProjectName());
        addParam(params, SOURCE_TOPIC_ID, request.getSourceTopicId());
        addParam(params, SOURCE_TOPIC_NAME, request.getSourceTopicName());
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ETL_TASKS, params, Const.EMPTY_JSON);
        // 3、parse response
        return new DescribeETLTasksResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeETLTasksResponse.class);
    }

    @Override
    public ModifyETLTaskStatusResponse modifyETLTaskStatus(ModifyETLTaskStatusRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ETL_TASK_STATUS, new ArrayList<>(), requestBody);
        // 3、parse response
        return new ModifyETLTaskStatusResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteETLTaskResponse deleteETLTask(DeleteETLTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_ETL_TASK, new ArrayList<>(), requestBody);
        // 3、parse response
        return new DeleteETLTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyETLTaskResponse modifyETLTask(ModifyETLTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ETL_TASK, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyETLTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeRuleResponse describeRule(DescribeRuleRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(RULE_ID, request.getRuleId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_RULE, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeRuleResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeRuleResponse.class);

    }

    @Override
    public DescribeRuleResponseV2 describeRuleV2(DescribeRuleRequestV2 request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(RULE_ID, request.getRuleId()));

        RawResponse rawResponse = sendJsonRequest(DESCRIBE_RULE_V2, params, Const.EMPTY_JSON);
        return new DescribeRuleResponseV2(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeRuleResponseV2.class);
    }

    @Override
    public DescribeBoundHostGroupsResponse describeBoundHostGroups(DescribeBoundHostGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(RULE_ID, request.getRuleId()));
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }

        RawResponse rawResponse = sendJsonRequest(DESCRIBE_BOUND_HOST_GROUPS, params, Const.EMPTY_JSON);
        return new DescribeBoundHostGroupsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeBoundHostGroupsResponse.class);
    }

    @Override
    public DescribeRulesResponse describeRules(DescribeRulesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getRuleId())) {
            params.add(new BasicNameValuePair(RULE_ID, request.getRuleId()));
        }
        if (StringUtils.isNotEmpty(request.getRuleName())) {
            params.add(new BasicNameValuePair(RULE_NAME, request.getRuleName()));
        }
        if (StringUtils.isNotEmpty(request.getTopicId())) {
            params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        }
        if (StringUtils.isNotEmpty(request.getTopicName())) {
            params.add(new BasicNameValuePair(TOPIC_NAME, request.getTopicName()));
        }
        if (StringUtils.isNotEmpty(request.getProjectName())) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (StringUtils.isNotEmpty(request.getLogType())) {
            params.add(new BasicNameValuePair(LOG_TYPE, request.getLogType()));
        }
        if (request.getPause() != null) {
            params.add(new BasicNameValuePair(PAUSE, String.valueOf(request.getPause())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_RULES, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeRulesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeRulesResponse.class);
    }


    @Override
    public ApplyRuleToHostGroupsResponse applyRuleToHostGroups(ApplyRuleToHostGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(APPLY_RULE_TO_HOES_GROUPS, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ApplyRuleToHostGroupsResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteRuleFromHostGroupsResponse deleteRuleFromHostGroups(DeleteRuleFromHostGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_RULE_FROM_HOST_GROUPS, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteRuleFromHostGroupsResponse(rawResponse.getHeaders());
    }

    @Override
    public CreateHostGroupResponse createHostGroup(CreateHostGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_HOST_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateHostGroupResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateHostGroupResponse.class);

    }

    @Override
    public DeleteHostGroupResponse deleteHostGroup(DeleteHostGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_HOST_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteHostGroupResponse(rawResponse.getHeaders());

    }

    @Override
    public ModifyHostGroupResponse modifyHostGroup(ModifyHostGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_HOST_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyHostGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeHostGroupResponse describeHostGroup(DescribeHostGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOST_GROUP, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeHostGroupResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostGroupResponse.class);
    }

    @Override
    public DescribeHostGroupsResponse describeHostGroups(DescribeHostGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getHostGroupId())) {
            params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));
        }
        if (StringUtils.isNotEmpty(request.getHostGroupName())) {
            params.add(new BasicNameValuePair(HOST_GROUP_NAME, request.getHostGroupName()));
        }
        if (StringUtils.isNotEmpty(request.getHostIdentifier())) {
            params.add(new BasicNameValuePair(HOST_IDENTIFIER, request.getHostIdentifier()));
        }
        if (request.getAutoUpdate() != null) {
            params.add(new BasicNameValuePair(AUTO_UPDATE, String.valueOf(request.getAutoUpdate())));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (request.getServiceLogging() != null) {
            params.add(new BasicNameValuePair(SERVICE_LOGGING, String.valueOf(request.getServiceLogging())));
        }

        // 3、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOST_GROUPS, params, Const.EMPTY_JSON);

        // 4、parse response
        return new DescribeHostGroupsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostGroupsResponse.class);

    }

    @Override
    public DescribeHostGroupResponseV2 describeHostGroupV2(DescribeHostGroupRequestV2 request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));

        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOST_GROUP_V2, params, Const.EMPTY_JSON);
        return new DescribeHostGroupResponseV2(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostGroupResponseV2.class);
    }

    @Override
    public DescribeHostGroupsResponseV2 describeHostGroupsV2(DescribeHostGroupsRequestV2 request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getHostGroupId())) {
            params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));
        }
        if (StringUtils.isNotEmpty(request.getHostGroupName())) {
            params.add(new BasicNameValuePair(HOST_GROUP_NAME, request.getHostGroupName()));
        }
        if (StringUtils.isNotEmpty(request.getHostIdentifier())) {
            params.add(new BasicNameValuePair(HOST_IDENTIFIER, request.getHostIdentifier()));
        }
        if (request.getAutoUpdate() != null) {
            params.add(new BasicNameValuePair(AUTO_UPDATE, String.valueOf(request.getAutoUpdate())));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (request.getServiceLogging() != null) {
            params.add(new BasicNameValuePair(SERVICE_LOGGING, String.valueOf(request.getServiceLogging())));
        }
        if (request.getHidden() != null) {
            params.add(new BasicNameValuePair(HIDDEN, String.valueOf(request.getHidden())));
        }

        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOST_GROUPS_V2, params, Const.EMPTY_JSON);
        return new DescribeHostGroupsResponseV2(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostGroupsResponseV2.class);
    }


    @Override
    public DescribeHostsResponse describeHosts(DescribeHostsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (request.getHeartbeatStatus() != null) {
            params.add(new BasicNameValuePair(HEARTBEAT_STATUS, String.valueOf(request.getHeartbeatStatus())));
        }
        if (StringUtils.isNotEmpty(request.getHostGroupId())) {
            params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));
        }
        if (StringUtils.isNotEmpty(request.getIp())) {
            params.add(new BasicNameValuePair(IP, request.getIp()));
        }

        // 3、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOSTS, params, Const.EMPTY_JSON);

        // 4、parse response
        return new DescribeHostsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostsResponse.class);
    }

    @Override
    public DeleteHostResponse deleteHost(DeleteHostRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_HOST, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteHostResponse(rawResponse.getHeaders());

    }

    @Override
    public DescribeHostGroupRulesResponse describeHostGroupRules(DescribeHostGroupRulesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(HOST_GROUP_ID, request.getHostGroupId()));
        if (request.getPageNumber() > 0) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() > 0) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_HOST_GROUP_RULES, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeHostGroupRulesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeHostGroupRulesResponse.class);

    }

    @Override
    public ModifyHostGroupsAutoUpdateResponse modifyHostGroupsAutoUpdate(ModifyHostGroupsAutoUpdateRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_HOST_GROUPS_AUTO_UPDATE, params, requestBody);

        // 4. parse response
        return new ModifyHostGroupsAutoUpdateResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteAbnormalHostsResponse deleteAbnormalHosts(DeleteAbnormalHostsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(DELETE_ABNORMAL_HOSTS, new ArrayList<>(), requestBody);

        return new DeleteAbnormalHostsResponse(rawResponse.getHeaders());
    }

    @Override
    public CreateAlarmResponse createAlarm(CreateAlarmRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_ALARM, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateAlarmResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateAlarmResponse.class);
    }

    @Override
    public DeleteAlarmResponse deleteAlarm(DeleteAlarmRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_ALARM, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteAlarmResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyAlarmResponse modifyAlarm(ModifyAlarmRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ALARM, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyAlarmResponse(rawResponse.getHeaders());

    }

    @Override
    public DescribeAlarmsResponse describeAlarms(DescribeAlarmsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getProjectId())) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (StringUtils.isNotEmpty(request.getProjectName())) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (StringUtils.isNotEmpty(request.getAlarmName())) {
            params.add(new BasicNameValuePair(ALARM_NAME, String.valueOf(request.getAlarmName())));
        }
        if (StringUtils.isNotEmpty(request.getAlarmId())) {
            params.add(new BasicNameValuePair(ALARM_ID, String.valueOf(request.getAlarmId())));
        }
        if (StringUtils.isNotEmpty(request.getTopicId())) {
            params.add(new BasicNameValuePair(TOPIC_ID, String.valueOf(request.getTopicId())));
        }
        if (StringUtils.isNotEmpty(request.getTopicName())) {
            params.add(new BasicNameValuePair(TOPIC_NAME, String.valueOf(request.getTopicName())));
        }
        if (request.getStatus() != null) {
            params.add(new BasicNameValuePair(STATUS, String.valueOf(request.getStatus())));
        }
        if (request.getAlarmDisabled() != null) {
            params.add(new BasicNameValuePair(ALARM_DISABLED, String.valueOf(request.getAlarmDisabled())));
        }
        if (StringUtils.isNotEmpty(request.getSeverity())) {
            params.add(new BasicNameValuePair(SEVERITY, request.getSeverity()));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ALARMS, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeAlarmsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeAlarmsResponse.class);
    }

    @Override
    public CreateAlarmNotifyGroupResponse createAlarmNotifyGroup(CreateAlarmNotifyGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request, ALARM_RECEIVER_WEBHOOK_HEADERS);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_ALARM_NOTIFY_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateAlarmNotifyGroupResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateAlarmNotifyGroupResponse.class);
    }

    @Override
    public DeleteAlarmNotifyGroupResponse deleteAlarmNotifyGroup(DeleteAlarmNotifyGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_ALARM_NOTIFY_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteAlarmNotifyGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyAlarmNotifyGroupResponse modifyAlarmNotifyGroup(ModifyAlarmNotifyGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request, ALARM_RECEIVER_WEBHOOK_HEADERS);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ALARM_NOTIFY_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyAlarmNotifyGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeAlarmNotifyGroupsResponse describeAlarmNotifyGroups(DescribeAlarmNotifyGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 2、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getAlarmNotifyGroupId())) {
            params.add(new BasicNameValuePair(ALARM_NOTIFY_GROUP_ID, request.getAlarmNotifyGroupId()));
        }
        if (StringUtils.isNotEmpty(request.getAlarmNotifyGroupName())) {
            params.add(new BasicNameValuePair(ALARM_NOTIFY_GROUP_NAME, request.getAlarmNotifyGroupName()));
        }
        if (StringUtils.isNotEmpty(request.getReceiverName())) {
            params.add(new BasicNameValuePair(RECEIVER_NAME, request.getReceiverName()));
        }
        if (StringUtils.isNotEmpty(request.getIamProjectName())) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }

        // 3、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ALARM_NOTIFY_GROUPS, params, Const.EMPTY_JSON);

        // 4、parse response
        return new DescribeAlarmNotifyGroupsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeAlarmNotifyGroupsResponse.class);
    }

    @Override
    public DeleteAlarmContentTemplateResponse deleteAlarmContentTemplate(DeleteAlarmContentTemplateRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_ALARM_CONTENT_TEMPLATE, new ArrayList<>(), requestBody);
        // 3、parse response
        return new DeleteAlarmContentTemplateResponse(rawResponse.getHeaders());
    }

    @Override
    public CreateAlarmContentTemplateResponse createAlarmContentTemplate(CreateAlarmContentTemplateRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_ALARM_CONTENT_TEMPLATE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateAlarmContentTemplateResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateAlarmContentTemplateResponse.class);
    }

    @Override
    public ModifyAlarmContentTemplateResponse modifyAlarmContentTemplate(ModifyAlarmContentTemplateRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ALARM_CONTENT_TEMPLATE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyAlarmContentTemplateResponse(rawResponse.getHeaders());
    }

    @Override
    public CreateAlarmWebhookIntegrationResponse createAlarmWebhookIntegration(CreateAlarmWebhookIntegrationRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_ALARM_WEBHOOK_INTEGRATION, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateAlarmWebhookIntegrationResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateAlarmWebhookIntegrationResponse.class);
    }

    @Override
    public ModifyAlarmWebhookIntegrationResponse modifyAlarmWebhookIntegration(ModifyAlarmWebhookIntegrationRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_ALARM_WEBHOOK_INTEGRATION, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyAlarmWebhookIntegrationResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteAlarmWebhookIntegrationResponse deleteAlarmWebhookIntegration(DeleteAlarmWebhookIntegrationRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_ALARM_WEBHOOK_INTEGRATION, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteAlarmWebhookIntegrationResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeAlarmContentTemplatesResponse describeAlarmContentTemplates(DescribeAlarmContentTemplatesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getProjectId())) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (StringUtils.isNotEmpty(request.getAlarmContentTemplateId())) {
            params.add(new BasicNameValuePair(ALARM_CONTENT_TEMPLATE_ID, request.getAlarmContentTemplateId()));
        }
        if (StringUtils.isNotEmpty(request.getAlarmContentTemplateName())) {
            params.add(new BasicNameValuePair(ALARM_CONTENT_TEMPLATE_NAME, request.getAlarmContentTemplateName()));
        }
        if (StringUtils.isNotEmpty(request.getOrderField())) {
            params.add(new BasicNameValuePair(ORDER_FIELD, request.getOrderField()));
        }
        if (request.getASC() != null) {
            params.add(new BasicNameValuePair("ASC", String.valueOf(request.getASC())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ALARM_CONTENT_TEMPLATES, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeAlarmContentTemplatesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeAlarmContentTemplatesResponse.class);
    }

    @Override
    public DescribeAlarmWebhookIntegrationsResponse describeAlarmWebhookIntegrations(DescribeAlarmWebhookIntegrationsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (StringUtils.isNotEmpty(request.getWebhookId())) {
            params.add(new BasicNameValuePair("WebhookID", request.getWebhookId()));
        }
        if (StringUtils.isNotEmpty(request.getWebhookName())) {
            params.add(new BasicNameValuePair("WebhookName", request.getWebhookName()));
        }
        if (StringUtils.isNotEmpty(request.getWebhookType())) {
            params.add(new BasicNameValuePair("WebhookType", request.getWebhookType()));
        }

        // 3、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ALARM_WEBHOOK_INTEGRATIONS, params, Const.EMPTY_JSON);

        // 4、parse response
        return new DescribeAlarmWebhookIntegrationsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeAlarmWebhookIntegrationsResponse.class);
    }

    @Override
    public OpenKafkaConsumerResponse openKafkaConsumer(OpenKafkaConsumerRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(OPEN_KAFKA_CONSUMER, params, requestBody);

        // 4. parse response
        return new OpenKafkaConsumerResponse(rawResponse.getHeaders());
    }

    @Override
    public CloseKafkaConsumerResponse closeKafkaConsumer(CloseKafkaConsumerRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CLOSE_KAFKA_CONSUMER, params, requestBody);

        // 4. parse response
        return new CloseKafkaConsumerResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeKafkaConsumerResponse describeKafkaConsumer(DescribeKafkaConsumerRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (StringUtils.isNotEmpty(request.getTopicId())) {
                params.add(new BasicNameValuePair(TOPIC_ID, String.valueOf(request.getTopicId())));
            }
        }
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_KAFKA_CONSUMER, params, requestBody);

        // 4. parse response
        return new DescribeKafkaConsumerResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeKafkaConsumerResponse.class);
    }

    @Override
    public DescribeETLTaskResponse describeETLTask(DescribeETLTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TASK_ID, request.getTaskId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_ETL_TASK, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeETLTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeETLTaskResponse.class);
    }

    @Override
    public CreateETLTaskResponse createETLTask(CreateETLTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_ETL_TASK, new ArrayList<>(), requestBody);
        // 3、parse response
        return new CreateETLTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateETLTaskResponse.class);
    }

    @Override
    public CreateDownloadTaskResponse createDownloadTask(CreateDownloadTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_DOWNLOAD_TASK, params, requestBody);

        // 4. parse response
        return new CreateDownloadTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateDownloadTaskResponse.class);
    }

    @Override
    public CancelDownloadTaskResponse cancelDownloadTask(CancelDownloadTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CANCEL_DOWNLOAD_TASK, params, requestBody);

        // 4. parse response
        return new CancelDownloadTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CancelDownloadTaskResponse.class);
    }

    @Override
    public DescribeDownloadTasksResponse describeDownloadTasks(DescribeDownloadTasksRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (StringUtils.isNotEmpty(request.getTopicId())) {
                params.add(new BasicNameValuePair(TOPIC_ID, String.valueOf(request.getTopicId())));
            }
            if (request.getPageNumber() != null) {
                params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
            }
            if (request.getPageSize() != null) {
                params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
            }
            if (StringUtils.isNotEmpty(request.getTaskName())) {
                params.add(new BasicNameValuePair(TASK_NAME, request.getTaskName()));
            }
        }
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_DOWNLOAD_TASKS, params, requestBody);

        // 4. parse response
        return new DescribeDownloadTasksResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeDownloadTasksResponse.class);
    }

    @Override
    public DescribeDownloadUrlResponse describeDownloadUrl(DescribeDownloadUrlRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (StringUtils.isNotEmpty(request.getTaskId())) {
                params.add(new BasicNameValuePair(TASK_ID, String.valueOf(request.getTaskId())));
            }
        }
        String requestBody = JSONObject.toJSONString(request);

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_DOWNLOAD_URL, params, requestBody);

        // 4. parse response
        return new DescribeDownloadUrlResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeDownloadUrlResponse.class);
    }

    @Override
    public CreateLogBackFlowTaskResponse createLogBackFlowTask(CreateLogBackFlowTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            String message = request != null && request.getScheduleSqlTaskInfo() != null
                    ? "ScheduleSqlTaskInfo is not supported for creation. Use ETLTaskInfo."
                    : "Invalid request, Please check it";
            throw new LogException("InvalidArgument", message, null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(CREATE_LOG_BACK_FLOW_TASK, new ArrayList<>(), requestBody);
        return new CreateLogBackFlowTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateLogBackFlowTaskResponse.class);
    }

    @Override
    public DeleteLogBackFlowTaskResponse deleteLogBackFlowTask(DeleteLogBackFlowTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(DELETE_LOG_BACK_FLOW_TASK, new ArrayList<>(), requestBody);
        return new DeleteLogBackFlowTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeLogBackFlowTasksResponse describeLogBackFlowTasks(DescribeLogBackFlowTasksRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            String message = request != null && request.getScheduleSQLTaskId() != null
                    ? "ScheduleSQLTaskId is not supported as a filter. Use ETLTaskId."
                    : "Invalid request, Please check it";
            throw new LogException("InvalidArgument", message, null);
        }

        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, IAM_PROJECT_NAME, request.getIamProjectName());
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }
        if (request.getTopicIDList() != null) {
            for (String topicId : request.getTopicIDList()) {
                if (StringUtils.isNotEmpty(topicId)) {
                    params.add(new BasicNameValuePair(TOPIC_ID_LIST, topicId));
                }
            }
        }
        if (StringUtils.isNotEmpty(request.getTaskId())) {
            params.add(new BasicNameValuePair(TASK_ID, request.getTaskId()));
        }
        if (StringUtils.isNotEmpty(request.getTaskName())) {
            params.add(new BasicNameValuePair(TASK_NAME, request.getTaskName()));
        }
        if (StringUtils.isNotEmpty(request.getStatus())) {
            params.add(new BasicNameValuePair(STATUS, request.getStatus()));
        }
        if (StringUtils.isNotEmpty(request.getEtlTaskId())) {
            params.add(new BasicNameValuePair(ETL_TASK_ID, request.getEtlTaskId()));
        }
        if (StringUtils.isNotEmpty(request.getShipperId())) {
            params.add(new BasicNameValuePair(SHIPPER_ID, request.getShipperId()));
        }

        RawResponse rawResponse = sendJsonRequest(DESCRIBE_LOG_BACK_FLOW_TASKS, params, Const.EMPTY_JSON);
        return new DescribeLogBackFlowTasksResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeLogBackFlowTasksResponse.class);
    }

    @Override
    public ModifyLogBackFlowTaskResponse modifyLogBackFlowTask(ModifyLogBackFlowTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            String message = request != null && request.getScheduleSqlTaskInfo() != null
                    ? "ScheduleSqlTaskInfo is not supported for modification. Use ETLTaskInfo."
                    : "Invalid request, Please check it";
            throw new LogException("InvalidArgument", message, null);
        }

        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(MODIFY_LOG_BACK_FLOW_TASK, new ArrayList<>(), requestBody);
        return new ModifyLogBackFlowTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeImportTaskResponse describeImportTask(DescribeImportTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair("TaskId", request.getTaskId()));
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_IMPORT_TASK, params, requestBody);
        // 3、parse response
        return new DescribeImportTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeImportTaskResponse.class);
    }

    /**
     * @param request:taskId is required
     * @return DeleteImportTaskResponse:requestId
     * @throws LogException
     */
    @Override
    public DeleteImportTaskResponse deleteImportTask(DeleteImportTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_IMPORT_TASK, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteImportTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeImportTasksResponse describeImportTasks(DescribeImportTasksRequest request) throws LogException {
        // 1. validate request
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        {
            if (request.getPageNumber() != null) {
                params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
            }
            if (request.getPageSize() != null) {
                params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
            }
            if (StringUtils.isNotEmpty(request.getTaskId())) {
                params.add(new BasicNameValuePair(TASK_ID, request.getTaskId()));
            }
            if (StringUtils.isNotEmpty(request.getTaskName())) {
                params.add(new BasicNameValuePair(TASK_NAME, request.getTaskName()));
            }
            if (StringUtils.isNotEmpty(request.getTopicId())) {
                params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
            }
            if (StringUtils.isNotEmpty(request.getTopicName())) {
                params.add(new BasicNameValuePair(TOPIC_NAME, request.getTopicName()));
            }
            if (StringUtils.isNotEmpty(request.getProjectId())) {
                params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
            }
            if (StringUtils.isNotEmpty(request.getProjectName())) {
                params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
            }
            if (StringUtils.isNotEmpty(request.getIamProjectName())) {
                params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
            }
            if (StringUtils.isNotEmpty(request.getSourceType())) {
                params.add(new BasicNameValuePair(SOURCE_TYPE, request.getSourceType()));
            }
            if (StringUtils.isNotEmpty(request.getStatus())) {
                params.add(new BasicNameValuePair(STATUS, request.getStatus()));
            }
        }

        // 3. check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_IMPORT_TASKS, params, Const.EMPTY_JSON);

        // 4. parse response
        return new DescribeImportTasksResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeImportTasksResponse.class);
    }

    @Override
    public CreateImportTaskResponse createImportTask(CreateImportTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_IMPORT_TASK, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateImportTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateImportTaskResponse.class);
    }

    @Override
    public ModifyImportTaskResponse modifyImportTask(ModifyImportTaskRequest request) throws LogException {
        // 1. validate request
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 2. prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 3. send request
        RawResponse rawResponse = sendJsonRequest(MODIFY_IMPORT_TASK, new ArrayList<>(), requestBody);

        // 4. parse response
        return new ModifyImportTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public CreateConsumerGroupResponse createConsumerGroup(CreateConsumerGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_CONSUMER_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateConsumerGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteConsumerGroupResponse deleteConsumerGroup(DeleteConsumerGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_CONSUMER_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteConsumerGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public ModifyConsumerGroupResponse modifyConsumerGroup(ModifyConsumerGroupRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_CONSUMER_GROUP, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyConsumerGroupResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteScheduleSqlTaskResponse deleteScheduleSqlTask(DeleteScheduleSqlTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_SCHEDULE_SQL_TASK, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteScheduleSqlTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeConsumerGroupsResponse describeConsumerGroups(DescribeConsumerGroupsRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PROJECT_ID, request.getProjectID());
        if (request.getProjectName() != null) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (request.getConsumerGroupName() != null) {
            params.add(new BasicNameValuePair(CONSUMER_GROUP_NAME, request.getConsumerGroupName()));
        }
        if (request.getTopicId() != null) {
            params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        }
        if (request.getTopicName() != null) {
            params.add(new BasicNameValuePair(TOPIC_NAME, request.getTopicName()));
        }
        if (request.getIamProjectName() != null) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_CONSUMER_GROUPS, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeConsumerGroupsResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeConsumerGroupsResponse.class);
    }

    @Override
    public ConsumerHeartbeatResponse consumerHeartbeat(ConsumerHeartbeatRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CONSUMER_HEARTBEAT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ConsumerHeartbeatResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ConsumerHeartbeatResponse.class);
    }

    @Override
    public DescribeCheckpointResponse describeCheckPoint(DescribeCheckpointRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectID()));
        params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicID()));
        params.add(new BasicNameValuePair(SHARD_ID, String.valueOf(request.getShardID())));
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_CHECKPOINT, params, requestBody);

        // 3、parse response
        return new DescribeCheckpointResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeCheckpointResponse.class);
    }

    @Override
    public ModifyCheckpointResponse modifyCheckPoint(ModifyCheckpointRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_CHECKPOINT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyCheckpointResponse(rawResponse.getHeaders());
    }

    @Override
    public ResetCheckPointResponse resetCheckPoint(ResetCheckPointRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(RESET_CHECKPOINT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ResetCheckPointResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ResetCheckPointResponse.class);
    }

    @Override
    public DescribeTraceResponse describeTrace(DescribeTraceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_TRACE, new ArrayList<>(), requestBody);
        // 3、parse response
        return new DescribeTraceResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTraceResponse.class);
    }

    @Override
    public DescribeTraceInstanceResponse describeTraceInstance(DescribeTraceInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TRACE_INSTANCE_ID, request.getTraceInstanceId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_TRACE_INSTANCE, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeTraceInstanceResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTraceInstanceResponse.class);
    }

    @Override
    public DeleteTraceInstanceResponse deleteTraceInstance(DeleteTraceInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DELETE_TRACE_INSTANCE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new DeleteTraceInstanceResponse(rawResponse.getHeaders());
    }

    @Override
    public SearchTracesResponse searchTraces(SearchTracesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(SEARCH_TRACES, new ArrayList<>(), requestBody);

        // 3、parse response
        return new SearchTracesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), SearchTracesResponse.class);
    }

    @Override
    public CreateTraceInstanceResponse createTraceInstance(CreateTraceInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(CREATE_TRACE_INSTANCE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateTraceInstanceResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateTraceInstanceResponse.class);
    }

    @Override
    public RemoveTagsFromResourceResponse removeTagsFromResource(RemoveTagsFromResourceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.REMOVE_TAGS_FROM_RESOURCE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new RemoveTagsFromResourceResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), RemoveTagsFromResourceResponse.class);
    }

    @Override
    public ManualMergeShardResponse manualMergeShard(ManualMergeShardRequest request) throws LogException {
        if (request == null || !request.checkValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        RawResponse response = sendJsonRequest(MANUAL_MERGE_SHARD, new ArrayList<>(), JSONObject.toJSONString(request));
        return new ManualMergeShardResponse(response.getHeaders()).deSerialize(response.getData(), ManualMergeShardResponse.class);
    }

    @Override
    public ManualShardSplitResponse manualShardSplit(ManualShardSplitRequest request) throws LogException {
        if (request == null || !request.checkValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MANUAL_SHARD_SPLIT, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ManualShardSplitResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ManualShardSplitResponse.class);
    }

    @Override
    public DescribeTraceInstancesResponse describeTraceInstances(DescribeTraceInstancesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair("PageNumber", String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair("PageSize", String.valueOf(request.getPageSize())));
        }
        if (request.getTraceInstanceName() != null) {
            params.add(new BasicNameValuePair("TraceInstanceName", request.getTraceInstanceName()));
        }
        if (request.getTraceInstanceId() != null) {
            params.add(new BasicNameValuePair("TraceInstanceId", request.getTraceInstanceId()));
        }
        if (request.getProjectId() != null) {
            params.add(new BasicNameValuePair("ProjectId", request.getProjectId()));
        }
        if (request.getProjectName() != null) {
            params.add(new BasicNameValuePair("ProjectName", request.getProjectName()));
        }
        if (request.getStatus() != null) {
            params.add(new BasicNameValuePair("Status", request.getStatus()));
        }
        if (request.getIamProjectName() != null) {
            params.add(new BasicNameValuePair("IamProjectName", request.getIamProjectName()));
        }
        if (request.getCsAccountChannel() != null) {
            params.add(new BasicNameValuePair("CsAccountChannel", request.getCsAccountChannel()));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_TRACE_INSTANCES, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeTraceInstancesResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeTraceInstancesResponse.class);
    }

    @Override
    public ModifyTraceInstanceResponse modifyTraceInstance(ModifyTraceInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(MODIFY_TRACE_INSTANCE, new ArrayList<>(), requestBody);

        // 3、parse response
        return new ModifyTraceInstanceResponse(rawResponse.getHeaders());
    }

    @Override
    public GetAccountStatusResponse getAccountStatus(GetAccountStatusRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(GET_ACCOUNT_STATUS, params, Const.EMPTY_JSON);

        // 3、parse response
        return new GetAccountStatusResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), GetAccountStatusResponse.class);
    }

    @Override
    public ActiveTlsAccountResponse activeTlsAccount(ActiveTlsAccountRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);
        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.ACTIVE_TLS_ACCOUNT, new ArrayList<>(), requestBody);
        // 3、parse response
        return new ActiveTlsAccountResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), ActiveTlsAccountResponse.class);
    }

    @Override
    public CreateScheduleSqlTaskResponse createScheduleSqlTask(CreateScheduleSqlTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        String requestBody = JSONObject.toJSONString(request);

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_SCHEDULE_SQL_TASK, new ArrayList<>(), requestBody);

        // 3、parse response
        return new CreateScheduleSqlTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), CreateScheduleSqlTaskResponse.class);
    }

    @Override
    public ModifyScheduleSqlTaskResponse modifyScheduleSqlTask(ModifyScheduleSqlTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        String requestBody = JSONObject.toJSONString(request);

        RawResponse rawResponse = sendJsonRequest(MODIFY_SCHEDULE_SQL_TASK, new ArrayList<>(), requestBody);

        return new ModifyScheduleSqlTaskResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeScheduleSqlTaskResponse describeScheduleSqlTask(DescribeScheduleSqlTaskRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        params.add(new BasicNameValuePair(TASK_ID, request.getTaskId()));

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_SCHEDULE_SQL_TASK, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeScheduleSqlTaskResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeScheduleSqlTaskResponse.class);
    }

    @Override
    public DescribeScheduleSqlTasksResponse describeScheduleSqlTasks(DescribeScheduleSqlTasksRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }

        // 1、prepare request
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (request.getProjectId() != null) {
            params.add(new BasicNameValuePair(PROJECT_ID, request.getProjectId()));
        }
        if (request.getProjectName() != null) {
            params.add(new BasicNameValuePair(PROJECT_NAME, request.getProjectName()));
        }
        if (request.getIamProjectName() != null) {
            params.add(new BasicNameValuePair(IAM_PROJECT_NAME, request.getIamProjectName()));
        }
        if (request.getTopicId() != null) {
            params.add(new BasicNameValuePair(TOPIC_ID, request.getTopicId()));
        }
        if (request.getSourceTopicName() != null) {
            params.add(new BasicNameValuePair(SOURCE_TOPIC_NAME, request.getSourceTopicName()));
        }
        if (request.getTaskId() != null) {
            params.add(new BasicNameValuePair(TASK_ID, request.getTaskId()));
        }
        if (request.getTaskName() != null) {
            params.add(new BasicNameValuePair(TASK_NAME, request.getTaskName()));
        }
        if (request.getStatus() != null) {
            params.add(new BasicNameValuePair(STATUS, request.getStatus()));
        }
        if (request.getPageNumber() != null) {
            params.add(new BasicNameValuePair(PAGE_NUMBER, String.valueOf(request.getPageNumber())));
        }
        if (request.getPageSize() != null) {
            params.add(new BasicNameValuePair(PAGE_SIZE, String.valueOf(request.getPageSize())));
        }

        // 2、check sum and sendRequest
        RawResponse rawResponse = sendJsonRequest(DESCRIBE_SCHEDULE_SQL_TASKS, params, Const.EMPTY_JSON);

        // 3、parse response
        return new DescribeScheduleSqlTasksResponse(rawResponse.getHeaders()).deSerialize(rawResponse.getData(), DescribeScheduleSqlTasksResponse.class);
    }

    private RawResponse doProtoRetryRequest(String api, List<NameValuePair> params, Map<String, String> headers, byte[] body, String compressType) throws LogException {
        if (!headers.containsKey(HEADER_API_VERSION)) {
            headers.put(HEADER_API_VERSION, this.config.getApiVersion());
        }
        ensureCredentialForRequest(api);
        RawResponse rawResponse = producerOwnsPutLogsRetry && PUT_LOGS.equals(api)
                ? httpRequest.protoWithoutTransportRetry(api, params, headers, body, compressType)
                : executeWithRetry(() -> httpRequest.proto(api, params, headers, body, compressType));
        //throw exception
        if (rawResponse.getCode() != SdkError.SUCCESS.getNumber()) {
            String[] error = getError(rawResponse);
            throw new LogException(rawResponse.getHttpCode(), error[0], error[1], rawResponse.getFirstHeader(X_TLS_REQUESTID));
        }
        return rawResponse;
    }

    private void checkMd5(String path, byte[] body, Map<String, String> headers) throws LogException {
        // TODO: 修改MD5请求头的处理逻辑
        String checkSum = MessageUtil.md5CheckSum(body);
        if (checkSum != null) {
            headers.put(HEADER_CONTENT_MD5, checkSum);
        }
    }

    private String[] getError(RawResponse response) {
        String code, message = "";
        code = SdkError.getErrorDesc(SdkError.getError(response.getCode()));
        if (response.getException() != null) {
            message = response.getException().getMessage();
            try {
                LogException logException = JSON.parseObject(message, LogException.class);
                code = logException.getErrorCode();
                message = logException.getErrorMessage();
            } catch (Exception ignored) {
            }
        }
        return new String[]{code, message};
    }

    private void ensureCredentialForRequest(String path) throws LogException {
        if (StringUtils.isNotEmpty(config.getApiKey()) && !PUT_LOGS.equals(path)
                && (StringUtils.isEmpty(config.getAccessKeyId()) || StringUtils.isEmpty(config.getAccessKeySecret()))) {
            throw new LogException("InvalidArgument",
                    "accessKeyId and accessKeySecret are required for " + path, null);
        }
    }

    // ============================================================
    // text_analysis: AppInstance / AppSceneMeta / SessionAnswer
    // ============================================================

    @Override
    public CreateAppInstanceResponse createAppInstance(CreateAppInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_APP_INSTANCE, new ArrayList<>(), requestBody);
        return new CreateAppInstanceResponse(rawResponse.getHeaders())
                .deSerialize(rawResponse.getData(), CreateAppInstanceResponse.class);
    }

    @Override
    public ModifyAppInstanceResponse modifyAppInstance(ModifyAppInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.MODIFY_APP_INSTANCE, new ArrayList<>(), requestBody);
        return new ModifyAppInstanceResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteAppInstanceResponse deleteAppInstance(DeleteAppInstanceRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.DELETE_APP_INSTANCE, new ArrayList<>(), requestBody);
        return new DeleteAppInstanceResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeAppInstancesResponse describeAppInstances(DescribeAppInstancesRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PAGE_NUMBER, request.getPageNumber());
        addParam(params, PAGE_SIZE, request.getPageSize());
        if (StringUtils.isNotEmpty(request.getInstanceId())) {
            params.add(new BasicNameValuePair(APP_INSTANCE_ID, request.getInstanceId()));
        }
        if (StringUtils.isNotEmpty(request.getInstanceName())) {
            params.add(new BasicNameValuePair(APP_INSTANCE_NAME, request.getInstanceName()));
        }
        if (StringUtils.isNotEmpty(request.getInstanceType())) {
            params.add(new BasicNameValuePair(APP_INSTANCE_TYPE, request.getInstanceType()));
        }
        if (StringUtils.isNotEmpty(request.getDescription())) {
            params.add(new BasicNameValuePair(DESCRIPTION, request.getDescription()));
        }
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_APP_INSTANCES, params, Const.EMPTY_JSON);
        return new DescribeAppInstancesResponse(rawResponse.getHeaders())
                .deSerialize(rawResponse.getData(), DescribeAppInstancesResponse.class);
    }

    @Override
    public CreateAppSceneMetaResponse createAppSceneMeta(CreateAppSceneMetaRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.CREATE_APP_SCENE_META, new ArrayList<>(), requestBody);
        return new CreateAppSceneMetaResponse(rawResponse.getHeaders())
                .deSerialize(rawResponse.getData(), CreateAppSceneMetaResponse.class);
    }

    @Override
    public ModifyAppSceneMetaResponse modifyAppSceneMeta(ModifyAppSceneMetaRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.MODIFY_APP_SCENE_META, new ArrayList<>(), requestBody);
        return new ModifyAppSceneMetaResponse(rawResponse.getHeaders());
    }

    @Override
    public DeleteAppSceneMetaResponse deleteAppSceneMeta(DeleteAppSceneMetaRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        String requestBody = JSONObject.toJSONString(request);
        RawResponse rawResponse = sendJsonRequest(Const.DELETE_APP_SCENE_META, new ArrayList<>(), requestBody);
        return new DeleteAppSceneMetaResponse(rawResponse.getHeaders());
    }

    @Override
    public DescribeAppSceneMetasResponse describeAppSceneMetas(DescribeAppSceneMetasRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        ArrayList<NameValuePair> params = new ArrayList<>();
        addParam(params, PAGE_NUMBER, request.getPageNumber());
        addParam(params, PAGE_SIZE, request.getPageSize());
        if (StringUtils.isNotEmpty(request.getInstanceId())) {
            params.add(new BasicNameValuePair(APP_INSTANCE_ID, request.getInstanceId()));
        }
        if (StringUtils.isNotEmpty(request.getId())) {
            params.add(new BasicNameValuePair(META_ID_KEY, request.getId()));
        }
        if (StringUtils.isNotEmpty(request.getMetaName())) {
            params.add(new BasicNameValuePair(META_NAME, request.getMetaName()));
        }
        if (StringUtils.isNotEmpty(request.getAppMetaType())) {
            params.add(new BasicNameValuePair(DESCRIBE_APP_META_TYPE, request.getAppMetaType()));
        }
        if (StringUtils.isNotEmpty(request.getPageContext())) {
            params.add(new BasicNameValuePair(PAGE_CONTEXT, request.getPageContext()));
        }
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_APP_SCENE_METAS, params, Const.EMPTY_JSON);
        return new DescribeAppSceneMetasResponse(rawResponse.getHeaders())
                .deSerialize(rawResponse.getData(), DescribeAppSceneMetasResponse.class);
    }

    @Override
    public DescribeAppSceneMetaResponse describeAppSceneMeta(DescribeAppSceneMetaRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        ArrayList<NameValuePair> params = new ArrayList<>();
        if (StringUtils.isNotEmpty(request.getInstanceId())) {
            params.add(new BasicNameValuePair(APP_INSTANCE_ID, request.getInstanceId()));
        }
        if (StringUtils.isNotEmpty(request.getId())) {
            params.add(new BasicNameValuePair(META_ID_KEY, request.getId()));
        }
        if (StringUtils.isNotEmpty(request.getMetaName())) {
            params.add(new BasicNameValuePair(META_NAME, request.getMetaName()));
        }
        if (StringUtils.isNotEmpty(request.getAppMetaType())) {
            params.add(new BasicNameValuePair(APP_META_TYPE, request.getAppMetaType()));
        }
        RawResponse rawResponse = sendJsonRequest(Const.DESCRIBE_APP_SCENE_META, params, Const.EMPTY_JSON);
        return new DescribeAppSceneMetaResponse(rawResponse.getHeaders())
                .deSerialize(rawResponse.getData(), DescribeAppSceneMetaResponse.class);
    }

    /**
     * DescribeSessionAnswer 是 SSE 流式接口。当前 SDK 不通过阻塞 JSON 请求路径暴露该流。
     */
    @Override
    public DescribeSessionAnswerResponse describeSessionAnswer(DescribeSessionAnswerRequest request) throws LogException {
        if (request == null || !request.CheckValidation()) {
            throw new LogException("InvalidArgument", "Invalid request, Please check it", null);
        }
        throw new LogException("UnsupportedOperation",
                "DescribeSessionAnswer is an SSE streaming API and is not supported by the blocking JSON request path",
                null);
    }
}
