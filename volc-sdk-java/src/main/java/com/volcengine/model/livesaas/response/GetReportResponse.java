package com.volcengine.model.livesaas.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.beans.livesaas.Tag;
import com.volcengine.model.response.ResponseMetadata;
import lombok.Data;

import java.util.List;

@Data
public class GetReportResponse {
    @JSONField(name = "ResponseMetadata")
    ResponseMetadata responseMetadata;
    @JSONField(name = "Result")
    GetReportResponseBody result;

    @Data
    public static class GetReportResponseBody {
        @JSONField(name = "TaskDetail")
        TaskDetail TaskDetail;
        @JSONField(name = "TaskResult")
        TaskResult TaskResult;
        @JSONField(name = "RuleResultDetails")
        List<RuleResultDetail> RuleResultDetails;
    }

    @Data
    public static class PieChart {
        @JSONField(name = "Title")
        String Title;
        @JSONField(name = "Count")
        Integer Count;
    }

    @Data
    public static class StatisticalData {
        @JSONField(name = "ViolationList")
        List<PieChart> ViolationList;
        @JSONField(name = "ImageLLMAnalysisList")
        List<PieChart> ImageLlMAnalysisList;
        @JSONField(name = "TextLLMAnalysisList")
        List<PieChart> TextLlMAnalysisList;
    }

    @Data
    public static class ManualDetail {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "ManualComment")
        String ManualComment;
        @JSONField(name = "Auditor")
        String Auditor;
        @JSONField(name = "UserId")
        Long UserId;
        @JSONField(name = "ManualSource")
        Integer ManualSource;
        @JSONField(name = "CreatedTime")
        Long CreatedTime;
        @JSONField(name = "ManualStatus")
        Integer ManualStatus;
    }

    @Data
    public static class TaskResult {
        @JSONField(name = "MachineStartTime")
        Long MachineStartTime;
        @JSONField(name = "MachineEndTime")
        Long MachineEndTime;
        @JSONField(name = "Cost")
        Integer Cost;
        @JSONField(name = "ManualEndTime")
        Long ManualEndTime;
        @JSONField(name = "ASRResult")
        ASRResult ASRResult;
        @JSONField(name = "RecordURL")
        String RecordURL;
        @JSONField(name = "StatisticalData")
        StatisticalData StatisticalData;
        @JSONField(name = "ManualDetails")
        List<ManualDetail> ManualDetails;
        @JSONField(name = "FinalManualStatus")
        Integer FinalManualStatus;
    }

    @Data
    public static class Utterance {
        @JSONField(name = "StartTime")
        Integer StartTime;
        @JSONField(name = "EndTime")
        Integer EndTime;
        @JSONField(name = "Text")
        public String Text;
    }

    @Data
    public static class ASRResult {
        @JSONField(name = "Text")
        String Text;
        @JSONField(name = "Utterances")
        Utterance[] Utterances;
    }

    @Data
    public static class MachineDetail {
        // 机审记录类型：1系统敏感词 2自定义敏感词 3豆包文本大模型 4豆包图片大模型 5OCR文字 6OCR滚动字幕 9OCR敏感词
        @JSONField(name = "MachineType")
        Integer MachineType;
        @JSONField(name = "AnalysisTexts")
        List<AnalysisText> AnalysisTexts;
        @JSONField(name = "AnalysisImages")
        List<AnalysisImage> AnalysisImages;
        @JSONField(name = "CustomSensitiveResults")
        List<CustomSensitiveResult> CustomSensitiveResults;
        @JSONField(name = "SystemSensitiveResults")
        List<SystemSensitiveResult> SystemSensitiveResults;
        @JSONField(name = "OCRTextRecognitionResults")
        List<OCRTextRecognitionResult> OCRTextRecognitionResults;
        @JSONField(name = "OCRBottomSubtitleResults")
        List<OCRBottomSubtitleResult> OCRBottomSubtitleResults;
        @JSONField(name = "OCRSensitiveResults")
        List<OCRSensitiveResult> OCRSensitiveResults;
    }

    @Data
    public static class OCRSensitiveResult {
        @JSONField(name = "MessageId")
        Long MessageId;
        // 单帧截图签名链接（不合并相邻帧）。
        @JSONField(name = "ImageURL")
        String ImageURL;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        // 检测方向：0正向（出现敏感词触发），1负向（未出现敏感词触发）。
        @JSONField(name = "PositiveOrNegative")
        Integer PositiveOrNegative;
        // 命中/未出现敏感词列表，最多返回 10 个。
        @JSONField(name = "SensitiveWords")
        List<String> SensitiveWords;
        // 命中/未出现敏感词总数 N。
        @JSONField(name = "SensitiveWordCount")
        Integer SensitiveWordCount;
        @JSONField(name = "Description")
        String Description;
    }

    @Data
    public static class OCRTextRecognitionResult {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "ImageURLs")
        List<String> ImageURLs;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "EndTime")
        Long EndTime;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "AbsoluteEndTime")
        Long AbsoluteEndTime;
        @JSONField(name = "Description")
        String Description;
        @JSONField(name = "Type")
        String Type;
    }

    @Data
    public static class OCRBottomSubtitleResult {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "ImageURLs")
        List<String> ImageURLs;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "EndTime")
        Long EndTime;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "AbsoluteEndTime")
        Long AbsoluteEndTime;
        @JSONField(name = "Description")
        String Description;
        @JSONField(name = "Type")
        String Type;
    }

    @Data
    public static class PresetScriptResult {
        @JSONField(name = "ASRText")
        String ASRText;
        @JSONField(name = "ScriptSimilarity")
        Integer ScriptSimilarity;
        @JSONField(name = "PresetScriptText")
        Integer PresetScriptText;
    }

    @Data
    public static class AnalysisText {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "Text")
        String Text;
        @JSONField(name = "Type")
        String Type;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "EndTime")
        Long EndTime;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "AbsoluteEndTime")
        Long AbsoluteEndTime;
        @JSONField(name = "Description")
        String Description;
    }

    @Data
    public static class AnalysisImage {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "ImageURLs")
        List<String> ImageURLs;
        @JSONField(name = "Type")
        String Type;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "EndTime")
        Long EndTime;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "AbsoluteEndTime")
        Long AbsoluteEndTime;
        @JSONField(name = "Description")
        String Description;
    }

    @Data
    public static class CustomSensitiveResult {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "SensitiveWord")
        String SensitiveWord;
        @JSONField(name = "Text")
        String Text;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "AuditID")
        Long AuditID;
        @JSONField(name = "MuteExecutionStatus")
        String MuteExecutionStatus;
        @JSONField(name = "MuteExecutionDetail")
        MuteExecutionDetail MuteExecutionDetail;
        // PENDING、SUCCEEDED、FALLBACK_MUTE、FAILED；缺省表示没有替换执行状态。
        @JSONField(name = "VoiceReplaceExecutionStatus")
        String VoiceReplaceExecutionStatus;
        @JSONField(name = "VoiceReplaceExecutionDetail")
        VoiceReplaceExecutionDetail VoiceReplaceExecutionDetail;
        // 检测方向：0正向（缺省默认），1负向（未出现敏感词触发）。
        @JSONField(name = "PositiveOrNegative")
        Integer PositiveOrNegative;
        // 负向未出现敏感词列表，最多返回 10 个；正向缺省。
        @JSONField(name = "SensitiveWords")
        List<String> SensitiveWords;
        // 负向未出现敏感词总数 N；正向缺省。
        @JSONField(name = "SensitiveWordCount")
        Integer SensitiveWordCount;
        // 负向触发原因文案；正向缺省。
        @JSONField(name = "Description")
        String Description;
    }

    @Data
    public static class SystemSensitiveResult {
        @JSONField(name = "MessageId")
        Long MessageId;
        @JSONField(name = "Text")
        String Text;
        @JSONField(name = "AbsoluteStartTime")
        Long AbsoluteStartTime;
        @JSONField(name = "StartTime")
        Long StartTime;
        @JSONField(name = "AuditID")
        Long AuditID;
        @JSONField(name = "MuteExecutionStatus")
        String MuteExecutionStatus;
        @JSONField(name = "MuteExecutionDetail")
        MuteExecutionDetail MuteExecutionDetail;
    }

    @Data
    public static class VoiceReplaceExecutionDetail {
        // 命中区间的 PTS，单位为毫秒。
        @JSONField(name = "BeginPtsMs")
        Long BeginPtsMs;
        @JSONField(name = "EndPtsMs")
        Long EndPtsMs;
        // 执行结果发生时间，Unix 毫秒时间戳；PENDING 时为 0。
        @JSONField(name = "OccurredAt")
        Long OccurredAt;
        // 候选替换文本，不代表已经成功执行。
        @JSONField(name = "ReplacementText")
        String ReplacementText;
    }

    @Data
    public static class MuteExecutionDetail {
        @JSONField(name = "BeginPtsMs")
        Long BeginPtsMs;
        @JSONField(name = "EndPtsMs")
        Long EndPtsMs;
        @JSONField(name = "OccurredAt")
        Long OccurredAt;
        @JSONField(name = "Reason")
        String Reason;
    }

    @Data
    public static class RuleResultDetail {
        @JSONField(name = "RuleId")
        Long RuleId;
        @JSONField(name = "RuleName")
        String RuleName;
        @JSONField(name = "FinalManualStatus")
        Integer FinalManualStatus;
        @JSONField(name = "ManualDetails")
        List<ManualDetail> ManualDetails;
        @JSONField(name = "FinalMachineStatus")
        Integer FinalMachineStatus;
        @JSONField(name = "MachineDetails")
        MachineDetail MachineDetails;
        @JSONField(name = "RuleType")
        Integer RuleType;
        @JSONField(name = "ViolationType")
        Integer ViolationType;
    }

    @Data
    public static class TaskDetail {
        @JSONField(name = "TaskId")
        Long TaskId;
        @JSONField(name = "TaskName")
        String TaskName;
        @JSONField(name = "ProjectName")
        String ProjectName;
        @JSONField(name = "TaskType")
        Integer TaskType;
        @JSONField(name = "TaskTypeDesc")
        String TaskTypeDesc;
        @JSONField(name = "Status")
        Integer Status;
        @JSONField(name = "ScenarioId")
        Long ScenarioId;
        @JSONField(name = "LivePullURL")
        String LivePullURL;
        @JSONField(name = "CreatedTime")
        Long CreatedTime;
        @JSONField(name = "UpdatedTime")
        Long UpdatedTime;
        @JSONField(name = "CallbackURL")
        String CallbackURL;
        @JSONField(name = "Extra")
        String Extra;
        @JSONField(name = "ActivityId")
        Long ActivityId;
        @JSONField(name = "Tags")
        List<Tag> Tags;
        @JSONField(name = "ActivityName")
        String ActivityName;
    }
}
