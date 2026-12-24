package com.volcengine.model.tls.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.google.protobuf.InvalidProtocolBufferException;
import com.volcengine.model.tls.exception.LogException;
import com.volcengine.model.tls.pb.PutLogRequest;
import com.volcengine.model.tls.pb.RawLog;
import com.volcengine.util.EncodeUtil;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.apache.http.Header;

import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.volcengine.model.tls.Const.*;


@Data
@ToString(callSuper = true)
@NoArgsConstructor
public class ConsumeLogsResponse extends CommonResponse {
    private static final String TLS_LOG_DATA_TYPE = "x-tls-log-data-type";

    PutLogRequest.LogGroupList logGroupList;
    @JSONField(name = LOGS)
    PutLogRequest.LogGroupList logs;
    String xTlsCursor;
    @JSONField(name = CURSOR)
    String cursor;
    int xTlsCount;
    @JSONField(name = COUNT)
    int count;
    String decompress;
    boolean origin;

    public ConsumeLogsResponse(Header[] headers, String decompress, Boolean origin) {
        super(headers);
        this.decompress = decompress;
        if (origin) {
            this.origin = Boolean.parseBoolean(this.getFirstHeader(TLS_ORIGINAL_HEADER));
        }
    }

    @Override
    public ConsumeLogsResponse deSerialize(byte[] data, Class clazz) throws LogException {
        int declaredCount = Integer.parseInt(getFirstHeader(X_TLS_COUNT));
        if (origin) {
            String dataType = getFirstHeader(TLS_LOG_DATA_TYPE);
            boolean originalPb = dataType == null || "PB".equals(dataType);
            if (!originalPb && data == null && declaredCount != 0) {
                throw originalDecodeError("RawLogGroupListList parse error", new IOException("Missing original response body"));
            }
            RawLog.RawLogGroupListList rawLogGroupListList;
            try {
                rawLogGroupListList = data == null
                        ? RawLog.RawLogGroupListList.getDefaultInstance()
                        : RawLog.RawLogGroupListList.parseFrom(data);
            } catch (InvalidProtocolBufferException e) {
                throw originalDecodeError("RawLogGroupListList parse error", e);
            }
            if (originalPb) {
                int receivedCount = rawLogGroupListList.getRawLogGroupListsCount();
                if (receivedCount != declaredCount) {
                    throw originalDecodeError("RawLogGroupListList parse error",
                            new IOException("Expected " + declaredCount + " original PB frames but received " + receivedCount));
                }
            }
            PutLogRequest.LogGroupList.Builder builder = PutLogRequest.LogGroupList.newBuilder();
            for (RawLog.RawLogGroupList raw : rawLogGroupListList.getRawLogGroupListsList()) {
                byte[] decompressBytes;
                try {
                    String compression = raw.getCompressType().toLowerCase(Locale.ROOT);
                    int originLen = raw.getOriginLen();
                    decompressBytes = EncodeUtil.decompress(raw.getData().toByteArray(), originLen, compression);
                    int decodedLength = decompressBytes == null ? 0 : decompressBytes.length;
                    // Uncompressed frames may omit OriginLen, which decodes as zero.
                    if ((LZ4.equals(compression) || ZLIB.equals(compression) || (originalPb && originLen != 0))
                            && decodedLength != originLen) {
                        throw new IOException("Original block length does not match OriginLen");
                    }
                } catch (Exception e) {
                    throw originalDecodeError("decompress error", e);
                }

                PutLogRequest.LogGroupList groupList;
                try {
                    groupList = decompressBytes == null ? PutLogRequest.LogGroupList.getDefaultInstance()
                            : PutLogRequest.LogGroupList.parseFrom(decompressBytes);
                } catch (InvalidProtocolBufferException e) {
                    // A partial batch cannot use the tail cursor. The server decides the next safe cursor.
                    throw originalDecodeError("LogGroupList parse error", e);
                }
                boolean hasLogs = false;
                for (PutLogRequest.LogGroup logGroup : groupList.getLogGroupsList()) {
                    hasLogs |= logGroup.getLogsCount() > 0;
                    builder.addLogGroups(addExtendFields(logGroup, raw.getExtendFieldsMap()));
                }
                if (originalPb && raw.getLogCount() > 0 && !hasLogs) {
                    throw originalDecodeError("LogGroupList parse error",
                            new IOException("Original block declares logs but contains none"));
                }
            }
            this.setLogGroupList(builder.build());
        } else {
            byte[] decompressBytes = data;
            String compression = getDecompress();
            if (compression != null && data != null && (data.length > 0 || declaredCount != 0)) {
                int bodyRawSize = Integer.valueOf(this.getFirstHeader(X_TLS_BODY_RAW_SIZE));

                try {
                    decompressBytes = EncodeUtil.decompress(data, bodyRawSize, compression.toLowerCase(Locale.ROOT));
                } catch (Exception e) {
                    throw new LogException("decompress error", "RequestId is:" + getRequestId(), getRequestId());
                }
            }
            PutLogRequest.LogGroupList groups = null;
            if (decompressBytes != null) {
                try {
                    groups = PutLogRequest.LogGroupList.parseFrom(decompressBytes);
                } catch (InvalidProtocolBufferException e) {
                    throw new LogException("LogGroupList parse error", "RequestId is:" + getRequestId(), getRequestId());
                }
            }
            int receivedCount = groups == null ? 0 : groups.getLogGroupsCount();
            if (receivedCount != declaredCount) {
                throw new LogException("LogGroupList parse error",
                        "Expected " + declaredCount + " log groups but received " + receivedCount, getRequestId());
            }
            this.setLogGroupList(groups);
        }
        this.setLogs(this.getLogGroupList());
        this.setXTlsCursor(this.getFirstHeader(X_TLS_CURSOR));
        this.setXTlsCount(declaredCount);
        this.setCursor(this.getXTlsCursor());
        this.setCount(this.getXTlsCount());
        return this;
    }

    private LogException originalDecodeError(String errorCode, Exception cause) {
        LogException failure = new LogException(errorCode, "RequestId is:" + getRequestId(), getRequestId());
        failure.initCause(cause);
        return failure;
    }

    private static PutLogRequest.LogGroup addExtendFields(PutLogRequest.LogGroup group,
                                                          Map<String, String> extendFields) {
        if (extendFields.isEmpty()) {
            return group;
        }
        Set<String> existingKeys = new HashSet<>();
        for (PutLogRequest.LogTag tag : group.getLogTagsList()) {
            existingKeys.add(tag.getKey());
        }
        PutLogRequest.LogGroup.Builder builder = group.toBuilder();
        for (Map.Entry<String, String> entry : extendFields.entrySet()) {
            if (!existingKeys.contains(entry.getKey())) {
                builder.addLogTags(PutLogRequest.LogTag.newBuilder()
                        .setKey(entry.getKey()).setValue(entry.getValue()));
            }
        }
        return builder.build();
    }

    public PutLogRequest.LogGroupList getLogs() {
        return logs != null ? logs : logGroupList;
    }

    public String getCursor() {
        return cursor != null ? cursor : xTlsCursor;
    }

    public int getCount() {
        return count != 0 ? count : xTlsCount;
    }
}
