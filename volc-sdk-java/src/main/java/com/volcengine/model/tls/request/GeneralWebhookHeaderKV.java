package com.volcengine.model.tls.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;
import static com.volcengine.model.tls.Const.KEY;
import static com.volcengine.model.tls.Const.VALUE;

@Data
@NoArgsConstructor
public class GeneralWebhookHeaderKV {
    @JSONField(name = "key", alternateNames = {KEY})
    private String key;

    @JSONField(name = "value", alternateNames = {VALUE})
    private String value;

    public GeneralWebhookHeaderKV(String key, String value) {
        this.key = key;
        this.value = value;
    }
}
