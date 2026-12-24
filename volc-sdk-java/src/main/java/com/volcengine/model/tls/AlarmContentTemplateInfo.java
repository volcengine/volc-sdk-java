package com.volcengine.model.tls;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.tls.request.DingTalkContentTemplateInfo;
import com.volcengine.model.tls.request.EmailContentTemplateInfo;
import com.volcengine.model.tls.request.LarkContentTemplateInfo;
import com.volcengine.model.tls.request.SmsContentTemplateInfo;
import com.volcengine.model.tls.request.VmsContentTemplateInfo;
import com.volcengine.model.tls.request.WeChatContentTemplateInfo;
import com.volcengine.model.tls.request.WebhookContentTemplateInfo;
import lombok.Data;
import lombok.NoArgsConstructor;

import static com.volcengine.model.tls.Const.ALARM_CONTENT_TEMPLATE_ID;
import static com.volcengine.model.tls.Const.ALARM_CONTENT_TEMPLATE_NAME;
import static com.volcengine.model.tls.Const.CREATE_TIME;
import static com.volcengine.model.tls.Const.DING_TALK_CONTENT;
import static com.volcengine.model.tls.Const.EMAIL_CONTENT;
import static com.volcengine.model.tls.Const.LARK_CONTENT;
import static com.volcengine.model.tls.Const.MODIFY_TIME;
import static com.volcengine.model.tls.Const.SMS_CONTENT;
import static com.volcengine.model.tls.Const.VMS_CONTENT;
import static com.volcengine.model.tls.Const.WEBHOOK_CONTENT;
import static com.volcengine.model.tls.Const.WE_CHAT_CONTENT;

@Data
@NoArgsConstructor
public class AlarmContentTemplateInfo {

    /** 告警内容模板 ID. */
    @JSONField(name = ALARM_CONTENT_TEMPLATE_ID)
    private String alarmContentTemplateId;

    /** 告警内容模板名称. */
    @JSONField(name = ALARM_CONTENT_TEMPLATE_NAME)
    private String alarmContentTemplateName;

    /** 短信告警内容. */
    @JSONField(name = SMS_CONTENT)
    private String smsContent;

    /** 语音告警内容. */
    @JSONField(name = VMS_CONTENT)
    private String vmsContent;

    /** 邮件告警内容. */
    @JSONField(name = EMAIL_CONTENT)
    private String emailContent;

    /** Webhook 告警内容. */
    @JSONField(name = WEBHOOK_CONTENT)
    private String webhookContent;

    /** 钉钉告警内容. */
    @JSONField(name = DING_TALK_CONTENT)
    private String dingTalkContent;

    /** 飞书告警内容. */
    @JSONField(name = LARK_CONTENT)
    private String larkContent;

    /** 微信告警内容. */
    @JSONField(name = WE_CHAT_CONTENT)
    private String weChatContent;

    /** 创建时间. */
    @JSONField(name = CREATE_TIME)
    private String createTime;

    /** 修改时间. */
    @JSONField(name = MODIFY_TIME)
    private String modifyTime;

    @JSONField(name = "Sms")
    private SmsContentTemplateInfo sms;

    @JSONField(name = "Vms")
    private VmsContentTemplateInfo vms;

    @JSONField(name = "Email")
    private EmailContentTemplateInfo email;

    @JSONField(name = "Webhook")
    private WebhookContentTemplateInfo webhook;

    @JSONField(name = "DingTalk")
    private DingTalkContentTemplateInfo dingTalk;

    @JSONField(name = "Lark")
    private LarkContentTemplateInfo lark;

    @JSONField(name = "WeChat")
    private WeChatContentTemplateInfo weChat;

    @JSONField(name = "IsDefault")
    private Boolean isDefault;

    public String getSmsContent() {
        return smsContent != null || sms == null ? smsContent : sms.getContent();
    }

    public String getVmsContent() {
        return vmsContent != null || vms == null ? vmsContent : vms.getContent();
    }

    public String getEmailContent() {
        return emailContent != null || email == null ? emailContent : email.getContent();
    }

    public String getWebhookContent() {
        return webhookContent != null || webhook == null ? webhookContent : webhook.getContent();
    }

    public String getDingTalkContent() {
        return dingTalkContent != null || dingTalk == null ? dingTalkContent : dingTalk.getContent();
    }

    public String getLarkContent() {
        return larkContent != null || lark == null ? larkContent : lark.getContent();
    }

    public String getWeChatContent() {
        return weChatContent != null || weChat == null ? weChatContent : weChat.getContent();
    }
}
