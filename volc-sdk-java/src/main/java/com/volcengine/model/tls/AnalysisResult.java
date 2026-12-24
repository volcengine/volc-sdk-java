package com.volcengine.model.tls;

import com.alibaba.fastjson.TypeReference;
import com.alibaba.fastjson.annotation.JSONField;
import com.alibaba.fastjson.parser.ParserConfig;
import com.alibaba.fastjson.util.TypeUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;
import java.util.Map;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class AnalysisResult {
    @JSONField(name = SCHEMA)
    List<String> schema;
    @JSONField(name = TYPE)
    Map<String, String> type;
    @JSONField(name = DATA, deserialize = false)
    List<Map<String, String>> data;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Map<String, Object>> rawData;

    /**
     * @return 服务端返回的分析数据，保留原始 JSON 类型，包括数字和 null
     */
    @JSONField(serialize = false)
    public List<Map<String, Object>> getRawData() {
        return rawData;
    }

    @JSONField(name = DATA, serialize = false)
    public void setRawData(List<Map<String, Object>> rawData) {
        this.rawData = rawData;
        this.data = TypeUtils.cast(rawData, new TypeReference<List<Map<String, String>>>() {}.getType(),
                ParserConfig.getGlobalInstance());
    }
}
