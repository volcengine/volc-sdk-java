package com.volcengine.model.tls;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class PartitionFromValue {
    @JSONField(name = "Position")
    private String position;
    @JSONField(name = "Key")
    private String key;
    @JSONField(name = "Regex")
    private String regex;
}
