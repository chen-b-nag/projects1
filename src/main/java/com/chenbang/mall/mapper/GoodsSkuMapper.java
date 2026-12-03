package com.chenbang.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chenbang.mall.entity.GoodsSku;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 库存操作的原子 SQL。
 * 所有扣减都依赖单条 UPDATE 的条件判断，由数据库行锁保证并发安全，不需要先 select 再 update。
 */
public interface GoodsSkuMapper extends BaseMapper<GoodsSku> {

    /**
     * 下单预扣：locked_stock += quantity
     * 条件 stock - locked_stock >= quantity，可售库存不足时影响行数为 0
     */
    @Update("UPDATE t_goods_sku SET locked_stock = locked_stock + #{quantity}, update_time = NOW() " +
            "WHERE id = #{skuId} AND is_deleted = 0 AND stock - locked_stock >= #{quantity}")
    int lockStock(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);

    /**
     * 支付成功：真正出库，stock 和 locked_stock 同时减少
     */
    @Update("UPDATE t_goods_sku SET stock = stock - #{quantity}, locked_stock = locked_stock - #{quantity}, " +
            "version = version + 1, update_time = NOW() " +
            "WHERE id = #{skuId} AND is_deleted = 0 AND locked_stock >= #{quantity} AND stock >= #{quantity}")
    int confirmSale(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);

    /**
     * 取消/超时关单：释放预扣库存，locked_stock -= quantity
     */
    @Update("UPDATE t_goods_sku SET locked_stock = locked_stock - #{quantity}, version = version + 1, " +
            "update_time = NOW() WHERE id = #{skuId} AND is_deleted = 0 AND locked_stock >= #{quantity}")
    int releaseStock(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);
}
