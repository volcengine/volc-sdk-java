package com.volcengine.model.tls.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.exception.LogException;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

import java.util.List;

/** Response to a manual shard merge. */
@Data
@ToString(callSuper = true)
@NoArgsConstructor
public final class ManualMergeShardResponse extends CommonResponse {
    @JSONField(name = "Shards")
    private List<ShardQueryResponse> shards;

    public ManualMergeShardResponse(Header[] headers) {
        super(headers);
    }

    @Override
    public ManualMergeShardResponse deSerialize(byte[] data, Class clazz) throws LogException {
        ManualMergeShardResponse response = (ManualMergeShardResponse) super.deSerialize(data, clazz);
        setShards(response.getShards());
        return this;
    }
}
