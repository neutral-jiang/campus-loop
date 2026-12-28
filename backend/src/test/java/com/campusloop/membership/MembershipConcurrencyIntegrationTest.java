package com.campusloop.membership;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.membership.service.MembershipService;
import com.campusloop.membership.vo.MembershipOrderView;
import com.campusloop.payment.enums.PaymentOutcome;
import com.campusloop.payment.service.MockPaymentService;
import com.campusloop.support.TestSecurityConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class MembershipConcurrencyIntegrationTest {

    private static final AtomicLong USER_IDS = new AtomicLong(500_000L);

    @Autowired
    private MembershipService membershipService;
    @Autowired
    private MockPaymentService mockPaymentService;
    @Autowired
    private MembershipOrderMapper membershipOrderMapper;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Long userId : createdUserIds) {
            membershipOrderMapper.delete(new LambdaQueryWrapper<MembershipOrder>()
                    .eq(MembershipOrder::getUserId, userId));
        }
        createdUserIds.clear();
    }

    @Test
    void concurrentPaymentOfSameOrderOnlyExtendsMembershipOnce() throws Exception {
        long userId = nextUserId();
        MembershipOrderView order = membershipService.createOrder(userId, "MONTHLY");
        Long orderId = Long.valueOf(order.id());

        List<MembershipOrderView> results = concurrently(List.of(
                () -> mockPaymentService.pay(orderId, userId, PaymentOutcome.SUCCESS),
                () -> mockPaymentService.pay(orderId, userId, PaymentOutcome.SUCCESS)));

        assertEquals(2, results.size());
        for (MembershipOrderView result : results) {
            assertEquals("PAID", result.status());
            assertEquals("9.90", result.amount());
        }

        MembershipOrder stored = membershipOrderMapper.selectById(orderId);
        assertNotNull(stored);
        assertEquals(MembershipOrderStatus.PAID, stored.getStatus());
        assertNotNull(stored.getValidFrom());
        assertNotNull(stored.getValidUntil());
        assertEquals(30, Duration.between(stored.getValidFrom(), stored.getValidUntil()).toDays());
        assertEquals(TimeUtils.format(stored.getValidUntil()), results.get(0).validUntil());
        assertEquals(TimeUtils.format(stored.getValidUntil()), results.get(1).validUntil());
        assertEquals(1L, membershipOrderMapper.selectCount(new LambdaQueryWrapper<MembershipOrder>()
                .eq(MembershipOrder::getUserId, userId)
                .eq(MembershipOrder::getStatus, MembershipOrderStatus.PAID)));
    }

    @Test
    void concurrentPaymentOfTwoOrdersExtendsSixtyDays() throws Exception {
        long userId = nextUserId();
        Long firstOrderId = Long.valueOf(membershipService.createOrder(userId, "MONTHLY").id());
        Long secondOrderId = Long.valueOf(membershipService.createOrder(userId, "MONTHLY").id());

        List<MembershipOrderView> results = concurrently(List.of(
                () -> mockPaymentService.pay(firstOrderId, userId, PaymentOutcome.SUCCESS),
                () -> mockPaymentService.pay(secondOrderId, userId, PaymentOutcome.SUCCESS)));

        assertEquals(2, results.size());
        for (MembershipOrderView result : results) {
            assertEquals("PAID", result.status());
        }

        List<MembershipOrder> paid = membershipOrderMapper.selectList(new LambdaQueryWrapper<MembershipOrder>()
                .eq(MembershipOrder::getUserId, userId)
                .eq(MembershipOrder::getStatus, MembershipOrderStatus.PAID));
        assertEquals(2, paid.size());
        LocalDateTime earliestStart = paid.stream().map(MembershipOrder::getValidFrom)
                .min(LocalDateTime::compareTo).orElseThrow();
        LocalDateTime latestEnd = paid.stream().map(MembershipOrder::getValidUntil)
                .max(LocalDateTime::compareTo).orElseThrow();
        assertEquals(60, Duration.between(earliestStart, latestEnd).toDays());
    }

    @Test
    void failedOrderCannotBeRevivedByConcurrentSuccessRequests() throws Exception {
        long userId = nextUserId();
        Long orderId = Long.valueOf(membershipService.createOrder(userId, "MONTHLY").id());
        MembershipOrderView failed = mockPaymentService.pay(orderId, userId, PaymentOutcome.FAILED);
        assertEquals("FAILED", failed.status());

        List<Integer> codes = concurrently(List.of(
                () -> paymentCode(orderId, userId, PaymentOutcome.SUCCESS),
                () -> paymentCode(orderId, userId, PaymentOutcome.SUCCESS)));

        assertEquals(List.of(409, 409), codes);
        MembershipOrder stored = membershipOrderMapper.selectById(orderId);
        assertEquals(MembershipOrderStatus.FAILED, stored.getStatus());
        assertNull(stored.getValidFrom());
        assertNull(stored.getValidUntil());
        assertNull(stored.getPaidAt());
    }

    @Test
    void concurrentCancelAndPayLeaveExactlyOneTerminalState() throws Exception {
        long userId = nextUserId();
        Long orderId = Long.valueOf(membershipService.createOrder(userId, "MONTHLY").id());

        List<Integer> codes = concurrently(List.of(
                () -> cancelCode(orderId, userId),
                () -> paymentCode(orderId, userId, PaymentOutcome.SUCCESS)));

        MembershipOrder stored = membershipOrderMapper.selectById(orderId);
        assertTrue(codes.contains(200), "cancel 与 pay 必须有一个成功");
        assertTrue(codes.contains(409), "cancel 与 pay 必须有一个返回 409");
        if (stored.getStatus() == MembershipOrderStatus.CANCELLED) {
            assertEquals(List.of(200, 409), codes);
            assertNull(stored.getValidUntil());
        } else {
            assertEquals(MembershipOrderStatus.PAID, stored.getStatus());
            assertEquals(List.of(409, 200), codes);
            assertNotNull(stored.getValidUntil());
        }
    }

    private long nextUserId() {
        long userId = USER_IDS.incrementAndGet();
        createdUserIds.add(userId);
        return userId;
    }

    private int paymentCode(Long orderId, Long userId, PaymentOutcome outcome) {
        try {
            mockPaymentService.pay(orderId, userId, outcome);
            return 200;
        } catch (BusinessException ex) {
            return ex.getCode();
        }
    }

    private int cancelCode(Long orderId, Long userId) {
        try {
            membershipService.cancelOrder(userId, orderId);
            return 200;
        } catch (BusinessException ex) {
            return ex.getCode();
        }
    }

    private <T> List<T> concurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = tasks.stream()
                    .map(task -> executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return task.call();
                    }))
                    .toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS), "并发线程未就绪");
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
