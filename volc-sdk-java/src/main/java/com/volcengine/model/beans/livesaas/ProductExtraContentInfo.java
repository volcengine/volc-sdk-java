package com.volcengine.model.beans.livesaas;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

@Data
public class ProductExtraContentInfo {
    @JSONField(name = "Url")
    String Url;
    @JSONField(name = "Version")
    String Version;
    @JSONField(name = "ExpireTime")
    Long ExpireTime;
    @JSONField(name = "Size")
    Long Size;
}
