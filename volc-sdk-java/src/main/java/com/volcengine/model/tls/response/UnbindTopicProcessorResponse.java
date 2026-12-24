package com.volcengine.model.tls.response;

import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

@ToString(callSuper = true)
@NoArgsConstructor
public class UnbindTopicProcessorResponse extends ProcessorMessageResponse {
    public UnbindTopicProcessorResponse(Header[] headers) {
        super(headers, null);
    }

    public UnbindTopicProcessorResponse(Header[] headers, byte[] data) {
        super(headers, data);
    }
}
