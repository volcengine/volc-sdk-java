package com.volcengine.model.livesaas.request;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

import java.util.List;

@Data
public class UpdateLiveChannelConfigRequest {

    @JSONField(name = "ActivityId")
    Long ActivityId;

    @JSONField(name = "LineId")
    Long LineId;

    @JSONField(name = "LineIndex")
    Integer LineIndex;

    @JSONField(name = "LineName")
    String LineName;

    @JSONField(name = "CoverImage")
    String CoverImage;

    @JSONField(name = "Resolution")
    List<String> Resolution;

    @JSONField(name = "PCDefaultResolution")
    String PCDefaultResolution;

    @JSONField(name = "MobileDefaultResolution")
    String MobileDefaultResolution;

    @JSONField(name = "MainBackupType")
    Integer MainBackupType;

    @JSONField(name = "LlsType")
    Integer LlsType;

    @JSONField(name = "TimeShiftType")
    Integer TimeShiftType;

    @JSONField(name = "LineLanguage")
    String LineLanguage;

    @JSONField(name = "ResolutionMappings")
    ResolutionMappings ResolutionMappings;

    @Data
    public static class ResolutionMappings {
        @JSONField(name = "Bd")
        String Bd;
        @JSONField(name = "Uhd")
        String Uhd;
        @JSONField(name = "Hd")
        String Hd;
        @JSONField(name = "Sd")
        String Sd;
    }
}
