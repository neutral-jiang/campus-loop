-- C 域：conversation(item_id, buyer_id) 唯一键迁移
-- 适用：2026-12-29 前创建、尚无 uk_conversation_item_buyer 的现有 campus_loop 库。
-- 全新初始化直接执行 001_schema.sql 即可（其中已包含该唯一键），不要重复执行本文件。
-- 若历史数据已有重复的 (item_id, buyer_id)，ALTER 会失败，需先人工清理重复行。
-- item_id 预留 NULL 以兼容表设计中的“订单会话”；C-01 P0 只创建商品会话，服务层必须保证 item_id 非空。

ALTER TABLE conversation
    ADD UNIQUE KEY uk_conversation_item_buyer (item_id, buyer_id);
