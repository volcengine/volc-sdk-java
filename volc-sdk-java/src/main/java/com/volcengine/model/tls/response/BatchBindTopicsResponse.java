package com.volcengine.model.tls.response;

import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

@ToString(callSuper = true)
@NoArgsConstructor
public class BatchBindTopicsResponse extends ProcessorMessageResponse {
    public BatchBindTopicsResponse(Header[] headers) {
        super(headers, null);
    }

    public BatchBindTopicsResponse(Header[] headers, byte[] data) {
        super(headers, data);
    }
}
