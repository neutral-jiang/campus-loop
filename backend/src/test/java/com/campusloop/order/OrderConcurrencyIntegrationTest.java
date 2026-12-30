package com.campusloop.order;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.enums.MembershipPlan;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.order.dto.OrderCreateRequest;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.order.service.OrderService;
import com.campusloop.support.TestSecurityConfig;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 同一商品并发下单验证：真实 Spring 事务 + 真实 H2 行锁/条件更新，
 * 两个买家同时抢占同一件 ON_SALE 商品，只能产生一笔有效订单。
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class OrderConcurrencyIntegrationTest {

    private static final long BUYER_A = 8501L;
    private static final long BUYER_B = 8502L;
    private static final long SELLER = 8601L;
    private static final long ITEM = 9501L;
    private static final long CATEGORY = 9401L;

    @Autowired
    private OrderService orderService;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private MembershipOrderMapper membershipOrderMapper;
    @Autowired
    private TradeOrderMapper tradeOrderMapper;

    @BeforeEach
    void seed() {
        LocalDateTime now = TimeUtils.now();
        insertUser(BUYER_A, "race_buyer_a", "并发买家甲");
        insertUser(BUYER_B, "race_buyer_b", "并发买家乙");
        insertUser(SELLER, "race_seller", "并发商家");

        ItemCategory category = new ItemCategory();
        category.setId(CATEGORY);
        category.setName("并发测试分类");
        category.setSortOrder(1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);

        Item item = new Item();
        item.setId(ITEM);
        item.setSellerId(SELLER);
        item.setCategoryId(CATEGORY);
        item.setTitle("并发抢单商品");
        item.setDescription("<p>并发抢单商品</p>");
        item.setPrice(new BigDecimal("66.60"));
        item.setConditionLevel("GOOD");
        item.setStatus(ItemStatus.ON_SALE.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);

        insertMembership(BUYER_A, now);
        insertMembership(BUYER_B, now);
    }

    @AfterEach
    void clean() {
        tradeOrderMapper.delete(new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getItemId, ITEM));
        membershipOrderMapper.delete(new LambdaQueryWrapper<MembershipOrder>()
                .in(MembershipOrder::getUserId, List.of(BUYER_A, BUYER_B)));
        itemMapper.deleteById(ITEM);
        categoryMapper.deleteById(CATEGORY);
        userMapper.deleteBatchIds(List.of(BUYER_A, BUYER_B, SELLER));
    }

    @Test
    void onlyOneBuyerCanLockTheSameItemConcurrently() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<OrderCreateRequest> first = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                orderService.createOrder(BUYER_A, "USER", new OrderCreateRequest(ITEM));
                return new OrderCreateRequest(ITEM);
            });
            Future<OrderCreateRequest> second = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                orderService.createOrder(BUYER_B, "USER", new OrderCreateRequest(ITEM));
                return new OrderCreateRequest(ITEM);
            });
            start.countDown();

            int successes = 0;
            int conflicts = 0;
            for (Future<OrderCreateRequest> future : List.of(first, second)) {
                try {
                    future.get(10, TimeUnit.SECONDS);
                    successes++;
                } catch (java.util.concurrent.ExecutionException ex) {
                    if (ex.getCause() instanceof BusinessException business
                            && business.getCode() == 409) {
                        conflicts++;
                    } else {
                        throw ex;
                    }
                }
            }

            assertEquals(1, successes);
            assertEquals(1, conflicts);
            assertEquals(1L, tradeOrderMapper.selectCount(
                    new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getItemId, ITEM)));
            assertEquals(ItemStatus.LOCKED.name(), itemMapper.selectById(ITEM).getStatus());
            assertThrows(BusinessException.class,
                    () -> orderService.createOrder(BUYER_A, "USER", new OrderCreateRequest(ITEM)));
        } finally {
            pool.shutdownNow();
        }
    }

    private void insertUser(long id, String username, String nickname) {
        LocalDateTime now = TimeUtils.now();
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        user.setNickname(nickname);
        user.setRole(id == SELLER ? "MERCHANT" : "USER");
        user.setStatus("ACTIVE");
        user.setReputationScore(100);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
    }

    private void insertMembership(long userId, LocalDateTime now) {
        MembershipOrder membership = new MembershipOrder();
        membership.setOrderNo("MO-RACE-" + userId);
        membership.setUserId(userId);
        membership.setPlanCode(MembershipPlan.MONTHLY.getCode());
        membership.setPlanName(MembershipPlan.MONTHLY.getPlanName());
        membership.setAmount(new BigDecimal("9.90"));
        membership.setDurationDays(30);
        membership.setStatus(MembershipOrderStatus.PAID);
        membership.setValidFrom(now.minusDays(1));
        membership.setValidUntil(now.plusDays(29));
        membership.setPaidAt(now.minusDays(1));
        membership.setCreatedAt(now.minusDays(1));
        membership.setUpdatedAt(now.minusDays(1));
        membershipOrderMapper.insert(membership);
    }
}
