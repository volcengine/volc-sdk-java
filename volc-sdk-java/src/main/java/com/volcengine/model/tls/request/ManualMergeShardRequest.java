package com.volcengine.model.tls.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request to merge the specified shard with its adjacent shard. */
@Data
@NoArgsConstructor
public class ManualMergeShardRequest {
    @JSONField(name = "TopicId")
    private String topicId;
    @JSONField(name = "ShardId")
    private Integer shardId;

    public ManualMergeShardRequest(String topicId, Integer shardId) {
        this.topicId = topicId;
        this.shardId = shardId;
    }

    public boolean checkValidation() {
        return topicId != null && !topicId.isEmpty() && shardId != null;
    }
}
