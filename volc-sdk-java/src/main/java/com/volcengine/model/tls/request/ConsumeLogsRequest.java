package com.volcengine.model.tls.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.*;

@Data
@NoArgsConstructor
public class ConsumeLogsRequest {
    @JSONField(name = CURSOR)
    String cursor;
    @JSONField(name = END_CURSOR)
    String endCursor;
    @JSONField(name = LOG_GROUP_COUNT)
    Integer logGroupCount;
    @JSONField(serialize = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private Integer requestedLogCount;
    @JSONField(serialize = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private Integer requestedSize;
    @JSONField(name = COMPRESSION)
    String compression;
    @JSONField(name = OFFSET)
    Long offset;
    @JSONField(name = PROCESSOR_ID_HUMP)
    String processorId;
    @JSONField(name = TOPIC_ID, serialize = false)
    String topicId;
    @JSONField(name = SHARD_ID, serialize = false)
    Integer shardId;
    @JSONField(serialize = false)
    String consumerGroupName;
    @JSONField(serialize = false)
    String consumerName;
    @JSONField(serialize = false)
    Boolean original;

    /** Maximum number of logs; null clears this setter's value. */
    public void setLogCount(Integer logCount) {
        this.requestedLogCount = logCount;
    }

    /** Maximum response size in bytes; null clears this setter's value. */
    public void setSize(Integer size) {
        this.requestedSize = size;
    }

    // Non-bean accessors avoid conflicts with subclasses that already supply wire getters.
    public Integer logCountLimit() { return requestedLogCount; }
    public Integer sizeLimit() { return requestedSize; }


    /**
     * @return 开始游标
     */
    public String getCursor() {
        return cursor;
    }

    /**
     * @param cursor 开始游标
     */
    public void setCursor(String cursor) {
        this.cursor = cursor;
    }

    /**
     * @return 结束游标
     */
    public String getEndCursor() {
        return endCursor;
    }

    /**
     * @param endCursor 结束游标
     */
    public void setEndCursor(String endCursor) {
        this.endCursor = endCursor;
    }

    /**
     * @return 想要返回的最大 logGroup 数量
     */
    public Integer getLogGroupCount() {
        return logGroupCount;
    }

    /**
     * @param logGroupCount 想要返回的最大 logGroup 数量
     */
    public void setLogGroupCount(Integer logGroupCount) {
        this.logGroupCount = logGroupCount;
    }

    /**
     * @return 返回数据的压缩格式支持lz4、zlib
     */
    public String getCompression() {
        return compression;
    }

    /**
     * @param compression 数据的压缩格式支持lz4、zlib
     */
    public void setCompression(String compression) {
        this.compression = compression;
    }

    /** Set the consumer processor ID; null and empty values omit it. */
    public void setProcessorId(String processorId) {
        this.processorId = processorId == null || processorId.isEmpty() ? null : processorId;
    }

    /**
     * @return 日志主题id
     */
    public String getTopicId() {
        return topicId;
    }

    /**
     * @param topicId 日志主题id
     */
    public void setTopicId(String topicId) {
        this.topicId = topicId;
    }

    /**
     * @return 消费的日志主题分区的 ID
     */
    public Integer getShardId() {
        return shardId;
    }

    /**
     * @param shardId 要消费日志的分区id
     */
    public void setShardId(Integer shardId) {
        this.shardId = shardId;
    }

    /**
     * @return 消费组名称
     */
    public String getConsumerGroupName() {
        return consumerGroupName;
    }

    /**
     * @param consumerGroupName 消费组名称
     */
    public void setConsumerGroupName(String consumerGroupName) {
        this.consumerGroupName = consumerGroupName;
    }

    /**
     * @return 消费者名称
     */
    public String getConsumerName() {
        return consumerName;
    }

    /**
     * @param consumerName 消费者名称
     */
    public void setConsumerName(String consumerName) {
        this.consumerName = consumerName;
    }

    @JSONField(serialize = false)
    public Boolean isOrigin() {
        return original;
    }

    @JSONField(serialize = false)
    public Boolean getOrigin() {
        return original;
    }

    public void setOrigin(Boolean origin) {
        this.original = origin;
    }

    @JSONField(serialize = false)
    public Boolean getOriginal() {
        return original;
    }

    public void setOriginal(Boolean original) {
        this.original = original;
    }

    /**
     * @return 检验必填参数，true合法false不合法
     */
    public boolean CheckValidation() {
        if (this.topicId == null || this.shardId == null || this.cursor == null) {
            return false;
        }
        return true;
    }
}
