package com.campusloop.membership.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campusloop.membership.entity.MembershipOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MembershipOrderMapper extends BaseMapper<MembershipOrder> {

    /**
     * 锁定该用户的全部会员订单，串行化同一用户的支付与续期计算，防止并发重复延长有效期。
     */
    @Select("SELECT * FROM membership_order WHERE user_id = #{userId} ORDER BY id FOR UPDATE")
    List<MembershipOrder> selectByUserIdForUpdate(@Param("userId") Long userId);

    @Select("SELECT * FROM membership_order WHERE user_id = #{userId} AND status = 'PAID' "
            + "AND valid_until IS NOT NULL ORDER BY valid_until DESC LIMIT 1")
    MembershipOrder selectLatestPaid(@Param("userId") Long userId);

    @Select("SELECT COALESCE(SUM(amount), 0) FROM membership_order "
            + "WHERE status = 'PAID' AND paid_at >= #{from} AND paid_at < #{to}")
    BigDecimal sumPaidAmount(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Select("SELECT COUNT(*) FROM membership_order "
            + "WHERE status = 'PAID' AND paid_at >= #{from} AND paid_at < #{to}")
    long countPaid(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
