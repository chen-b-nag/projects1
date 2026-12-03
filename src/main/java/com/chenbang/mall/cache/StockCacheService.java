package com.chenbang.mall.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Redis 库存预扣。
 * 只做并发削峰和快速失败，数据库原子 UPDATE 仍是最终一致性保障。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockCacheService {

    private static final String KEY_PREFIX = "mall:stock:sku:";

    /**
     * KEYS[1] 库存键，ARGV[1] 购买数量，ARGV[2] 数据库可售库存（用于首次初始化）
     * 返回 1 预扣成功，0 库存不足
     */
    private static final DefaultRedisScript<Long> DEDUCT_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('GET', KEYS[1]) " +
                    "if not current then " +
                    "  redis.call('SET', KEYS[1], ARGV[2], 'NX') " +
                    "  current = redis.call('GET', KEYS[1]) " +
                    "end " +
                    "if tonumber(current) < tonumber(ARGV[1]) then return 0 end " +
                    "redis.call('DECRBY', KEYS[1], ARGV[1]) " +
                    "return 1",
            Long.class);

    /**
     * 取消/关单时回补库存。
     * 键不存在说明缓存未初始化或已被清理，直接跳过，避免凭空创建错误的库存值。
     */
    private static final DefaultRedisScript<Long> RESTORE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('EXISTS', KEYS[1]) == 1 then " +
                    "  return redis.call('INCRBY', KEYS[1], ARGV[1]) " +
                    "end " +
                    "return -1",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    public boolean tryDeduct(Long skuId, int quantity, int dbAvailable) {
        try {
            Long result = stringRedisTemplate.execute(
                    DEDUCT_SCRIPT,
                    List.of(key(skuId)),
                    String.valueOf(quantity),
                    String.valueOf(Math.max(dbAvailable, 0)));
            return result != null && result == 1L;
        } catch (Exception e) {
            // Redis 故障时降级，交给数据库原子扣减兜底
            log.warn("Redis 预扣库存失败，降级到数据库 skuId={}", skuId, e);
            return true;
        }
    }

    public void restore(Long skuId, int quantity) {
        try {
            stringRedisTemplate.execute(
                    RESTORE_SCRIPT,
                    List.of(key(skuId)),
                    String.valueOf(quantity));
        } catch (Exception e) {
            log.warn("Redis 回补库存失败 skuId={}", skuId, e);
        }
    }

    /**
     * 数据库兜底失败时清空库存键，下次请求按数据库最新可售库存重建
     */
    public void evict(Long skuId) {
        try {
            stringRedisTemplate.delete(key(skuId));
        } catch (Exception e) {
            log.warn("Redis 清理库存键失败 skuId={}", skuId, e);
        }
    }

    private String key(Long skuId) {
        return KEY_PREFIX + skuId;
    }
}
