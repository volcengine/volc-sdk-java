package com.volcengine.model.livesaas;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.volcengine.helper.Const;
import com.volcengine.helper.Utils;
import com.volcengine.model.ApiInfo;
import com.volcengine.model.livesaas.request.CreateTaskRequest;
import com.volcengine.model.livesaas.request.GetScenarioASRHotWordsRequest;
import com.volcengine.model.livesaas.request.UpdateScenarioASRHotWordsRequest;
import com.volcengine.model.livesaas.response.GetScenarioASRHotWordsResponse;
import com.volcengine.model.livesaas.response.UpdateScenarioASRHotWordsResponse;
import com.volcengine.service.livesaas.LivesaasConfig;
import com.volcengine.service.livesaas.LivesaasService;
import com.volcengine.service.livesaas.impl.LivesaasServiceImpl;
import org.apache.http.NameValuePair;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ASRHotWordsOpenApiModelTest {

    @Test
    public void queryPreservesProjectNameAndLongScenarioId() {
        GetScenarioASRHotWordsRequest request = new GetScenarioASRHotWordsRequest();
        request.setProjectName("project-1");
        request.setScenarioId(9007199254740993L);
        List<NameValuePair> query = Utils.paramsToPair(request);
        Assert.assertEquals(2, query.size());
        Assert.assertEquals("project-1", queryValue(query, "ProjectName"));
        Assert.assertEquals("9007199254740993", queryValue(query, "ScenarioId"));
        Assert.assertNull(queryValue(query, "ScenarioID"));
    }

    @Test
    public void fullUpdatePreservesWordTextOrderAndScenarioId() {
        UpdateScenarioASRHotWordsRequest request = new UpdateScenarioASRHotWordsRequest();
        request.setProjectName("project-1");
        request.setScenarioId(9007199254740993L);
        request.setWords(Arrays.asList(" 钰澜芯 ", "iPhone", "IPHONE", "iPhone"));
        JSONObject encoded = JSON.parseObject(JSON.toJSONString(request));
        Assert.assertEquals(request.getScenarioId(), encoded.getLong("ScenarioId"));
        Assert.assertEquals(request.getWords(), encoded.getJSONArray("Words").toJavaList(String.class));
        Assert.assertEquals(request, JSON.parseObject(encoded.toJSONString(), UpdateScenarioASRHotWordsRequest.class));
    }

    @Test
    public void omittedWordsAreNotConvertedIntoClearOperation() {
        UpdateScenarioASRHotWordsRequest update = new UpdateScenarioASRHotWordsRequest();
        Assert.assertFalse(JSON.parseObject(JSON.toJSONString(update)).containsKey("Words"));
        update.setWords(Collections.<String>emptyList());
        Assert.assertEquals("[]", JSON.parseObject(JSON.toJSONString(update)).getJSONArray("Words").toJSONString());

        CreateTaskRequest create = new CreateTaskRequest();
        Assert.assertFalse(JSON.parseObject(JSON.toJSONString(create)).containsKey("ASRHotWords"));
        create.setASRHotWords(Collections.<String>emptyList());
        Assert.assertEquals("[]", JSON.parseObject(JSON.toJSONString(create)).getJSONArray("ASRHotWords").toJSONString());
    }

    @Test
    public void taskWordsAndGetResponsePreserveAll5000Words() {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            words.add("迁移热词" + i);
        }
        CreateTaskRequest create = new CreateTaskRequest();
        create.setASRHotWords(words);
        CreateTaskRequest decoded = JSON.parseObject(JSON.toJSONString(create), CreateTaskRequest.class);
        Assert.assertEquals(words, decoded.getASRHotWords());

        String json = "{\"ResponseMetadata\":{\"RequestId\":\"req-hotwords\"},\"Result\":{\"Words\":"
                + JSON.toJSONString(words) + "}}";
        GetScenarioASRHotWordsResponse response = JSON.parseObject(json, GetScenarioASRHotWordsResponse.class);
        Assert.assertEquals(words, response.getResult().getWords());
        Assert.assertEquals(JSON.parseObject(json), JSON.parseObject(JSON.toJSONString(response)));
    }

    @Test
    public void responsesPreserveEmptyResultAndMetadataErrors() {
        GetScenarioASRHotWordsResponse get = JSON.parseObject(
                "{\"Result\":{\"Words\":[]}}", GetScenarioASRHotWordsResponse.class);
        Assert.assertTrue(get.getResult().getWords().isEmpty());
        String success = "{\"ResponseMetadata\":{\"RequestId\":\"req-update\"},\"Result\":{}}";
        UpdateScenarioASRHotWordsResponse update = JSON.parseObject(success, UpdateScenarioASRHotWordsResponse.class);
        Assert.assertNotNull(update.getResult());
        Assert.assertEquals(JSON.parseObject(success), JSON.parseObject(JSON.toJSONString(update)));

        String failure = "{\"ResponseMetadata\":{\"RequestId\":\"req-error\","
                + "\"Error\":{\"Code\":\"ParamInvalidError\",\"Message\":\"invalid words\"}}}";
        update = JSON.parseObject(failure, UpdateScenarioASRHotWordsResponse.class);
        Assert.assertNull(update.getResult());
        Assert.assertEquals("invalid words", update.getResponseMetadata().getError().getMessage());
    }

    @Test
    public void actionsAndServiceMethodsUseOpenApiContract() throws Exception {
        assertApiConfig(Const.GetScenarioASRHotWords, "GET");
        assertApiConfig(Const.UpdateScenarioASRHotWords, "POST");
        for (Class<?> service : new Class<?>[]{LivesaasService.class, LivesaasServiceImpl.class}) {
            Assert.assertEquals(GetScenarioASRHotWordsResponse.class, service
                    .getMethod("getScenarioASRHotWords", GetScenarioASRHotWordsRequest.class).getReturnType());
            Assert.assertEquals(UpdateScenarioASRHotWordsResponse.class, service
                    .getMethod("updateScenarioASRHotWords", UpdateScenarioASRHotWordsRequest.class).getReturnType());
        }
    }

    private void assertApiConfig(String action, String method) {
        ApiInfo api = LivesaasConfig.apiInfoList.get(action);
        Assert.assertNotNull(api);
        Assert.assertEquals(method, api.getMethod());
        Assert.assertEquals("/", api.getPath());
        Assert.assertEquals(action, queryValue(api.getQuery(), "Action"));
        Assert.assertEquals("2024-08-01", queryValue(api.getQuery(), "Version"));
    }

    private String queryValue(List<NameValuePair> query, String name) {
        for (NameValuePair pair : query) {
            if (name.equals(pair.getName())) {
                return pair.getValue();
            }
        }
        return null;
    }
}
