package com.volcengine.model.tls.request.importtask;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.request.EsSourceInfo;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class ImportSourceInfo {
    @JSONField(name = TOS_SOURCE_INFO)
    private TosSourceInfo tosSourceInfo;
    
    @JSONField(name = KAFKA_SOURCE_INFO)
    private KafkaSourceInfo kafkaSourceInfo;

    @JSONField(name = "EsSourceInfo")
    private EsSourceInfo esSourceInfo;
}
