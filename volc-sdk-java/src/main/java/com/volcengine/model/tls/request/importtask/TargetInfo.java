package com.volcengine.model.tls.request.importtask;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.UserDefineRule;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class TargetInfo {
    @JSONField(name = REGION)
    private String region;
    
    @JSONField(name = LOG_TYPE)
    private String logType;
    
    @JSONField(name = LOG_SAMPLE)
    private String logSample;

    @JSONField(name = USER_DEFINE_RULE)
    private UserDefineRule userDefineRule;
    
    @JSONField(name = EXTRACT_RULE)
    private ExtractRule extractRule;
}
