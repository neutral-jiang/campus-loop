package com.campusloop.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campusloop.item.entity.ItemCategory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ItemCategoryMapper extends BaseMapper<ItemCategory> {

    @Select("SELECT * FROM item_category ORDER BY sort_order ASC, id ASC")
    List<ItemCategory> selectAllOrdered();
}
