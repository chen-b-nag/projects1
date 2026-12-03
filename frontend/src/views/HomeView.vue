<template>
  <div class="home">
    <section class="hero">
      <div class="container hero-inner">
        <div class="hero-copy">
          <span class="eyebrow">AI POWERED SHOPPING</span>
          <h1>把挑选好物，<br />变成一件简单的事。</h1>
          <p>精选数码与办公外设，真实库存、实时价格，下单即锁定库存。</p>
          <div class="hero-search">
            <el-input
              v-model="filters.keyword"
              size="large"
              placeholder="搜索商品，比如：耳机、键盘"
              clearable
              @keyup.enter="search"
            />
            <el-button type="primary" size="large" @click="search">搜索</el-button>
          </div>
        </div>

        <aside class="hero-panel">
          <div class="hero-panel-title">为什么选择智选</div>
          <ul>
            <li>
              <strong>真实库存</strong>
              <span>Redis 预扣 + 数据库兜底，不超卖</span>
            </li>
            <li>
              <strong>极速下单</strong>
              <span>原子扣减，毫秒级响应</span>
            </li>
            <li>
              <strong>订单可追踪</strong>
              <span>完整状态机，支付发货全程可见</span>
            </li>
          </ul>
        </aside>
      </div>
    </section>

    <section class="container listing">
      <div class="toolbar">
        <div class="toolbar-title">
          <span class="eyebrow">CURATED GOODS</span>
          <h2>精选好物</h2>
        </div>
        <div class="toolbar-actions">
          <el-select v-model="filters.sort" style="width: 148px" @change="search">
            <el-option label="销量优先" value="sales" />
            <el-option label="最新上架" value="new" />
            <el-option label="价格从低到高" value="price_asc" />
            <el-option label="价格从高到低" value="price_desc" />
          </el-select>
          <div class="price-filter">
            <el-input-number v-model="filters.minPrice" :min="0" :controls="false" placeholder="最低价" />
            <span>—</span>
            <el-input-number v-model="filters.maxPrice" :min="0" :controls="false" placeholder="最高价" />
            <el-button @click="search">筛选</el-button>
          </div>
        </div>
      </div>

      <div class="category-bar">
        <button
          class="category-chip"
          :class="{ active: !filters.categoryId }"
          @click="selectCategory(undefined)"
        >
          全部
        </button>
        <button
          v-for="category in categories"
          :key="category.id"
          class="category-chip"
          :class="{ active: filters.categoryId === category.id }"
          @click="selectCategory(category.id)"
        >
          {{ category.name }}
        </button>
      </div>

      <div v-loading="loading" class="goods-area">
        <div v-if="records.length" class="goods-grid">
          <article v-for="goods in records" :key="goods.id" class="product-card" @click="goDetail(goods.id)">
            <div class="product-media">
              <el-image :src="goods.coverImg" fit="cover">
                <template #error>
                  <div class="img-fallback">{{ goods.goodsName?.slice(0, 2) }}</div>
                </template>
              </el-image>
              <span v-if="goods.originalPrice > goods.price" class="save-tag">
                立省 ¥{{ money(goods.originalPrice - goods.price) }}
              </span>
            </div>
            <div class="product-body">
              <h3>{{ goods.goodsName }}</h3>
              <p>{{ goods.goodsTitle }}</p>
              <div class="product-meta">
                <span class="price">¥{{ money(goods.price) }}</span>
                <span class="sales">已售 {{ goods.sales }}</span>
              </div>
            </div>
          </article>
        </div>
        <el-empty v-else-if="!loading" description="没有找到符合条件的商品">
          <el-button type="primary" plain @click="reset">重置筛选</el-button>
        </el-empty>
      </div>

      <div v-if="total > 0" class="pager">
        <el-pagination
          v-model:current-page="page"
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          @current-change="load"
        />
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { fetchGoods } from '../api/goods'
import { fetchCategories } from '../api/category'

const router = useRouter()
const loading = ref(false)
const records = ref([])
const categories = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 9

const filters = reactive({
  keyword: '',
  categoryId: undefined,
  sort: 'sales',
  minPrice: undefined,
  maxPrice: undefined
})

const money = (value) => Number(value ?? 0).toFixed(2)

async function load() {
  loading.value = true
  try {
    const params = {
      page: page.value,
      size: pageSize,
      sort: filters.sort
    }
    if (filters.keyword.trim()) {
      params.keyword = filters.keyword.trim()
    }
    if (filters.categoryId !== undefined && filters.categoryId !== null) {
      params.categoryId = filters.categoryId
    }
    if (filters.minPrice !== undefined && filters.minPrice !== null) {
      params.minPrice = filters.minPrice
    }
    if (filters.maxPrice !== undefined && filters.maxPrice !== null) {
      params.maxPrice = filters.maxPrice
    }
    const data = await fetchGoods(params)
    records.value = data.records ?? []
    total.value = Number(data.total ?? 0)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function selectCategory(categoryId) {
  filters.categoryId = categoryId
  search()
}

async function loadCategories() {
  try {
    categories.value = await fetchCategories()
  } catch {
    categories.value = []
  }
}

function reset() {
  filters.keyword = ''
  filters.categoryId = undefined
  filters.minPrice = undefined
  filters.maxPrice = undefined
  filters.sort = 'sales'
  search()
}

function goDetail(id) {
  router.push(`/goods/${id}`)
}

onMounted(() => {
  loadCategories()
  load()
})
</script>

<style scoped>
.hero {
  background:
    radial-gradient(circle at 86% 16%, rgba(217, 131, 36, 0.22), transparent 42%),
    linear-gradient(135deg, #0f2a23, #1f6f5c 66%, #2b8a71);
  color: #f4f1e8;
  padding: 64px 0 72px;
}

.hero-inner {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(0, 0.75fr);
  gap: 56px;
  align-items: center;
}

.hero-copy .eyebrow {
  color: #f0b46a;
}

.hero-copy h1 {
  margin: 16px 0;
  font-size: clamp(34px, 4vw, 54px);
  line-height: 1.12;
  letter-spacing: -0.5px;
}

.hero-copy p {
  margin: 0;
  max-width: 520px;
  color: rgba(244, 241, 232, 0.74);
  line-height: 1.7;
  font-size: 15px;
}

.hero-search {
  display: flex;
  gap: 10px;
  margin-top: 30px;
  max-width: 520px;
}

.hero-search :deep(.el-input__wrapper) {
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.96);
}

.hero-panel {
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 20px;
  padding: 26px;
  backdrop-filter: blur(8px);
}

.hero-panel-title {
  font-size: 11px;
  letter-spacing: 2px;
  color: #f0b46a;
  margin-bottom: 14px;
}

.hero-panel ul {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 16px;
}

.hero-panel li {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding-bottom: 14px;
  border-bottom: 1px dashed rgba(255, 255, 255, 0.14);
}

.hero-panel li:last-child {
  border-bottom: 0;
  padding-bottom: 0;
}

.hero-panel strong {
  font-size: 15px;
}

.hero-panel span {
  font-size: 12px;
  color: rgba(244, 241, 232, 0.64);
}

.listing {
  padding-top: 52px;
}

.toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 28px;
  flex-wrap: wrap;
}

.toolbar h2 {
  margin: 8px 0 0;
  font-size: 28px;
}

.toolbar-actions {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.price-filter {
  display: flex;
  align-items: center;
  gap: 8px;
}

.price-filter :deep(.el-input-number) {
  width: 96px;
}

.category-bar {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 24px;
}

.category-chip {
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink-soft);
  border-radius: 999px;
  padding: 9px 18px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.category-chip:hover {
  border-color: #2b8a71;
  color: #1f6f5c;
}

.category-chip.active {
  background: #0f2a23;
  border-color: #0f2a23;
  color: #f4f1e8;
}

.goods-area {
  min-height: 280px;
}

.goods-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 24px;
}

.product-card {
  background: var(--card);
  border-radius: var(--radius);
  overflow: hidden;
  border: 1px solid rgba(231, 226, 215, 0.85);
  cursor: pointer;
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}

.product-card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow);
}

.product-media {
  position: relative;
  aspect-ratio: 1 / 1;
  background: #eef0ea;
}

.product-media :deep(.el-image) {
  width: 100%;
  height: 100%;
  display: block;
}

.product-media :deep(img) {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.save-tag {
  position: absolute;
  top: 14px;
  left: 14px;
  background: rgba(194, 65, 12, 0.92);
  color: #fff;
  font-size: 11px;
  padding: 5px 9px;
  border-radius: 999px;
}

.product-body {
  padding: 18px 18px 20px;
}

.product-body h3 {
  margin: 0 0 6px;
  font-size: 17px;
}

.product-body p {
  margin: 0;
  min-height: 36px;
  color: var(--ink-soft);
  font-size: 12px;
  line-height: 1.5;
}

.product-meta {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-top: 14px;
}

.product-meta .price {
  font-size: 20px;
}

.sales {
  color: var(--ink-soft);
  font-size: 12px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 40px;
}

@media (max-width: 960px) {
  .hero-inner {
    grid-template-columns: 1fr;
    gap: 36px;
  }

  .goods-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 620px) {
  .hero {
    padding: 44px 0 52px;
  }

  .goods-grid {
    grid-template-columns: 1fr;
  }

  .hero-search {
    flex-direction: column;
  }
}
</style>
