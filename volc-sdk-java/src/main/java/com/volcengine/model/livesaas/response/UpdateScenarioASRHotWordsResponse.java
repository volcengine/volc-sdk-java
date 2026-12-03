package com.volcengine.model.livesaas.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.response.ResponseMetadata;
import lombok.Data;

@Data
public class UpdateScenarioASRHotWordsResponse {
    @JSONField(name = "ResponseMetadata")
    ResponseMetadata responseMetadata;
    @JSONField(name = "Result")
    UpdateScenarioASRHotWordsResponseBody result;

    @Data
    public static class UpdateScenarioASRHotWordsResponseBody {
    }
}
