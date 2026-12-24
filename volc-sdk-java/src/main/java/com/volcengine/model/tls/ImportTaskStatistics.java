package com.volcengine.model.tls;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ImportTaskStatistics {
    @JSONField(name = "TaskStatus")
    private String taskStatus;
    @JSONField(name = "Transferred")
    private Long transferred;
    @JSONField(name = "Failed")
    private Long failed;
    @JSONField(name = "Skipped")
    private Long skipped;
    @JSONField(name = "NotExist")
    private Long notExist;
    @JSONField(name = "Total")
    private Long total;
    @JSONField(name = "BytesTransferred")
    private Long bytesTransferred;
    @JSONField(name = "BytesTotal")
    private Long bytesTotal;
}
