package com.campusloop.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campusloop.item.entity.ItemImage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ItemImageMapper extends BaseMapper<ItemImage> {

    @Select("SELECT * FROM item_image WHERE item_id = #{itemId} ORDER BY sort_order ASC, id ASC")
    List<ItemImage> selectByItemId(@Param("itemId") Long itemId);
}
