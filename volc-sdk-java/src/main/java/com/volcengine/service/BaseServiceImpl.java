package com.volcengine.service;

import com.alibaba.fastjson.JSON;
import com.volcengine.auth.ISignerV4;
import com.volcengine.auth.impl.SignerV4Impl;
import com.volcengine.error.SdkError;
import com.volcengine.helper.Const;
import com.volcengine.http.ClientConfiguration;
import com.volcengine.http.HttpClientFactory;
import com.volcengine.http.IdleConnectionMonitorThread;
import com.volcengine.model.ApiInfo;
import com.volcengine.model.Credentials;
import com.volcengine.model.ServiceInfo;
import com.volcengine.model.response.RawResponse;
import com.volcengine.model.sts2.InnerToken;
import com.volcengine.model.sts2.Policy;
import com.volcengine.model.sts2.SecurityToken2;
import com.volcengine.util.EncodeUtil;
import com.volcengine.util.NameValueComparator;
import com.volcengine.util.Sts2Utils;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.apache.http.*;
import org.apache.http.client.HttpClient;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.conn.HttpClientConnectionManager;
import org.apache.http.entity.*;
import org.apache.http.entity.mime.HttpMultipartMode;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.protocol.HttpContext;
import org.apache.http.util.EntityUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

import static com.volcengine.model.tls.Const.ANONYMOUS_IDENTITY_HEADER;
import static com.volcengine.model.tls.Const.PUT_LOGS;

public abstract class BaseServiceImpl implements IBaseService {


    private static final Log LOG = LogFactory.getLog(BaseServiceImpl.class);
    private String VERSION;

    protected ServiceInfo serviceInfo;
    protected Map<String, ApiInfo> apiInfoList;
    private HttpClient httpClient;
    protected ISignerV4 ISigner;
    private int socketTimeout;
    private int connectionTimeout;
    private String apiKey;

    private IdleConnectionMonitorThread monitorThread;

    protected Credentials credentials;


    private BaseServiceImpl() {
    }

    public BaseServiceImpl(ServiceInfo info, HttpHost proxy, Map<String, ApiInfo> apiInfoList) {
        this.serviceInfo = info;
        this.apiInfoList = apiInfoList;
        this.ISigner = new SignerV4Impl();

        HttpClientFactory.ClientInstance clientInstance = HttpClientFactory.create(new ClientConfiguration(), proxy);
        this.httpClient = clientInstance.getHttpClient();
        this.monitorThread = clientInstance.getDaemonThread();
        this.credentials = new Credentials();
        this.credentials.setService(info.getCredentials().getService());
        this.credentials.setRegion(info.getCredentials().getRegion());
        this.credentials.setAccessKeyID(info.getCredentials().getAccessKeyID());
        this.credentials.setSecretAccessKey(info.getCredentials().getSecretAccessKey());
        this.credentials.setSessionToken(info.getCredentials().getSessionToken());

        init(info);
    }

    public BaseServiceImpl(ServiceInfo info, Map<String, ApiInfo> apiInfoList) {
        this(info, null, apiInfoList);
    }

    public void destroy() {
        if (monitorThread == null) {
            return;
        }
        try {
            monitorThread.shutdown();
        } catch (Error e) {
            LOG.error("Try to destroy monitor thread failed", e);
        } finally {
            monitorThread = null;
        }
    }


    private void init(ServiceInfo info) {
        String accessKey = System.getenv(Const.ACCESS_KEY);
        String secretKey = System.getenv(Const.SECRET_KEY);

        if (accessKey != null && !accessKey.equals("") && secretKey != null && !secretKey.equals("")) {
            this.credentials.setAccessKeyID(accessKey);
            this.credentials.setSecretAccessKey(secretKey);
        } else {
            File file = new File(System.getenv("HOME") + "/.volc/config");
            if (file.exists()) {
                try {
                    long length = file.length();
                    byte[] content = new byte[(int) length];
                    FileInputStream in = new FileInputStream(file);
                    in.read(content);
                    in.close();
                    Credentials credentials = JSON.parseObject(content, Credentials.class);
                    if (credentials.getAccessKeyID() != null) {
                        this.credentials.setAccessKeyID(credentials.getAccessKeyID());
                    }
                    if (credentials.getSecretAccessKey() != null) {
                        this.credentials.setSecretAccessKey(credentials.getSecretAccessKey());
                    }
                } catch (Exception e) {
                    LOG.error("Read file " + file.getName() + " fail.", e);
                    this.VERSION = "";
                }
            }
        }

        final Properties properties = new Properties();
        try {
            properties.load(this.getClass().getClassLoader().getResourceAsStream("com/volcengine/sdkversion"));
            this.VERSION = properties.getProperty("version");
        } catch (IOException e) {
            LOG.error("Read file version file fail.");
            this.VERSION = "UNKNOWN";
        }
    }

    @Override
    public String getSignUrl(String api, List<NameValuePair> params) throws Exception {
        ApiInfo apiInfo = apiInfoList.get(api);

        if (apiInfo == null) {
            throw new Exception(SdkError.getErrorDesc(SdkError.ENOAPI));
        }

        List<NameValuePair> mergedNV = mergeQuery(params, apiInfo.getQuery());

        SignableRequest request = new SignableRequest();
        URIBuilder builder = request.getUriBuilder();

        request.setMethod(apiInfo.getMethod().toUpperCase());
        builder.setScheme(serviceInfo.getScheme());
        builder.setHost(serviceInfo.getHost());
        builder.setPath(apiInfo.getPath());
        builder.setParameters(mergedNV);

        return ISigner.signUrl(request, this.credentials);
    }

    @Override
    public RawResponse query(String api, List<NameValuePair> params) {
        ApiInfo apiInfo = apiInfoList.get(api);
        if (apiInfo == null) {
            return new RawResponse(null, SdkError.ENOAPI.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.ENOAPI)));
        }

        SignableRequest request = prepareRequest(api, params);
        return makeRequest(api, request);
    }

    @Override
    public boolean put(String url, String filePath, Map<String, String> headers) {
        HttpEntity httpEntity = new FileEntity(new File(filePath));
        return doPut(url, httpEntity, headers);
    }

    @Override
    public boolean putData(String url, byte[] data, Map<String, String> headers) {
        HttpEntity httpEntity = new ByteArrayEntity(data);
        return doPut(url, httpEntity, headers);
    }

    public HttpResponse putDataWithResponse(String url, byte[] data, Map<String, String> headers) {
        HttpPut httpPut = new HttpPut(url);
        HttpEntity httpEntity = new ByteArrayEntity(data);
        if (headers != null && headers.size() > 0) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                httpPut.setHeader(entry.getKey(), entry.getValue());
            }
        }
        httpPut.setEntity(httpEntity);
        HttpResponse response = null;
        try {
            HttpClient client;
            if (getHttpClient() != null) {
                client = getHttpClient();
            } else {
                client = HttpClients.createDefault();
            }
            return client.execute(httpPut);
        } catch (Exception e) {
            LOG.error("Put data with response failed", e);
        } finally {
            if (response != null) {
                EntityUtils.consumeQuietly(response.getEntity());
            }
        }
        return null;
    }

    public boolean putData(String url, InputStream inputStream, Map<String, String> headers) {
        HttpEntity httpEntity = new InputStreamEntity(inputStream);
        return doPut(url, httpEntity, headers);
    }

    public HttpResponse postDataWithResponse(String url, byte[] data, Map<String, String> headers) {
        HttpPost httpPost = new HttpPost(url);
        HttpEntity httpEntity = new ByteArrayEntity(data);
        if (headers != null && headers.size() > 0) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                httpPost.setHeader(entry.getKey(), entry.getValue());
            }
        }
        httpPost.setEntity(httpEntity);
        HttpResponse response = null;
        try {
            HttpClient client;
            if (getHttpClient() != null) {
                client = getHttpClient();
            } else {
                client = HttpClients.createDefault();
            }
            return client.execute(httpPost);
        } catch (Exception e) {
            LOG.error("Post data with response failed", e);
        } finally {
            if (response != null) {
                EntityUtils.consumeQuietly(response.getEntity());
            }
        }
        return null;
    }

    public HttpResponse putDataWithResponse(String url, InputStream inputStream, Map<String, String> headers) {
        HttpPut httpPut = new HttpPut(url);
        HttpEntity httpEntity = new InputStreamEntity(inputStream);
        if (headers != null && headers.size() > 0) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                httpPut.setHeader(entry.getKey(), entry.getValue());
            }
        }
        httpPut.setEntity(httpEntity);
        HttpResponse response = null;
        try {
            HttpClient client;
            if (getHttpClient() != null) {
                client = getHttpClient();
            } else {
                client = HttpClients.createDefault();
            }
            return client.execute(httpPut);
        } catch (Exception e) {
            LOG.error("Put data with response failed", e);
        } finally {
            if (response != null) {
                EntityUtils.consumeQuietly(response.getEntity());
            }
        }
        return null;
    }

    private boolean doPut(String url, HttpEntity entity, Map<String, String> headers) {
        HttpPut httpPut = new HttpPut(url);
        if (headers != null && headers.size() > 0) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                httpPut.setHeader(entry.getKey(), entry.getValue());
            }
        }
        httpPut.setEntity(entity);
        HttpResponse response = null;
        try {
            HttpClient client;
            if (getHttpClient() != null) {
                client = getHttpClient();
            } else {
                client = HttpClients.createDefault();
            }
            response = client.execute(httpPut);
            if (response.getStatusLine().getStatusCode() == 200) {
                return true;
            }
        } catch (Exception e) {
            LOG.error("Do put failed", e);
        } finally {
            if (response != null) {
                EntityUtils.consumeQuietly(response.getEntity());
            }
        }
        return false;
    }

    @Override
    public RawResponse json(String api, List<NameValuePair> params, String body) {
        ApiInfo apiInfo = apiInfoList.get(api);
        if (apiInfo == null) {
            return new RawResponse(null, SdkError.ENOAPI.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.ENOAPI)));
        }

        SignableRequest request = prepareRequest(api, params);
        request.setHeader("Content-Type", "application/json");
        request.setEntity(new StringEntity(body, "utf-8"));
        return makeRequest(api, request);
    }

    @Override
    public RawResponse post(String api, List<NameValuePair> query, List<NameValuePair> form) {
        ApiInfo apiInfo = apiInfoList.get(api);
        if (apiInfo == null) {
            return new RawResponse(null, SdkError.ENOAPI.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.ENOAPI)));
        }

        SignableRequest request = prepareRequest(api, query);
        request.setHeader("Content-Type", "application/x-www-form-urlencoded");
        List<NameValuePair> mergedForm = mergeQuery(form, apiInfo.getForm());

        try {
            Collections.sort(mergedForm, NameValueComparator.INSTANCE);
            request.setEntity(new UrlEncodedFormEntity(mergedForm, Consts.UTF_8));
        } catch (Exception e) {
            LOG.error("Encoding form failed", e);
            return new RawResponse(null, SdkError.EENCODING.getNumber(), e);
        }
        return makeRequest(api, request);
    }

    public RawResponse postFileMultiPart(String api, List<NameValuePair> fromData, String dataName, String fileName, byte[] data) {
        return postFileMultiPart(api, fromData, dataName, fileName, data, MultipartEntityBuilder.create());
    }

    protected RawResponse postFileMultiPartUtf8(String api, List<NameValuePair> formData, String dataName,
                                               String fileName, byte[] data) {
        MultipartEntityBuilder multipart = MultipartEntityBuilder.create()
            .setMode(HttpMultipartMode.BROWSER_COMPATIBLE)
            .setCharset(StandardCharsets.UTF_8);
        return postFileMultiPart(api, formData, dataName, fileName, data, multipart);
    }

    private RawResponse postFileMultiPart(String api, List<NameValuePair> formData, String dataName,
                                          String fileName, byte[] data, MultipartEntityBuilder multipartEntityBuilder) {
        ApiInfo apiInfo = apiInfoList.get(api);
        if (apiInfo == null) {
            return new RawResponse(null, SdkError.ENOAPI.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.ENOAPI)));
        }

        multipartEntityBuilder.addBinaryBody(dataName, data, ContentType.APPLICATION_OCTET_STREAM, fileName);
        for (NameValuePair nameValuePair : formData) {
            multipartEntityBuilder.addTextBody(nameValuePair.getName(), nameValuePair.getValue());
        }

        HttpEntity reqEntity = multipartEntityBuilder.build();
        SignableRequest request = prepareRequest(api, null);
        request.setEntity(reqEntity);
        request.setHeader("Content-Type", reqEntity.getContentType().getValue());
        return makeRequest(api, request);
    }

    protected RawResponse makeRequest(String api, SignableRequest request) {
        return makeRequest(api, request, null);
    }

    protected RawResponse makeRequest(String api, SignableRequest request, HttpContext context) {
        if (shouldUseAnonymousIdentity(api)) {
            request.setHeader(ANONYMOUS_IDENTITY_HEADER, apiKey);
            try {
                request.setURI(request.getUriBuilder().build());
            } catch (Exception e) {
                LOG.error("Build anonymous request uri failed", e);
                return new RawResponse(null, SdkError.ESIGN.getNumber(), e);
            }
        } else {
            try {
                ISigner.sign(request, this.credentials);
            } catch (Exception e) {
                LOG.error("Sign request failed", e);
                return new RawResponse(null, SdkError.ESIGN.getNumber(), e);
            }
        }

        HttpClient client;
        HttpResponse response = null;
        try {
            if (getHttpClient() != null) {
                client = getHttpClient();
            } else {
                client = HttpClients.createDefault();
            }
            response = context == null ? client.execute(request) : client.execute(request, context);
            int statusCode = response.getStatusLine().getStatusCode();
            Header[] responseHeaders = response.getAllHeaders();
            if (statusCode >= 300) {
                String msg = SdkError.getErrorDesc(SdkError.EHTTP);
                byte[] bytes = EntityUtils.toByteArray(response.getEntity());
                if (bytes != null && bytes.length > 0) {
                    msg = new String(bytes, StandardCharsets.UTF_8);
                }
                return new RawResponse(null, SdkError.EHTTP.getNumber(), new Exception(msg), responseHeaders, statusCode);
            }
            byte[] bytes = EntityUtils.toByteArray(response.getEntity());
            return new RawResponse(bytes, SdkError.SUCCESS.getNumber(), null, responseHeaders);
        } catch (Exception e) {
            LOG.error("Execute request failed", e);
            if (response != null) {
                EntityUtils.consumeQuietly(response.getEntity());
            }
            return new RawResponse(null, SdkError.EHTTP.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.EHTTP), e));
        }
    }

    protected SignableRequest prepareRequest(String api, List<NameValuePair> params) {
        ApiInfo apiInfo = apiInfoList.get(api);

        int socketTimeout = getSocketTimeout(serviceInfo.getSocketTimeout(), apiInfo.getSocketTimeout());
        int connectionTimeout = getConnectionTimeout(serviceInfo.getConnectionTimeout(), apiInfo.getConnectionTimeout());
        SignableRequest request = new SignableRequest();
        request.setMethod(apiInfo.getMethod().toUpperCase());

        Collection<Header> mergedH = mergeHeader(serviceInfo.getHeader(), apiInfo.getHeader());
        for (Header header : mergedH) {
            request.setHeader(header);
        }
        request.setHeader("User-Agent", "volc-sdk-java/v" + this.VERSION);
        List<NameValuePair> mergedNV = mergeQuery(params, apiInfo.getQuery());
        URIBuilder builder = request.getUriBuilder();

        builder.setScheme(serviceInfo.getScheme());
        builder.setHost(serviceInfo.getHost());
        builder.setPath(apiInfo.getPath());
        //修复空参数导致url构造多了？的404错误
        if (!mergedNV.isEmpty())
            builder.setParameters(mergedNV);

        boolean expectContinueEnabled = api.equals(PUT_LOGS);
        RequestConfig requestConfig = RequestConfig.custom()
                .setSocketTimeout(socketTimeout)
                .setConnectTimeout(connectionTimeout)
                // L4-D6：Apache HttpClient 默认 connectionRequestTimeout=-1（无限等待连接池），
                // 高并发耗尽 PoolingHttpClientConnectionManager 时会无限阻塞。
                // 这里复用 connectionTimeout 作为获取连接的等待上限，避免线程被卡死。
                .setConnectionRequestTimeout(connectionTimeout)
                .setExpectContinueEnabled(expectContinueEnabled)
                .build();
        request.setConfig(requestConfig);

        return request;
    }

    private Collection<Header> mergeHeader(List<Header> header1, List<Header> header2) {
        Set<Header> set = new HashSet<>();
        if (header1 != null) {
            set.addAll(header1);
        }
        if (header2 != null) {
            set.addAll(header2);
        }
        return set;
    }

    private List<NameValuePair> mergeQuery(List<NameValuePair> query1, List<NameValuePair> query2) {
        List<NameValuePair> res = new ArrayList<NameValuePair>();
        if (query1 != null) {
            res.addAll(query1);
        }
        if (query2 != null) {
            res.addAll(query2);
        }
        return res;
    }

    @Override
    public void setClientNoReuse() {
        this.httpClient = null;
    }


    private int getConnectionTimeout(int serviceTimeout, int apiTimeout) {
        int timeout = 5000;
        if (serviceTimeout != 0) {
            timeout = serviceTimeout;
        }
        if (apiTimeout != 0) {
            timeout = apiTimeout;
        }
        if (connectionTimeout != 0) {
            timeout = connectionTimeout;
        }
        return timeout;
    }

    private int getSocketTimeout(int serviceTimeout, int apiTimeout) {
        int timeout = 5000;
        if (serviceTimeout != 0) {
            timeout = serviceTimeout;
        }
        if (apiTimeout != 0) {
            timeout = apiTimeout;
        }
        if (socketTimeout != 0) {
            timeout = socketTimeout;
        }
        return timeout;
    }

    @Override
    public String getAccessKey() {
        return this.credentials.getAccessKeyID();
    }

    @Override
    public void setAccessKey(String accessKey) {
        this.credentials.setAccessKeyID(accessKey);
    }

    @Override
    public String getSecretKey() {
        return this.credentials.getSecretAccessKey();
    }

    @Override
    public void setSecretKey(String secretKey) {
        this.credentials.setSecretAccessKey(secretKey);
    }

    @Override
    public String getSessionToken() {
        return this.credentials.getSessionToken();
    }

    @Override
    public void setSessionToken(String sessionToken) {
        this.credentials.setSessionToken(sessionToken);
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public void setRegion(String region) {
        this.credentials.setRegion(region);
    }


    @Override
    public String getRegion() {
        return this.credentials.getRegion();
    }

    @Override
    public void setHost(String host) {
        serviceInfo.setHost(host);
    }

    @Override
    public void setScheme(String scheme) {
        serviceInfo.setScheme(scheme);
    }

    public HttpClient getHttpClient() {
        return httpClient;
    }

    @Override
    public void setHttpClient(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public void setHttpClientConnectionManager(HttpClientConnectionManager connectionManager) {
        setHttpClientConnectionManager(connectionManager, false);
    }

    public void setHttpClientConnectionManager(HttpClientConnectionManager connectionManager,
                                               boolean disableContentCompression) {
        if (monitorThread != null) {
            monitorThread.shutdown();
        }
        HttpClientFactory.ClientInstance clientInstance = HttpClientFactory.create(
                new ClientConfiguration(), null, connectionManager, disableContentCompression);
        this.httpClient = clientInstance.getHttpClient();
        this.monitorThread = clientInstance.getDaemonThread();
    }

    public ServiceInfo getServiceInfo() {
        return serviceInfo;
    }

    @Override
    public void setServiceInfo(ServiceInfo serviceInfo) {
        this.serviceInfo = serviceInfo;
    }

    public Map<String, ApiInfo> getApiInfoList() {
        return apiInfoList;
    }

    public ISignerV4 getISigner() {
        return ISigner;
    }

    private boolean shouldUseAnonymousIdentity(String api) {
        return PUT_LOGS.equals(api) && apiKey != null && !apiKey.isEmpty();
    }

    @Override
    public void setSocketTimeout(int socketTimeout) {
        this.socketTimeout = socketTimeout;
    }

    @Override
    public void setConnectionTimeout(int connectionTimeout) {
        this.connectionTimeout = connectionTimeout;
    }

    /** L4-D5：暴露实例域 socketTimeout（毫秒），避免上层依赖会被 setTimeout 改写的静态字段。 */
    public int getSocketTimeoutMs() {
        return this.socketTimeout;
    }

    /** L4-D5：暴露实例域 connectionTimeout（毫秒），与 socketTimeout 配套。 */
    public int getConnectionTimeoutMs() {
        return this.connectionTimeout;
    }

    @Override
    public SecurityToken2 signSts2(Policy inlinePolicy, long expire) throws Exception {
        SecurityToken2 sts2 = new SecurityToken2();
        sts2.setAccessKeyId(Sts2Utils.generateAccessKeyId("AKTP"));
        sts2.setSecretAccessKey(Sts2Utils.generateSecretKey());

        Date now = new Date();
        Date expireTime = new Date(now.getTime() + expire);
        sts2.setCurrentTime(new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(now));
        sts2.setExpiredTime(new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(expireTime));

        InnerToken innerToken = Sts2Utils.createInnerToken(this.credentials, sts2, inlinePolicy, expireTime.getTime() / 1000);

        String sessionToken = "STS2" + Base64.encodeBase64String(JSON.toJSONString(innerToken).getBytes());
        sts2.setSessionToken(sessionToken);
        return sts2;
    }

    @Override
    public RawResponse proto(String api, List<NameValuePair> params, Map<String, String> header, byte[] body, String compressType) {
        return proto(api, params, header, body, compressType, null);
    }

    protected RawResponse proto(String api, List<NameValuePair> params, Map<String, String> header,
                                byte[] body, String compressType, HttpContext context) {
        ApiInfo apiInfo = apiInfoList.get(api);
        if (apiInfo == null) {
            return new RawResponse(null, SdkError.ENOAPI.getNumber(), new Exception(SdkError.getErrorDesc(SdkError.ENOAPI)));
        }

        SignableRequest request = prepareRequest(api, params);
        request.setHeader(Const.CONTENT_TYPE, Const.APPLICATION_X_PROTOBUF);
        if (header != null && header.size() > 0) {
            header.forEach(request::setHeader);
        }
        byte[] compressedData = EncodeUtil.compressLog(body, compressType);
        if (compressedData != null && compressedData.length > 0) {
            request.setEntity(new ByteArrayEntity(compressedData));
        }

        return makeRequest(api, request, context);
    }
}
