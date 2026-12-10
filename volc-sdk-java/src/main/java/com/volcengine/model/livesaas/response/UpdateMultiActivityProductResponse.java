package com.volcengine.model.livesaas.response;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.beans.livesaas.ProductCardMsg;
import com.volcengine.model.response.ResponseMetadata;
import lombok.Data;

import java.util.List;

@Data
public class UpdateMultiActivityProductResponse {
    @JSONField(name = "ResponseMetadata")
    ResponseMetadata responseMetadata;
    @JSONField(name = "Result")
    UpdateMultiActivityProductResponseBody result;

    @Data
    public static class UpdateMultiActivityProductResponseBody {
        @JSONField(name = "Products")
        private List<ProductCardMsg> Products;
        @JSONField(name = "ConfigProducts")
        private List<ProductCardMsg> ConfigProducts;
    }
}
