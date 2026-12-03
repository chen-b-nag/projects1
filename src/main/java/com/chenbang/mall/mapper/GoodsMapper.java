package com.chenbang.mall.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chenbang.mall.entity.Goods;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface GoodsMapper extends BaseMapper<Goods> {

    /**
     * 支付成功后累加商品销量
     */
    @Update("UPDATE t_goods SET sales = sales + #{quantity}, update_time = NOW() " +
            "WHERE id = #{goodsId} AND is_deleted = 0")
    int increaseSales(@Param("goodsId") Long goodsId, @Param("quantity") Integer quantity);
}
