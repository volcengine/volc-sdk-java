package com.volcengine.model.tls.request.importtask;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class TosSourceInfo {
    @JSONField(name = BUCKET)
    private String bucket;
    
    @JSONField(name = PREFIX)
    private String prefix;
    
    @JSONField(name = "region", alternateNames = {"Region"})
    private String region;
    
    @JSONField(name = COMPRESS_TYPE)
    private String compressType;

    @JSONField(name = "incremental")
    private Boolean incremental;

    @JSONField(name = "import_archived")
    private Boolean importArchived;
}
