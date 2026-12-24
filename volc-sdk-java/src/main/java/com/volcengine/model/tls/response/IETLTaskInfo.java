package com.volcengine.model.tls.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.TargetResources;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class IETLTaskInfo {
    @JSONField(name = "TaskId")
    private String taskId;
    
    @JSONField(name = NAME)
    private String taskName;
    
    @JSONField(name = PROJECT_ID)
    private String projectId;
    
    @JSONField(name = DESCRIPTION)
    private String description;
    
    @JSONField(name = ETL_STATUS)
    private String status;
    
    @JSONField(name = CREATE_TIME)
    private String createTime;
    
    @JSONField(name = MODIFY_TIME)
    private String modifyTime;
    
    @JSONField(name = ENABLE)
    private Boolean enable;

    @JSONField(name = SCRIPT)
    private String script;

    @JSONField(name = TO_TIME)
    private Long toTime;

    @JSONField(name = DSL_TYPE)
    private String dslType;

    @JSONField(name = FROM_TIME)
    private Long fromTime;

    @JSONField(name = TASK_TYPE)
    private String taskType;

    @JSONField(name = PROJECT_NAME)
    private String projectName;

    @JSONField(name = SOURCE_TOPIC_ID)
    private String sourceTopicId;

    @JSONField(name = LAST_ENABLE_TIME)
    private String lastEnableTime;

    @JSONField(name = SOURCE_TOPIC_NAME)
    private String sourceTopicName;

    @JSONField(name = TARGET_RESOURCES)
    private List<TargetResources> targetResources;

    @JSONField(name = "TaskConfig")
    private Map<String, Object> taskConfig;
    
    @JSONField(name = "ErrorMessage")
    private String errorMessage;
}
