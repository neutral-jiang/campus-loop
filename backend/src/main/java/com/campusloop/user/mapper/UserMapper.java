package com.campusloop.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campusloop.user.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<SysUser> {

    /**
     * 登录名大小写不敏感；唯一索引由数据库排序规则兜底。
     */
    @Select("SELECT * FROM sys_user WHERE LOWER(username) = LOWER(#{username}) LIMIT 1")
    SysUser selectByUsernameIgnoreCase(@Param("username") String username);
}
