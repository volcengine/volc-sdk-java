package com.volcengine.model.livesaas.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.response.ResponseMetadata;
import lombok.Data;

import java.util.List;

@Data
public class GetScenarioASRHotWordsResponse {
    @JSONField(name = "ResponseMetadata")
    ResponseMetadata responseMetadata;
    @JSONField(name = "Result")
    GetScenarioASRHotWordsResponseBody result;

    @Data
    public static class GetScenarioASRHotWordsResponseBody {
        @JSONField(name = "Words")
        List<String> Words;
    }
}
