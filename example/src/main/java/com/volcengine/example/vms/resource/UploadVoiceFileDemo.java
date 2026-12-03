package com.volcengine.example.vms.resource;

import com.alibaba.fastjson.JSON;
import com.volcengine.service.vms.VmsService;
import com.volcengine.service.vms.impl.VmsServiceImpl;
import com.volcengine.service.vms.request.UploadVoiceFileRequest;
import com.volcengine.service.vms.response.BasicResourceResult;
import com.volcengine.service.vms.response.CommonResponse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class UploadVoiceFileDemo {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: UploadVoiceFileDemo <wav-or-mp3-file>");
        }

        Path voiceFile = Paths.get(args[0]);
        UploadVoiceFileRequest request = new UploadVoiceFileRequest();
        request.setFileName(voiceFile.getFileName().toString());
        request.setFile(Files.readAllBytes(voiceFile));

        VmsService service = VmsServiceImpl.getInstance();
        try {
            service.setAccessKey(System.getenv("VOLC_ACCESSKEY"));
            service.setSecretKey(System.getenv("VOLC_SECRETKEY"));
            CommonResponse<BasicResourceResult> response = service.uploadVoiceFile(request);
            System.out.println(JSON.toJSONString(response));
        } finally {
            service.destroy();
        }
    }
}
