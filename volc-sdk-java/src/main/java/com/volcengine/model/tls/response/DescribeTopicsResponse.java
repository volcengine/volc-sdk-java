package com.volcengine.model.tls.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.Const;
import com.volcengine.model.tls.TopicInfo;
import com.volcengine.model.tls.exception.LogException;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

import java.util.List;

import static com.volcengine.model.tls.Const.TOTAL;

@Data
@ToString(callSuper = true)
@NoArgsConstructor
public class DescribeTopicsResponse extends CommonResponse {
    @JSONField(name = TOTAL)
    int total;
    @JSONField(name = Const.CURSOR)
    String cursor;
    @JSONField(name = Const.REGIONS)
    List<String> regions;
    @JSONField(name = Const.TOPICS_LIST_KEY)
    List<TopicInfo> topics;

    public DescribeTopicsResponse(Header[] headers) {
        super(headers);
    }

    @Override
    public DescribeTopicsResponse deSerialize(byte[] data, Class clazz) throws LogException {
        DescribeTopicsResponse response = (DescribeTopicsResponse) super.deSerialize(data, clazz);
        this.setTotal(response.getTotal());
        this.setCursor(response.getCursor());
        this.setRegions(response.getRegions());
        this.setTopics(response.getTopics());
        return this;
    }

    public List<TopicInfo> getTopic() {
        return topics;
    }

    public void setTopic(List<TopicInfo> topic) {
        this.topics = topic;
    }
}
