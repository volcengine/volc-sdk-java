package com.volcengine.model.livesaas;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.volcengine.model.livesaas.response.GetMergedReportResponse;
import com.volcengine.model.livesaas.response.GetReportResponse;
import com.volcengine.model.livesaas.response.GetVideoReportResponse;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;

public class OcrSensitiveOpenApiModelTest {

    @Test
    public void liveAndMergedReportsPreserveOcrSensitiveResults() {
        String liveJson = wrapLiveReport(ocrSensitiveRuleJson(true));
        GetReportResponse liveReport = JSON.parseObject(liveJson, GetReportResponse.class);
        Assert.assertEquals(JSON.parseObject(liveJson), JSON.parseObject(JSON.toJSONString(liveReport)));

        GetReportResponse.MachineDetail liveMachine = liveReport.getResult().getRuleResultDetails().get(0).getMachineDetails();
        Assert.assertEquals(Integer.valueOf(9), liveMachine.getMachineType());
        Assert.assertEquals(2, liveMachine.getOCRSensitiveResults().size());
        GetReportResponse.OCRSensitiveResult livePositive = liveMachine.getOCRSensitiveResults().get(0);
        Assert.assertEquals(Long.valueOf(9001L), livePositive.getMessageId());
        Assert.assertEquals("https://example.com/frame-1.jpg", livePositive.getImageURL());
        Assert.assertEquals(Long.valueOf(35L), livePositive.getStartTime());
        Assert.assertEquals(Long.valueOf(1796900035L), livePositive.getAbsoluteStartTime());
        Assert.assertEquals(Integer.valueOf(0), livePositive.getPositiveOrNegative());
        Assert.assertEquals(Arrays.asList("全网最低", "终身质保"), livePositive.getSensitiveWords());
        Assert.assertEquals(Integer.valueOf(2), livePositive.getSensitiveWordCount());
        Assert.assertEquals("画面中出现敏感词「全网最低、终身质保」", livePositive.getDescription());

        GetReportResponse.OCRSensitiveResult liveNegative = liveMachine.getOCRSensitiveResults().get(1);
        Assert.assertEquals(Integer.valueOf(1), liveNegative.getPositiveOrNegative());
        Assert.assertEquals(Integer.valueOf(12), liveNegative.getSensitiveWordCount());

        String mergedJson = wrapMergedReport(ocrSensitiveRuleJson(true));
        GetMergedReportResponse mergedReport = JSON.parseObject(mergedJson, GetMergedReportResponse.class);
        Assert.assertEquals(JSON.parseObject(mergedJson), JSON.parseObject(JSON.toJSONString(mergedReport)));

        GetMergedReportResponse.OCRSensitiveResult mergedPositive = mergedReport.getResult().getRuleResultDetails().get(0)
                .getMachineDetails().getOCRSensitiveResults().get(0);
        Assert.assertEquals(Long.valueOf(9001L), mergedPositive.getMessageId());
        Assert.assertEquals(Long.valueOf(1796900035L), mergedPositive.getAbsoluteStartTime());
        Assert.assertEquals(Arrays.asList("全网最低", "终身质保"), mergedPositive.getSensitiveWords());
        Assert.assertEquals(Integer.valueOf(2), mergedPositive.getSensitiveWordCount());
    }

    @Test
    public void videoReportPreservesOcrSensitiveResultsWithoutAbsoluteTime() {
        String inputWithAbsolute = wrapLiveReport(ocrSensitiveRuleJson(true));
        String expectedWithoutAbsolute = wrapLiveReport(ocrSensitiveRuleJson(false));

        GetVideoReportResponse videoReport = JSON.parseObject(inputWithAbsolute, GetVideoReportResponse.class);
        JSONObject encoded = JSON.parseObject(JSON.toJSONString(videoReport));
        Assert.assertEquals(JSON.parseObject(expectedWithoutAbsolute), encoded);

        GetVideoReportResponse.OCRSensitiveResult first = videoReport.getResult().getRuleResultDetails().get(0)
                .getMachineDetails().getOCRSensitiveResults().get(0);
        Assert.assertEquals(Long.valueOf(9001L), first.getMessageId());
        Assert.assertEquals("https://example.com/frame-1.jpg", first.getImageURL());
        Assert.assertEquals(Long.valueOf(35L), first.getStartTime());
        Assert.assertEquals(Integer.valueOf(0), first.getPositiveOrNegative());
        Assert.assertEquals(Arrays.asList("全网最低", "终身质保"), first.getSensitiveWords());
        Assert.assertEquals(Integer.valueOf(2), first.getSensitiveWordCount());
        Assert.assertEquals("画面中出现敏感词「全网最低、终身质保」", first.getDescription());

        JSONArray results = encoded.getJSONObject("Result").getJSONArray("RuleResultDetails")
                .getJSONObject(0).getJSONObject("MachineDetails").getJSONArray("OCRSensitiveResults");
        Assert.assertFalse(results.getJSONObject(0).containsKey("AbsoluteStartTime"));
        Assert.assertFalse(results.getJSONObject(1).containsKey("AbsoluteStartTime"));
    }

    @Test
    public void reportsPreserveNegativeCustomSensitiveFields() {
        String liveJson = wrapLiveReport(negativeCustomSensitiveRuleJson(true));
        GetReportResponse liveReport = JSON.parseObject(liveJson, GetReportResponse.class);
        Assert.assertEquals(JSON.parseObject(liveJson), JSON.parseObject(JSON.toJSONString(liveReport)));
        GetReportResponse.CustomSensitiveResult liveCustom = liveReport.getResult().getRuleResultDetails().get(0)
                .getMachineDetails().getCustomSensitiveResults().get(0);
        Assert.assertEquals("全网最低、终身质保", liveCustom.getSensitiveWord());
        Assert.assertEquals(Integer.valueOf(1), liveCustom.getPositiveOrNegative());
        Assert.assertEquals(Arrays.asList("全网最低", "终身质保"), liveCustom.getSensitiveWords());
        Assert.assertEquals(Integer.valueOf(2), liveCustom.getSensitiveWordCount());
        Assert.assertEquals("语音中未出现敏感词「全网最低、终身质保」", liveCustom.getDescription());

        String mergedJson = wrapMergedReport(negativeCustomSensitiveRuleJson(true));
        GetMergedReportResponse mergedReport = JSON.parseObject(mergedJson, GetMergedReportResponse.class);
        Assert.assertEquals(JSON.parseObject(mergedJson), JSON.parseObject(JSON.toJSONString(mergedReport)));
        GetMergedReportResponse.CustomSensitiveResult mergedCustom = mergedReport.getResult().getRuleResultDetails().get(0)
                .getMachineDetails().getCustomSensitiveResults().get(0);
        Assert.assertEquals(Integer.valueOf(1), mergedCustom.getPositiveOrNegative());
        Assert.assertEquals(Integer.valueOf(2), mergedCustom.getSensitiveWordCount());

        String videoInput = wrapLiveReport(negativeCustomSensitiveRuleJson(true));
        String videoExpected = wrapLiveReport(negativeCustomSensitiveRuleJson(false));
        GetVideoReportResponse videoReport = JSON.parseObject(videoInput, GetVideoReportResponse.class);
        Assert.assertEquals(JSON.parseObject(videoExpected), JSON.parseObject(JSON.toJSONString(videoReport)));
        GetVideoReportResponse.CustomSensitiveResult videoCustom = videoReport.getResult().getRuleResultDetails().get(0)
                .getMachineDetails().getCustomSensitiveResults().get(0);
        Assert.assertEquals("全网最低、终身质保", videoCustom.getSensitiveWord());
        Assert.assertEquals(Integer.valueOf(1), videoCustom.getPositiveOrNegative());
        Assert.assertEquals(Arrays.asList("全网最低", "终身质保"), videoCustom.getSensitiveWords());
        Assert.assertEquals(Integer.valueOf(2), videoCustom.getSensitiveWordCount());
        Assert.assertEquals("语音中未出现敏感词「全网最低、终身质保」", videoCustom.getDescription());
    }

    @Test
    public void legacyPositiveCustomSensitiveRemainsBackwardCompatible() {
        String legacyLive = "{\"Result\":{\"RuleResultDetails\":[{\"RuleId\":101,\"RuleType\":2,\"MachineDetails\":{"
                + "\"MachineType\":2,\"CustomSensitiveResults\":[{\"MessageId\":1,\"SensitiveWord\":\"保本\","
                + "\"Text\":\"绝对保本\",\"StartTime\":12,\"AbsoluteStartTime\":1796900012}]}}]}}";
        assertNoNegativeOrOcrSensitiveKeys(JSON.toJSONString(JSON.parseObject(legacyLive, GetReportResponse.class)));
        assertNoNegativeOrOcrSensitiveKeys(JSON.toJSONString(JSON.parseObject(legacyLive, GetMergedReportResponse.class)));

        String legacyVideo = "{\"Result\":{\"RuleResultDetails\":[{\"RuleId\":101,\"RuleType\":2,\"MachineDetails\":{"
                + "\"MachineType\":2,\"CustomSensitiveResults\":[{\"MessageId\":1,\"SensitiveWord\":\"保本\","
                + "\"Text\":\"绝对保本\",\"StartTime\":12}]}}]}}";
        assertNoNegativeOrOcrSensitiveKeys(JSON.toJSONString(JSON.parseObject(legacyVideo, GetVideoReportResponse.class)));
    }

    private void assertNoNegativeOrOcrSensitiveKeys(String encodedJson) {
        JSONObject machine = JSON.parseObject(encodedJson).getJSONObject("Result")
                .getJSONArray("RuleResultDetails").getJSONObject(0).getJSONObject("MachineDetails");
        Assert.assertFalse(machine.containsKey("OCRSensitiveResults"));
        JSONObject custom = machine.getJSONArray("CustomSensitiveResults").getJSONObject(0);
        Assert.assertFalse(custom.containsKey("PositiveOrNegative"));
        Assert.assertFalse(custom.containsKey("SensitiveWords"));
        Assert.assertFalse(custom.containsKey("SensitiveWordCount"));
        Assert.assertFalse(custom.containsKey("Description"));
    }

    private String wrapLiveReport(String ruleJson) {
        return "{\"ResponseMetadata\":{\"RequestId\":\"req-ocr\"},\"Result\":{\"RuleResultDetails\":[" + ruleJson + "]}}";
    }

    private String wrapMergedReport(String ruleJson) {
        return "{\"ResponseMetadata\":{\"RequestId\":\"req-ocr\"},\"Result\":{\"TaskDetails\":[{\"TaskId\":100}],"
                + "\"RuleResultDetails\":[" + ruleJson + "]}}";
    }

    private String ocrSensitiveRuleJson(boolean includeAbsoluteTime) {
        String abs1 = includeAbsoluteTime ? "\"AbsoluteStartTime\":1796900035," : "";
        String abs2 = includeAbsoluteTime ? "\"AbsoluteStartTime\":1796900095," : "";
        return "{"
                + "\"RuleId\":201,"
                + "\"RuleName\":\"OCR敏感词规则\","
                + "\"RuleType\":9,"
                + "\"MachineDetails\":{"
                + "\"MachineType\":9,"
                + "\"OCRSensitiveResults\":["
                + "{"
                + "\"MessageId\":9001,"
                + "\"ImageURL\":\"https://example.com/frame-1.jpg\","
                + "\"StartTime\":35,"
                + abs1
                + "\"PositiveOrNegative\":0,"
                + "\"SensitiveWords\":[\"全网最低\",\"终身质保\"],"
                + "\"SensitiveWordCount\":2,"
                + "\"Description\":\"画面中出现敏感词「全网最低、终身质保」\""
                + "},"
                + "{"
                + "\"MessageId\":9002,"
                + "\"ImageURL\":\"https://example.com/frame-2.jpg\","
                + "\"StartTime\":95,"
                + abs2
                + "\"PositiveOrNegative\":1,"
                + "\"SensitiveWords\":[\"风险提示\",\"投资有风险\"],"
                + "\"SensitiveWordCount\":12,"
                + "\"Description\":\"画面中未出现敏感词「风险提示、投资有风险」等12个词\""
                + "}"
                + "]"
                + "}"
                + "}";
    }

    private String negativeCustomSensitiveRuleJson(boolean includeAbsoluteTime) {
        String abs = includeAbsoluteTime ? "\"AbsoluteStartTime\":1796900045," : "";
        return "{"
                + "\"RuleId\":102,"
                + "\"RuleName\":\"语音负向敏感词规则\","
                + "\"RuleType\":2,"
                + "\"MachineDetails\":{"
                + "\"MachineType\":2,"
                + "\"CustomSensitiveResults\":[{"
                + "\"MessageId\":8001,"
                + "\"SensitiveWord\":\"全网最低、终身质保\","
                + "\"Text\":\"欢迎来到直播间\","
                + "\"StartTime\":45,"
                + abs
                + "\"PositiveOrNegative\":1,"
                + "\"SensitiveWords\":[\"全网最低\",\"终身质保\"],"
                + "\"SensitiveWordCount\":2,"
                + "\"Description\":\"语音中未出现敏感词「全网最低、终身质保」\""
                + "}]"
                + "}"
                + "}";
    }
}
