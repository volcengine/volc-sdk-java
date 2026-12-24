package com.volcengine.model.tls.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LogTimeConfig 定义从 ES 文档中解析日志时间的配置。
 */
@Data
@NoArgsConstructor
public class LogTimeConfig {

    @JSONField(name = "log_time_field")
    private String logTimeField;

    @JSONField(name = "log_time_format")
    private String logTimeFormat;

    @JSONField(name = "log_time_zone")
    private String logTimeZone;

    @JSONField(name = "query_end_time")
    private Long queryEndTimeLong;

    @JSONField(name = "query_start_time")
    private Long queryStartTimeLong;

    @JSONField(serialize = false, deserialize = false)
    public Integer getQueryStartTime() {
        return queryStartTimeLong == null ? null : Math.toIntExact(queryStartTimeLong);
    }

    @JSONField(serialize = false, deserialize = false)
    public void setQueryStartTime(Integer queryStartTime) {
        this.queryStartTimeLong = queryStartTime == null ? null : queryStartTime.longValue();
    }

    @JSONField(serialize = false, deserialize = false)
    public Integer getQueryEndTime() {
        return queryEndTimeLong == null ? null : Math.toIntExact(queryEndTimeLong);
    }

    @JSONField(serialize = false, deserialize = false)
    public void setQueryEndTime(Integer queryEndTime) {
        this.queryEndTimeLong = queryEndTime == null ? null : queryEndTime.longValue();
    }
}
