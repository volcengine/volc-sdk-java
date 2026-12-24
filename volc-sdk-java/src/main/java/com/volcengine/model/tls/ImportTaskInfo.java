package com.volcengine.model.tls;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.request.importtask.ImportSourceInfo;
import com.volcengine.model.tls.request.importtask.TargetInfo;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class ImportTaskInfo {
    /**
     * 导入任务ID
     */
    @JSONField(name = TASK_ID)
    private String taskId;

    /**
     * 导入任务名称
     */
    @JSONField(name = TASK_NAME)
    private String taskName;

    /**
     * 日志主题ID
     */
    @JSONField(name = TOPIC_ID)
    private String topicId;

    /**
     * 日志主题名称
     */
    @JSONField(name = TOPIC_NAME)
    private String topicName;

    /**
     * 日志项目ID
     */
    @JSONField(name = PROJECT_ID)
    private String projectId;

    /**
     * 日志项目名称
     */
    @JSONField(name = PROJECT_NAME)
    private String projectName;

    /**
     * 导入任务状态
     */
    @JSONField(name = "status", deserialize = false)
    private String status;

    private Integer statusCode;

    @JSONField(name = SOURCE_TYPE)
    private String sourceType;

    @JSONField(name = IMPORT_SOURCE_INFO)
    private ImportSourceInfo importSourceInfo;

    @JSONField(name = TARGET_INFO)
    private TargetInfo targetInfo;

    @JSONField(name = "TaskStatistics")
    private ImportTaskStatistics taskStatistics;

    @JSONField(serialize = false)
    public Integer getStatusCode() {
        return statusCode;
    }

    @JSONField(name = "status", serialize = false)
    public void setStatusCode(Object status) {
        this.status = status == null ? null : status.toString();
        this.statusCode = status instanceof Number ? ((Number) status).intValue() : null;
    }

    /**
     * 导入任务创建时间
     */
    @JSONField(name = CREATE_TIME)
    private String createTime;

    /**
     * 导入任务修改时间
     */
    @JSONField(name = MODIFY_TIME)
    private String modifyTime;

    /**
     * 导入配置
     */
    @JSONField(name = IMPORT_CONFIG)
    private ImportConfig importConfig;

    /**
     * 导入进度信息
     */
    @JSONField(name = PROGRESS)
    private ImportProgress progress;

    /**
     * 任务描述
     */
    @JSONField(name = DESCRIPTION)
    private String description;

    /**
     * 任务错误信息
     */
    @JSONField(name = ERROR_MESSAGE)
    private String errorMessage;
}
