package com.campusloop.item.dto;

import jakarta.validation.constraints.*;
import java.util.List;

/**
 * 商家发布/编辑商品请求体。字段校验规则与 BR-03 对齐；后端仍会复验图片类型/大小/数量。
 */
public record ItemUpsertRequest(
        @NotNull(message = "分类不能为空")
        Long categoryId,

        @NotBlank(message = "标题不能为空")
        @Size(min = 2, max = 80, message = "标题长度为 2-80 个字符")
        String title,

        @Size(max = 300, message = "摘要不超过 300 个字符")
        String summary,

        @NotBlank(message = "商品描述不能为空")
        @Size(max = 50000, message = "描述不超过 50000 字符")
        String description,

        @NotBlank(message = "价格不能为空")
        String price,

        String conditionLevel,

        @NotEmpty(message = "至少上传 1 张图片")
        @Size(min = 1, max = 9, message = "图片数量为 1-9 张")
        List<String> imageUrls
) {
}
