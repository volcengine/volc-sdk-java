package com.volcengine.model.tls.response;

import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

@ToString(callSuper = true)
@NoArgsConstructor
public class OperateProcessorResponse extends ProcessorMessageResponse {
    public OperateProcessorResponse(Header[] headers) {
        super(headers, null);
    }

    public OperateProcessorResponse(Header[] headers, byte[] data) {
        super(headers, data);
    }
}
