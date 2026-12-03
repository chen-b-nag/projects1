package com.chenbang.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.chenbang.mall.common.exception.BizException;
import com.chenbang.mall.dto.GoodsQueryDTO;
import com.chenbang.mall.entity.Category;
import com.chenbang.mall.entity.Goods;
import com.chenbang.mall.entity.GoodsSku;
import com.chenbang.mall.mapper.CategoryMapper;
import com.chenbang.mall.mapper.GoodsMapper;
import com.chenbang.mall.mapper.GoodsSkuMapper;
import com.chenbang.mall.service.GoodsService;
import com.chenbang.mall.vo.GoodsDetailVO;
import com.chenbang.mall.vo.GoodsListVO;
import com.chenbang.mall.vo.PageVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GoodsServiceImpl implements GoodsService {

    private static final String DETAIL_KEY_PREFIX = "mall:goods:detail:";
    private static final String NULL_SENTINEL = "__NULL__";

    private final GoodsMapper goodsMapper;
    private final GoodsSkuMapper goodsSkuMapper;
    private final CategoryMapper categoryMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mall.cache.goods-detail-enabled:true}")
    private boolean cacheEnabled;

    @Value("${mall.cache.goods-detail-ttl-seconds:300}")
    private long detailTtlSeconds;

    @Value("${mall.cache.goods-detail-null-ttl-seconds:60}")
    private long nullTtlSeconds;

    @Value("${mall.cache.goods-detail-ttl-jitter-seconds:60}")
    private long ttlJitterSeconds;

    @Override
    public PageVO<GoodsListVO> pageGoods(GoodsQueryDTO query) {
        long pageNo = Math.max(query.getPage(), 1);
        long pageSize = Math.min(Math.max(query.getSize(), 1), 50);

        LambdaQueryWrapper<Goods> wrapper = Wrappers.lambdaQuery(Goods.class)
                .eq(Goods::getStatus, 1)
                .eq(query.getCategoryId() != null, Goods::getCategoryId, query.getCategoryId())
                .ge(query.getMinPrice() != null, Goods::getPrice, query.getMinPrice())
                .le(query.getMaxPrice() != null, Goods::getPrice, query.getMaxPrice());

        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(Goods::getGoodsName, keyword)
                    .or()
                    .like(Goods::getGoodsTitle, keyword));
        }

        applySort(wrapper, query.getSort());

        IPage<Goods> pageResult = goodsMapper.selectPage(new Page<>(pageNo, pageSize), wrapper);
        List<GoodsListVO> records = pageResult.getRecords().stream()
                .map(this::toListVO)
                .toList();

        return PageVO.of(pageResult.getTotal(), pageResult.getCurrent(),
                pageResult.getSize(), pageResult.getPages(), records);
    }

    /**
     * 商品详情：先查 Redis，未命中再回源数据库并写缓存。
     * 缓存只影响展示，库存扣减始终走数据库原子 SQL，不会因为缓存导致超卖。
     */
    @Override
    public GoodsDetailVO getDetail(Long id) {
        String cacheKey = DETAIL_KEY_PREFIX + id;
        if (cacheEnabled) {
            String cached = readCache(cacheKey);
            if (cached != null) {
                if (NULL_SENTINEL.equals(cached)) {
                    throw new BizException(404, "商品不存在");
                }
                try {
                    return objectMapper.readValue(cached, GoodsDetailVO.class);
                } catch (JsonProcessingException e) {
                    log.warn("商品详情缓存解析失败，回源数据库 id={}", id, e);
                }
            }
        }

        GoodsDetailVO detail;
        try {
            detail = loadDetail(id);
        } catch (BizException e) {
            // 缓存空值，防止不存在的商品 id 反复穿透到数据库
            if (cacheEnabled && e.getCode() == 404) {
                writeCache(cacheKey, NULL_SENTINEL, nullTtlSeconds);
            }
            throw e;
        }

        if (cacheEnabled) {
            try {
                writeCache(cacheKey, objectMapper.writeValueAsString(detail), detailTtlSeconds);
            } catch (JsonProcessingException e) {
                log.warn("商品详情缓存序列化失败 id={}", id, e);
            }
        }
        return detail;
    }

    private GoodsDetailVO loadDetail(Long id) {
        Goods goods = goodsMapper.selectById(id);
        if (goods == null || !Integer.valueOf(1).equals(goods.getStatus())) {
            throw new BizException(404, "商品不存在");
        }

        Category category = categoryMapper.selectById(goods.getCategoryId());

        List<GoodsSku> skus = goodsSkuMapper.selectList(Wrappers.lambdaQuery(GoodsSku.class)
                .eq(GoodsSku::getGoodsId, id)
                .orderByAsc(GoodsSku::getId));

        List<GoodsDetailVO.SkuVO> skuVOs = skus.stream()
                .map(sku -> new GoodsDetailVO.SkuVO(
                        sku.getId(),
                        sku.getSkuSpec(),
                        sku.getPrice(),
                        sku.getStock(),
                        Math.max(0, nullToZero(sku.getStock()) - nullToZero(sku.getLockedStock()))))
                .toList();

        return new GoodsDetailVO(
                goods.getId(),
                goods.getCategoryId(),
                category == null ? null : category.getName(),
                goods.getGoodsName(),
                goods.getGoodsTitle(),
                goods.getGoodsDesc(),
                goods.getCoverImg(),
                goods.getPrice(),
                goods.getOriginalPrice(),
                goods.getSales(),
                goods.getStatus(),
                skuVOs);
    }

    private String readCache(String key) {
        try {
            return stringRedisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取商品详情缓存失败，降级查库 key={}", key, e);
            return null;
        }
    }

    private void writeCache(String key, String value, long baseTtlSeconds) {
        // 加随机抖动，避免大量 key 同时过期造成缓存雪崩
        long ttl = baseTtlSeconds + ThreadLocalRandom.current().nextLong(ttlJitterSeconds + 1);
        try {
            stringRedisTemplate.opsForValue().set(key, value, ttl, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("写入商品详情缓存失败 key={}", key, e);
        }
    }

    private GoodsListVO toListVO(Goods goods) {
        return new GoodsListVO(
                goods.getId(),
                goods.getCategoryId(),
                goods.getGoodsName(),
                goods.getGoodsTitle(),
                goods.getCoverImg(),
                goods.getPrice(),
                goods.getOriginalPrice(),
                goods.getSales());
    }

    private void applySort(LambdaQueryWrapper<Goods> wrapper, String sort) {
        String value = sort == null ? "" : sort;
        switch (value) {
            case "sales" -> wrapper.orderByDesc(Goods::getSales);
            case "price_asc" -> wrapper.orderByAsc(Goods::getPrice);
            case "price_desc" -> wrapper.orderByDesc(Goods::getPrice);
            case "new" -> wrapper.orderByDesc(Goods::getCreateTime);
            default -> wrapper.orderByDesc(Goods::getSales).orderByDesc(Goods::getId);
        }
    }

    private int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
