package com.volcengine.model.tls.response;

import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

@ToString(callSuper = true)
@NoArgsConstructor
public class DeleteProcessorResponse extends ProcessorMessageResponse {
    public DeleteProcessorResponse(Header[] headers) {
        super(headers, null);
    }

    public DeleteProcessorResponse(Header[] headers, byte[] data) {
        super(headers, data);
    }
}
