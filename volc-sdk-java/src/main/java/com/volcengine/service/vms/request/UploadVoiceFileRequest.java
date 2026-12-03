package com.volcengine.service.vms.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UploadVoiceFileRequest {
    private String fileName;
    private byte[] file;
}
