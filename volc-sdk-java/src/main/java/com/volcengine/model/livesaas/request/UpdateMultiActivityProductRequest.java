package com.volcengine.model.livesaas.request;

import com.alibaba.fastjson.annotation.JSONField;
import com.volcengine.model.beans.livesaas.ProductCardMsg;
import lombok.Data;

import java.util.List;

@Data
public class UpdateMultiActivityProductRequest {
    @JSONField(name = "ActivityId")
    private Long ActivityId;
    @JSONField(name = "ProductConfigId")
    private Long ProductConfigId;
    @JSONField(name = "Products")
    private List<ProductCardMsg> Products;
    @JSONField(name = "ReorderIndex")
    private Boolean ReorderIndex;
    @JSONField(name = "NewProductInsertMode")
    private Integer NewProductInsertMode;
}
