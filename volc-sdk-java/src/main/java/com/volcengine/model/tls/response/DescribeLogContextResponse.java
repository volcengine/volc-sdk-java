package com.volcengine.model.tls.response;

import com.alibaba.fastjson.TypeReference;
import com.alibaba.fastjson.annotation.JSONField;
import com.alibaba.fastjson.parser.ParserConfig;
import com.alibaba.fastjson.util.TypeUtils;
import com.volcengine.model.tls.exception.LogException;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

import java.util.List;
import java.util.Map;

import static com.volcengine.model.tls.Const.*;

@Data
@ToString(callSuper = true)
@NoArgsConstructor
public class DescribeLogContextResponse extends CommonResponse {

    @JSONField(name = PREV_OVER)
    Boolean prevOver;

    @JSONField(name = NEXT_OVER)
    Boolean nextOver;

    @JSONField(name = LOG_CONTEXT_INFOS, deserialize = false)
    List<Map<String, String>> logContextInfos;

    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private List<Map<String, Object>> rawLogContextInfos;

    public DescribeLogContextResponse(Header[] headers) {
        super(headers);
    }

    /**
     * @return 服务端返回的上下文日志，保留原始 JSON 类型，包括时间戳
     */
    @JSONField(serialize = false)
    public List<Map<String, Object>> getRawLogContextInfos() {
        return rawLogContextInfos;
    }

    @JSONField(name = LOG_CONTEXT_INFOS, serialize = false)
    public void setRawLogContextInfos(List<Map<String, Object>> rawLogContextInfos) {
        this.rawLogContextInfos = rawLogContextInfos;
        this.logContextInfos = TypeUtils.cast(rawLogContextInfos,
                new TypeReference<List<Map<String, String>>>() {}.getType(), ParserConfig.getGlobalInstance());
    }

    @Override
    public DescribeLogContextResponse deSerialize(byte[] data, Class clazz) throws LogException {
        DescribeLogContextResponse response = (DescribeLogContextResponse) super.deSerialize(data, clazz);
        this.setPrevOver(response.getPrevOver());
        this.setNextOver(response.getNextOver());
        this.setLogContextInfos(response.getLogContextInfos());
        this.rawLogContextInfos = response.rawLogContextInfos;
        return this;
    }
}
