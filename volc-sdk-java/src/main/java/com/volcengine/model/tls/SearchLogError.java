package com.volcengine.model.tls;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.TOPIC_ID;

/** A per-topic error reported alongside the results of a multi-topic search. */
@Data
@NoArgsConstructor
public class SearchLogError {
    @JSONField(name = TOPIC_ID)
    private String topicId;

    @JSONField(name = "ErrorMsg")
    private String errorMsg;
}
