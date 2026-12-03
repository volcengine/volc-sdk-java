package com.volcengine.model.livesaas;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.volcengine.model.livesaas.request.GetScenarioASRHotWordsRequest;
import com.volcengine.model.livesaas.request.UpdateScenarioASRHotWordsRequest;
import com.volcengine.model.livesaas.response.GetScenarioASRHotWordsResponse;
import com.volcengine.model.livesaas.response.UpdateScenarioASRHotWordsResponse;
import com.volcengine.service.livesaas.impl.LivesaasServiceImpl;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpHost;
import org.apache.http.HttpRequest;
import org.apache.http.HttpVersion;
import org.apache.http.NameValuePair;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.utils.URLEncodedUtils;
import org.apache.http.conn.ClientConnectionManager;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.params.HttpParams;
import org.apache.http.protocol.HttpContext;
import org.apache.http.util.EntityUtils;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.Closeable;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ASRHotWordsOpenApiServiceTest {
    private LivesaasServiceImpl service;
    private RecordingHttpClient client;
    private Closeable originalClient;

    @Before
    public void setUp() {
        service = (LivesaasServiceImpl) LivesaasServiceImpl.getInstance((HttpHost) null);
        originalClient = (Closeable) service.getHttpClient();
        client = new RecordingHttpClient();
        service.setHttpClient(client);
        service.setAccessKey("unit-test-ak");
        service.setSecretKey("unit-test-sk");
    }

    @After
    public void tearDown() throws IOException {
        service.destroy();
        originalClient.close();
    }

    @Test
    public void getUsesQueryParametersAndParsesWords() throws Exception {
        client.responseBody = "{\"ResponseMetadata\":{\"RequestId\":\"req-get\"},\"Result\":{\"Words\":[\"钰澜芯\"]}}";
        GetScenarioASRHotWordsResponse response = service.getScenarioASRHotWords(getRequest());
        Assert.assertEquals("GET", client.method);
        assertCommonQuery("GetScenarioASRHotWords");
        Assert.assertEquals("9007199254740993", queryValue("ScenarioId"));
        Assert.assertNull(queryValue("ScenarioID"));
        Assert.assertNull(client.body);
        Assert.assertEquals(Collections.singletonList("钰澜芯"), response.getResult().getWords());
        Assert.assertEquals("livesaas", response.getResponseMetadata().getService());
    }

    @Test
    public void updatePlacesProjectInQueryAndPreservesFullAndEmptyBody() throws Exception {
        List<String> full = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            full.add("热词" + i);
        }
        for (List<String> words : Arrays.asList(full, Collections.<String>emptyList())) {
            UpdateScenarioASRHotWordsRequest request = updateRequest();
            request.setWords(words);
            UpdateScenarioASRHotWordsResponse response = service.updateScenarioASRHotWords(request);
            Assert.assertEquals("POST", client.method);
            assertCommonQuery("UpdateScenarioASRHotWords");
            Assert.assertNull(queryValue("ScenarioId"));
            JSONObject body = JSON.parseObject(client.body);
            Assert.assertEquals(2, body.size());
            Assert.assertFalse(body.containsKey("ProjectName"));
            Assert.assertEquals(Long.valueOf(9007199254740993L), body.getLong("ScenarioId"));
            Assert.assertEquals(words, body.getJSONArray("Words").toJavaList(String.class));
            Assert.assertNotNull(response.getResult());
            Assert.assertEquals("livesaas", response.getResponseMetadata().getService());
        }
    }

    @Test
    public void updateDoesNotTurnMissingWordsIntoClear() throws Exception {
        service.updateScenarioASRHotWords(updateRequest());
        Assert.assertFalse(JSON.parseObject(client.body).containsKey("Words"));
    }

    @Test
    public void bothMethodsPropagateApiErrors() {
        client.responseBody = "{\"ResponseMetadata\":{\"RequestId\":\"req-error\","
                + "\"Error\":{\"Code\":\"ParamInvalidError\",\"Message\":\"invalid words\"}}}";
        Exception get = Assert.assertThrows(Exception.class, () -> service.getScenarioASRHotWords(getRequest()));
        Exception update = Assert.assertThrows(Exception.class, () -> service.updateScenarioASRHotWords(updateRequest()));
        Assert.assertEquals("req-errorerror: invalid words", get.getMessage());
        Assert.assertEquals(get.getMessage(), update.getMessage());
    }

    @Test
    public void bothMethodsPropagateHttpErrors() {
        client.status = 503;
        client.responseBody = "backend unavailable";
        Exception get = Assert.assertThrows(Exception.class, () -> service.getScenarioASRHotWords(getRequest()));
        Exception update = Assert.assertThrows(Exception.class, () -> service.updateScenarioASRHotWords(updateRequest()));
        Assert.assertEquals("backend unavailable", get.getMessage());
        Assert.assertEquals(get.getMessage(), update.getMessage());
    }

    private GetScenarioASRHotWordsRequest getRequest() {
        GetScenarioASRHotWordsRequest request = new GetScenarioASRHotWordsRequest();
        request.setProjectName("project-1");
        request.setScenarioId(9007199254740993L);
        return request;
    }

    private UpdateScenarioASRHotWordsRequest updateRequest() {
        UpdateScenarioASRHotWordsRequest request = new UpdateScenarioASRHotWordsRequest();
        request.setProjectName("project-1");
        request.setScenarioId(9007199254740993L);
        return request;
    }

    private void assertCommonQuery(String action) {
        Assert.assertEquals("/", client.uri.getPath());
        Assert.assertEquals(action, queryValue("Action"));
        Assert.assertEquals("2024-08-01", queryValue("Version"));
        Assert.assertEquals("project-1", queryValue("ProjectName"));
    }

    private String queryValue(String name) {
        for (NameValuePair pair : URLEncodedUtils.parse(client.uri, StandardCharsets.UTF_8)) {
            if (name.equals(pair.getName())) {
                return pair.getValue();
            }
        }
        return null;
    }

    private static class RecordingHttpClient extends CloseableHttpClient {
        int status = 200;
        String responseBody = "{\"ResponseMetadata\":{\"RequestId\":\"req-update\"},\"Result\":{}}";
        String method;
        URI uri;
        String body;

        @Override
        protected CloseableHttpResponse doExecute(HttpHost target, HttpRequest request, HttpContext context) throws IOException {
            method = request.getRequestLine().getMethod();
            uri = URI.create(request.getRequestLine().getUri());
            body = null;
            if (request instanceof HttpEntityEnclosingRequest
                    && ((HttpEntityEnclosingRequest) request).getEntity() != null) {
                body = EntityUtils.toString(((HttpEntityEnclosingRequest) request).getEntity(), StandardCharsets.UTF_8);
            }
            TestHttpResponse response = new TestHttpResponse(status);
            response.setEntity(new StringEntity(responseBody, StandardCharsets.UTF_8));
            return response;
        }

        @Override
        public void close() {
        }

        @Override
        public HttpParams getParams() {
            return null;
        }

        @Override
        public ClientConnectionManager getConnectionManager() {
            return null;
        }
    }

    private static class TestHttpResponse extends BasicHttpResponse implements CloseableHttpResponse {
        TestHttpResponse(int status) {
            super(HttpVersion.HTTP_1_1, status, "test response");
        }

        @Override
        public void close() {
        }
    }
}
