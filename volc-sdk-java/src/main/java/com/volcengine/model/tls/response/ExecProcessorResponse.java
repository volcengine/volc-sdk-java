package com.volcengine.model.tls.response;

import com.alibaba.fastjson.TypeReference;
import com.alibaba.fastjson.annotation.JSONField;
import com.alibaba.fastjson.parser.ParserConfig;
import com.alibaba.fastjson.util.TypeUtils;
import com.volcengine.model.tls.exception.LogException;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static com.volcengine.model.tls.Const.*;

@Data
@ToString(callSuper = true)
@NoArgsConstructor
public class ExecProcessorResponse extends CommonResponse {
    @JSONField(name = EXEC_STATUS)
    String execStatus;
    @JSONField(name = PROCESSED_LOG, deserialize = false)
    Map<String, Object> processedLog;
    @JSONField(name = "Error")
    String error;

    private List<Map<String, Object>> processedLogs;

    public ExecProcessorResponse(Header[] headers) {
        super(headers);
    }

    /**
     * @return 加工后的全部日志。旧版 getProcessedLog() 返回第一条日志。
     */
    @JSONField(serialize = false)
    public List<Map<String, Object>> getProcessedLogs() {
        return processedLogs;
    }

    @JSONField(name = PROCESSED_LOG, serialize = false)
    public void setProcessedLogs(Object value) {
        if (value instanceof Map) {
            processedLog = TypeUtils.cast(value, new TypeReference<Map<String, Object>>() {}.getType(),
                    ParserConfig.getGlobalInstance());
            processedLogs = Collections.singletonList(processedLog);
            return;
        }
        processedLogs = TypeUtils.cast(value, new TypeReference<List<Map<String, Object>>>() {}.getType(),
                ParserConfig.getGlobalInstance());
        processedLog = processedLogs == null || processedLogs.isEmpty() ? null : processedLogs.get(0);
    }

    @Override
    public ExecProcessorResponse deSerialize(byte[] data, Class clazz) throws LogException {
        ExecProcessorResponse response = (ExecProcessorResponse) super.deSerialize(data, clazz);
        this.setExecStatus(response.getExecStatus());
        this.setProcessedLog(response.getProcessedLog());
        this.processedLogs = response.processedLogs;
        this.setError(response.getError());
        return this;
    }
}
