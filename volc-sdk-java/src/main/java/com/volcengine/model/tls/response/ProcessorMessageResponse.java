package com.volcengine.model.tls.response;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.annotation.JSONField;
import lombok.Getter;
import org.apache.http.Header;

public class ProcessorMessageResponse extends CommonResponse {
    @Getter
    @JSONField(name = "Message")
    private String message;

    protected ProcessorMessageResponse() {
    }

    protected ProcessorMessageResponse(Header[] headers, byte[] data) {
        super(headers);
        if (data != null && data.length > 0) {
            JSONObject body = JSON.parseObject(data, JSONObject.class);
            if (body != null) {
                message = body.getString("Message");
            }
        }
    }
}
