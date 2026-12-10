package com.volcengine.model.beans.livesaas;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

import java.util.List;

@Data
public class AwardViewerLevelCondition {
    // 0：关闭观众等级限制；1：开启观众等级限制。
    @JSONField(name = "IsViewerLevelLimit")
    Integer IsViewerLevelLimit;
    @JSONField(name = "ViewerLevelConfigIds")
    List<Long> ViewerLevelConfigIds;
}
