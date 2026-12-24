package com.volcengine.model.tls.response;

import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

@ToString(callSuper = true)
@NoArgsConstructor
public class BindTopicProcessorResponse extends ProcessorMessageResponse {
    public BindTopicProcessorResponse(Header[] headers) {
        super(headers, null);
    }

    public BindTopicProcessorResponse(Header[] headers, byte[] data) {
        super(headers, data);
    }
}
