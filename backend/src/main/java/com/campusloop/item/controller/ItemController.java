package com.campusloop.item.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.dto.ItemUpsertRequest;
import com.campusloop.item.service.ItemImageStorageService;
import com.campusloop.item.service.ItemService;
import com.campusloop.item.vo.CategoryView;
import com.campusloop.item.vo.ItemView;
import com.campusloop.membership.api.MembershipQueryService;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.PublicEndpoint;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Tag(name = "商品", description = "商品公开浏览/搜索、商家发布管理与图片上传（B 域 #6）")
@RestController
@RequestMapping("/api/v1/items")
public class ItemController {

    private final ItemService itemService;
    private final ItemImageStorageService imageStorageService;
    private final MembershipQueryService membershipQueryService;

    public ItemController(ItemService itemService, ItemImageStorageService imageStorageService,
                          MembershipQueryService membershipQueryService) {
        this.itemService = itemService;
        this.imageStorageService = imageStorageService;
        this.membershipQueryService = membershipQueryService;
    }

    @PublicEndpoint
    @Operation(summary = "公开：商品列表/搜索（仅在售）")
    @GetMapping
    public ApiResponse<PageResult<ItemView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String minPrice,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(itemService.searchPublic(keyword, categoryId, minPrice, maxPrice, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开：商品详情")
    @GetMapping("/{id}")
    public ApiResponse<ItemView> detail(@PathVariable Long id) {
        return ApiResponse.ok(itemService.getPublicDetail(id));
    }

    @PublicEndpoint
    @Operation(summary = "公开：固定分类下拉")
    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories() {
        return ApiResponse.ok(itemService.listCategories());
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：我的商品列表（全部状态）")
    @GetMapping("/mine")
    public ApiResponse<PageResult<ItemView>> mine(
            @CurrentUser LoginUser user,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(itemService.listMyItems(user.id(), status, page, pageSize));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：我的商品详情（供编辑回填，含全部状态）")
    @GetMapping("/mine/{id}")
    public ApiResponse<ItemView> myDetail(@CurrentUser LoginUser user, @PathVariable Long id) {
        return ApiResponse.ok(itemService.getMyItem(user.id(), id));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：发布商品")
    @PostMapping
    public ApiResponse<ItemView> create(@CurrentUser LoginUser user,
                                        @Valid @RequestBody ItemUpsertRequest request) {
        return ApiResponse.ok(itemService.createItem(user.id(), user.role(), request));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：编辑本人商品")
    @PutMapping("/{id}")
    public ApiResponse<ItemView> update(@CurrentUser LoginUser user,
                                        @PathVariable Long id,
                                        @Valid @RequestBody ItemUpsertRequest request) {
        return ApiResponse.ok(itemService.updateItem(user.id(), user.role(), id, request));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：上下架商品")
    @PostMapping("/{id}/status")
    public ApiResponse<ItemView> shelf(@CurrentUser LoginUser user,
                                       @PathVariable Long id,
                                       @RequestBody Map<String, String> body) {
        return ApiResponse.ok(itemService.changeShelf(user.id(), user.role(), id, body.get("status")));
    }

    @RequireRole("MERCHANT")
    @Operation(summary = "商家：上传商品图片")
    @PostMapping("/images")
    public ApiResponse<Map<String, String>> upload(@CurrentUser LoginUser user,
                                                   @RequestParam("file") MultipartFile file) {
        if (!membershipQueryService.isActive(user.id())) {
            throw BusinessException.forbidden("有效会员才可上传商品图片");
        }
        String url = imageStorageService.store(file);
        return ApiResponse.ok(Map.of("url", url));
    }
}
