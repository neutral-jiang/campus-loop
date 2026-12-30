package com.campusloop.item.service;

import com.campusloop.common.api.PageResult;
import com.campusloop.item.dto.ItemUpsertRequest;
import com.campusloop.item.vo.CategoryView;
import com.campusloop.item.vo.ItemView;

import java.util.List;

/**
 * B 域商品业务接口。
 */
public interface ItemService {

    /** 公开：固定分类下拉 */
    List<CategoryView> listCategories();

    /** 公开：商品列表/搜索，仅返回 ON_SALE，按创建时间倒序分页 */
    PageResult<ItemView> searchPublic(String keyword, Long categoryId, String minPrice, String maxPrice,
                                      Integer page, Integer pageSize);

    /** 公开：商品详情；LOCKED/SOLD/OFF_SHELF 公开访问按 404 处理 */
    ItemView getPublicDetail(Long itemId);

    /** 商家：我的商品列表（本人全部状态） */
    PageResult<ItemView> listMyItems(Long userId, String status, Integer page, Integer pageSize);

    /** 商家：查看本人商品详情（含下架/锁定/售出，供编辑回填） */
    ItemView getMyItem(Long userId, Long itemId);

    /** 商家：发布商品（需有效会员、MERCHANT 角色） */
    ItemView createItem(Long userId, String role, ItemUpsertRequest request);

    /** 商家：编辑本人商品（LOCKED/SOLD 不可编辑） */
    ItemView updateItem(Long userId, String role, Long itemId, ItemUpsertRequest request);

    /** 商家：上下架（仅本人，ON_SALE ↔ OFF_SHELF） */
    ItemView changeShelf(Long userId, String role, Long itemId, String targetStatus);
}
