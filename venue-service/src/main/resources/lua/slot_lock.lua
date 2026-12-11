-- 抢场预扣 Lua 脚本（判定 + 预扣原子执行，防并发超卖）
-- 调用方：SlotService.lockSlots（DefaultRedisScript<Long>，script result type = Long）
-- KEYS：slot:status:{slotId} 状态位列表（"1"可约 "2"锁定 "3"已约，key 不存在（GET 返回 nil）视为可约）
-- ARGV[1]：锁定状态位 TTL（秒），须覆盖支付超时时间（SlotService.LOCK_TTL_SECONDS = 2100）
-- 返回值：1 = 预扣成功（全部 key 已置 "2" 并带 TTL）；0 = 失败（存在任一 "2"/"3"，此时一个 key 都未改动）
-- 原子性：Redis 单线程执行整个脚本，"逐个判定 + 统一写入"两阶段之间不会被其他命令插入，
--         天然避免多时段组合下单的"部分成功"竞态，无需额外分布式锁
-- 逻辑：所有 key 当前值都不为 "2"/"3" 时，全部 SET 为 "2"（锁定）并设置 TTL，
--       返回 1 表示预扣成功；任一 key 为 "2"/"3"（已被锁定或已约）则返回 0（抢场失败，一个都不改）。
for i = 1, #KEYS do
    local v = redis.call('GET', KEYS[i])
    if v == '2' or v == '3' then
        return 0
    end
end
for i = 1, #KEYS do
    redis.call('SET', KEYS[i], '2', 'EX', tonumber(ARGV[1]))
end
return 1