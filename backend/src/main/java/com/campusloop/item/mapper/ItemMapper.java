package com.campusloop.item.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campusloop.item.entity.Item;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ItemMapper extends BaseMapper<Item> {

    /** 仅增加浏览数，不覆盖商品状态等并发字段。 */
    @Update("UPDATE item SET view_count = view_count + 1 WHERE id = #{id} AND status = 'ON_SALE'")
    int incrementViewCount(@Param("id") Long id);
}
