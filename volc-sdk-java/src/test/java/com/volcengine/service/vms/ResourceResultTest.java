package com.volcengine.service.vms;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.volcengine.service.vms.response.CommonResponse;
import com.volcengine.service.vms.response.QueryOpenGetResourceResult;
import com.volcengine.service.vms.response.ResourceResult;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ResourceResultTest {
    @Test
    public void retainsAuditTimeAndLegacyNulls() {
        String json = "{\"Result\":{\"Records\":[{\"State\":1,\"AuditTime\":1796025343000},"
            + "{\"State\":0,\"AuditTime\":0},{\"State\":2,\"AuditTime\":null},{\"State\":1}]}}";
        CommonResponse<QueryOpenGetResourceResult> response = JSON.parseObject(json,
            new TypeReference<CommonResponse<QueryOpenGetResourceResult>>() {});
        List<ResourceResult> records = response.getResult().getRecords();

        assertEquals(Long.valueOf(1796025343000L), records.get(0).getAuditTime());
        assertEquals(Long.valueOf(0L), records.get(1).getAuditTime());
        assertNull(records.get(2).getAuditTime());
        assertNull(records.get(3).getAuditTime());
    }

    @Test
    public void supportsExistingConstructor() {
        ResourceResult resource = new ResourceResult(1L, "key", ".wav", "voice.wav", 1, 0, null, 0, null);
        assertEquals("key", resource.getResourceKey());
        assertNull(resource.getAuditTime());
    }
}
