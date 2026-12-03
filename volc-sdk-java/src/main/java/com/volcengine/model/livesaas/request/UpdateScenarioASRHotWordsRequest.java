package com.volcengine.model.livesaas.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

import java.util.List;

@Data
public class UpdateScenarioASRHotWordsRequest {
    @JSONField(name = "ProjectName")
    String ProjectName;
    @JSONField(name = "ScenarioId")
    Long ScenarioId;
    // 完整替换词表，空数组表示清空；最多 5000 个词，每词最多 30 个 Unicode 码点。
    @JSONField(name = "Words")
    List<String> Words;
}
