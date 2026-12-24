package com.volcengine.model.tls.util;

import com.volcengine.model.tls.LogContent;
import com.volcengine.model.tls.LogItem;
import com.volcengine.model.tls.pb.PutLogRequest;

import java.util.List;

public class AdaptorUtil {
    private static final int MAX_LOGS_PER_LOG_GROUP = 10000;

    private AdaptorUtil() {
    }

    public static PutLogRequest.LogGroupList logItems2PbGroupList(String path, String source, List<LogItem> logs) {
        PutLogRequest.LogGroupList.Builder builder = PutLogRequest.LogGroupList.newBuilder();
        if (logs == null || logs.size() == 0) {
            return builder.build();
        }

        if (logs.size() <= MAX_LOGS_PER_LOG_GROUP) {
            PutLogRequest.LogGroup group = logItems2PbGroup(path, source, logs);
            return builder.addLogGroups(group).build();
        }

        for (int i = 0; i < logs.size(); i += MAX_LOGS_PER_LOG_GROUP) {
            int endIndex = Math.min(i + MAX_LOGS_PER_LOG_GROUP, logs.size());
            List<LogItem> subLogs = logs.subList(i, endIndex);
            PutLogRequest.LogGroup group = logItems2PbGroup(path, source, subLogs);
            builder.addLogGroups(group);
        }
        return builder.build();
    }

    public static PutLogRequest.LogGroup logItems2PbGroup(String path, String source, List<LogItem> logs) {
        PutLogRequest.LogGroup.Builder groupBuilder = PutLogRequest.LogGroup.newBuilder();
        if (logs == null || logs.size() == 0) {
            return groupBuilder.build();
        }
        if (path != null) {
            groupBuilder.setFileName(path);
        }
        if (source != null) {
            groupBuilder.setSource(source);
        }
        for (LogItem item : logs) {
            groupBuilder.addLogs(logItem2PbLog(item));
        }
        return groupBuilder.build();
    }

    public static PutLogRequest.Log logItem2PbLog(LogItem item) {
        long time = item.getTime();
        return logItem2PbLog(item, time == 0 ? System.currentTimeMillis() : time);
    }

    public static PutLogRequest.Log logItem2PbLog(LogItem item, long time) {
        PutLogRequest.Log.Builder logBuilder = PutLogRequest.Log.newBuilder().setTime(time);
        if (item.getTimeNs() != null) {
            logBuilder.setTimeNs(item.getTimeNs());
        }
        List<LogContent> contents = item.getContents();
        if (contents != null && contents.size() > 0) {
            for (LogContent content : contents) {
                PutLogRequest.LogContent.Builder contentBuilder = PutLogRequest.LogContent.newBuilder();
                contentBuilder.setKey(content.getKey());
                if (content.getValue() == null) {
                    contentBuilder.setValue("");
                } else {
                    contentBuilder.setValue(content.getValue());
                }
                logBuilder.addContents(contentBuilder.build());
            }
        }
        return logBuilder.build();
    }


}
