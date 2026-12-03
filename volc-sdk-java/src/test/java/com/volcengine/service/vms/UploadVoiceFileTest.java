package com.volcengine.service.vms;

import com.volcengine.service.vms.impl.VmsServiceImpl;
import com.volcengine.service.vms.request.UploadVoiceFileRequest;
import com.volcengine.service.vms.response.BasicResourceResult;
import com.volcengine.service.vms.response.CommonResponse;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpHost;
import org.apache.http.HttpRequest;
import org.apache.http.HttpVersion;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.conn.ClientConnectionManager;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.params.HttpParams;
import org.apache.http.protocol.HttpContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class UploadVoiceFileTest {
    private VmsServiceImpl service;
    private RecordingClient client;

    @Before
    public void setUp() {
        client = new RecordingClient();
        service = VmsServiceImpl.getInstance();
        service.setAccessKey("test-ak");
        service.setSecretKey("test-sk");
        service.setHttpClient(client);
    }

    @After
    public void tearDown() {
        service.destroy();
    }

    @Test
    public void signsMultipartWithVoiceFileAndSdkSource() throws Exception {
        UploadVoiceFileRequest request = newRequest();
        CommonResponse<BasicResourceResult> response = service.uploadVoiceFile(request);

        assertEquals("cloud-vms.volcengineapi.com", client.target.getHostName());
        assertEquals("https", client.target.getSchemeName());
        assertEquals("POST", client.request.getRequestLine().getMethod());
        assertTrue(client.request.getRequestLine().getUri().endsWith("/?Action=UploadVoiceFile&Version=2022-01-01"));
        assertTrue(client.request.getFirstHeader("Content-Type").getValue().startsWith("multipart/form-data;"));
        assertTrue(client.request.getFirstHeader("Authorization").getValue().startsWith("HMAC-SHA256 "));
        assertEquals(DigestUtils.sha256Hex(client.body), client.request.getFirstHeader("X-Content-Sha256").getValue());

        String body = multipartBody();
        assertTrue(body.contains("name=\"voiceFile\"; filename=\"声音.wav\""));
        assertTrue(body.contains("Content-Type: application/octet-stream\r\n\r\nRIFF"));
        assertTrue(body.contains("name=\"ReqSourceType\"\r\n\r\n3\r\n"));

        assertEquals("test-request-id", response.getResponseMetadata().getRequestId());
        assertEquals("test-key", response.getResult().getResourceKey());
        assertEquals("声音.wav", response.getResult().getName());
        assertEquals(".wav", response.getResult().getSuffix());
    }

    private UploadVoiceFileRequest newRequest() {
        UploadVoiceFileRequest request = new UploadVoiceFileRequest();
        request.setFileName("声音.wav");
        request.setFile("RIFF".getBytes(StandardCharsets.US_ASCII));
        return request;
    }

    private String multipartBody() {
        return new String(client.body, StandardCharsets.UTF_8);
    }

    private static class RecordingClient extends CloseableHttpClient {
        private HttpHost target;
        private HttpRequest request;
        private byte[] body;

        @Override
        protected CloseableHttpResponse doExecute(HttpHost target, HttpRequest request, HttpContext context)
                throws IOException {
            this.target = target;
            this.request = request;
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            ((HttpEntityEnclosingRequest) request).getEntity().writeTo(stream);
            body = stream.toByteArray();
            return new UploadResponse();
        }

        @Override
        public HttpParams getParams() {
            return null;
        }

        @Override
        public ClientConnectionManager getConnectionManager() {
            return null;
        }

        @Override
        public void close() {
        }
    }

    private static class UploadResponse extends BasicHttpResponse implements CloseableHttpResponse {
        UploadResponse() {
            super(HttpVersion.HTTP_1_1, 200, "OK");
            setEntity(new StringEntity("{\"ResponseMetadata\":{\"RequestId\":\"test-request-id\"},"
                + "\"Result\":{\"ResourceKey\":\"test-key\",\"Name\":\"声音.wav\",\"Suffix\":\".wav\"}}",
                StandardCharsets.UTF_8));
        }

        @Override
        public void close() {
        }
    }
}
