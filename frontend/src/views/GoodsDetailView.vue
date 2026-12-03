<template>
  <div class="container detail-page">
    <el-breadcrumb separator="/">
      <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
      <el-breadcrumb-item>{{ detail?.goodsName || '商品详情' }}</el-breadcrumb-item>
    </el-breadcrumb>

    <div v-loading="loading" class="detail-wrap">
      <div v-if="detail" class="detail-grid">
        <div class="detail-media">
          <el-image :src="detail.coverImg" fit="cover">
            <template #error>
              <div class="img-fallback large">{{ detail.goodsName?.slice(0, 2) }}</div>
            </template>
          </el-image>
        </div>

        <div class="detail-info">
          <span class="eyebrow">{{ detail.categoryName || '精选好物' }}</span>
          <h1>{{ detail.goodsName }}</h1>
          <p class="subtitle">{{ detail.goodsTitle }}</p>

          <div class="price-row">
            <span class="price">¥{{ money(selectedSku?.price ?? detail.price) }}</span>
            <span v-if="detail.originalPrice" class="original">¥{{ money(detail.originalPrice) }}</span>
            <span class="sales">已售 {{ detail.sales }}</span>
          </div>

          <div class="option-block">
            <label>规格</label>
            <el-radio-group v-model="selectedSkuId">
              <el-radio-button
                v-for="sku in detail.skus"
                :key="sku.id"
                :value="sku.id"
                :disabled="sku.availableStock <= 0"
              >
                {{ sku.skuSpec }}
              </el-radio-button>
            </el-radio-group>
          </div>

          <div class="option-block">
            <label>数量</label>
            <el-input-number v-model="quantity" :min="1" :max="maxQuantity" />
            <span v-if="selectedSku" class="stock-hint">
              {{ selectedSku.availableStock > 0 ? `可售 ${selectedSku.availableStock} 件` : '暂时缺货' }}
            </span>
          </div>

          <div class="buy-row">
            <el-button
              size="large"
              :loading="adding"
              :disabled="!selectedSku || selectedSku.availableStock <= 0"
              @click="handleAddCart"
            >
              加入购物车
            </el-button>
            <el-button
              type="primary"
              size="large"
              :disabled="!selectedSku || selectedSku.availableStock <= 0"
              @click="openBuy"
            >
              立即购买
            </el-button>
            <el-button size="large" @click="router.back()">返回</el-button>
          </div>

          <div class="service-row">
            <span>正品保障</span>
            <span>极速发货</span>
            <span>七天无理由</span>
          </div>
        </div>
      </div>

      <el-empty v-else-if="!loading" description="商品不存在或已下架">
        <el-button type="primary" @click="router.push('/')">返回首页</el-button>
      </el-empty>
    </div>

    <section v-if="detail" class="desc-section">
      <h2>商品详情</h2>
      <p>{{ detail.goodsDesc }}</p>
    </section>

    <el-dialog v-model="buyVisible" title="确认收货信息" width="460px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="收件人" prop="receiverName">
          <el-input v-model="form.receiverName" placeholder="请输入收件人姓名" />
        </el-form-item>
        <el-form-item label="手机号" prop="receiverPhone">
          <el-input v-model="form.receiverPhone" maxlength="11" placeholder="请输入 11 位手机号" />
        </el-form-item>
        <el-form-item label="收货地址" prop="receiverAddress">
          <el-input v-model="form.receiverAddress" type="textarea" :rows="2" placeholder="请输入详细地址" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" placeholder="选填" />
        </el-form-item>
      </el-form>

      <div class="dialog-summary">
        <span>{{ detail?.goodsName }} · {{ selectedSku?.skuSpec }} × {{ quantity }}</span>
        <strong class="price">¥{{ money((selectedSku?.price ?? 0) * quantity) }}</strong>
      </div>

      <template #footer>
        <el-button @click="buyVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitOrder">提交订单</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="successVisible" title="下单成功" width="420px">
      <div class="success-box">
        <p>订单已创建，库存已为你锁定。</p>
        <div class="success-row">
          <span>订单号</span>
          <strong>{{ successOrder?.orderNo }}</strong>
        </div>
        <div class="success-row">
          <span>应付金额</span>
          <strong class="price">¥{{ money(successOrder?.payAmount) }}</strong>
        </div>
      </div>
      <template #footer>
        <el-button @click="successVisible = false">继续逛逛</el-button>
        <el-button type="primary" @click="goOrders">查看订单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchGoodsDetail } from '../api/goods'
import { addCart } from '../api/cart'
import { createOrder } from '../api/order'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const detail = ref(null)
const selectedSkuId = ref(null)
const quantity = ref(1)

const buyVisible = ref(false)
const adding = ref(false)
const submitting = ref(false)
const successVisible = ref(false)
const successOrder = ref(null)
const formRef = ref(null)

const form = reactive({
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
  remark: ''
})

const rules = {
  receiverName: [{ required: true, message: '请输入收件人', trigger: 'blur' }],
  receiverPhone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  receiverAddress: [{ required: true, message: '请输入收货地址', trigger: 'blur' }]
}

const selectedSku = computed(() => detail.value?.skus?.find((sku) => sku.id === selectedSkuId.value) ?? null)
const maxQuantity = computed(() => Math.max(1, selectedSku.value?.availableStock ?? 1))
const money = (value) => Number(value ?? 0).toFixed(2)

watch(selectedSkuId, () => {
  quantity.value = 1
})

async function load() {
  loading.value = true
  try {
    const data = await fetchGoodsDetail(route.params.id)
    detail.value = data
    const firstAvailable = data.skus?.find((sku) => sku.availableStock > 0) ?? data.skus?.[0]
    selectedSkuId.value = firstAvailable?.id ?? null
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

function openBuy() {
  if (!selectedSku.value || selectedSku.value.availableStock <= 0) return
  buyVisible.value = true
}

async function handleAddCart() {
  if (!selectedSku.value || selectedSku.value.availableStock <= 0 || adding.value) return
  adding.value = true
  try {
    await addCart({
      userId: 1,
      skuId: selectedSku.value.id,
      quantity: quantity.value
    })
    ElMessage.success('已加入购物车')
  } finally {
    adding.value = false
  }
}

async function submitOrder() {
  if (!formRef.value || !selectedSku.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  submitting.value = true
  try {
    const clientToken = globalThis.crypto?.randomUUID?.()
      ?? `web-${Date.now()}-${Math.random().toString(16).slice(2)}`

    const order = await createOrder({
      userId: 1,
      clientToken,
      items: [{ skuId: selectedSku.value.id, quantity: quantity.value }],
      receiverName: form.receiverName,
      receiverPhone: form.receiverPhone,
      receiverAddress: form.receiverAddress,
      remark: form.remark
    })

    buyVisible.value = false
    successOrder.value = order
    successVisible.value = true
  } finally {
    submitting.value = false
  }
}

function goOrders() {
  const orderNo = successOrder.value?.orderNo
  successVisible.value = false
  router.push({ path: '/orders', query: orderNo ? { orderNo } : {} })
}

onMounted(load)
</script>

<style scoped>
.detail-page {
  padding-top: 28px;
}

.detail-wrap {
  min-height: 320px;
}

.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 56px;
  margin-top: 26px;
}

.detail-media {
  aspect-ratio: 1 / 1;
  border-radius: 24px;
  overflow: hidden;
  background: #eef0ea;
  border: 1px solid rgba(231, 226, 215, 0.85);
}

.detail-media :deep(.el-image),
.detail-media :deep(img) {
  width: 100%;
  height: 100%;
  display: block;
}

.detail-info h1 {
  margin: 12px 0 10px;
  font-size: clamp(28px, 3.4vw, 38px);
  line-height: 1.2;
}

.subtitle {
  margin: 0;
  color: var(--ink-soft);
  line-height: 1.7;
}

.price-row {
  display: flex;
  align-items: baseline;
  gap: 14px;
  margin: 26px 0 30px;
  padding: 18px 22px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 16px;
}

.price-row .price {
  font-size: 32px;
}

.price-row .original {
  color: var(--ink-soft);
  text-decoration: line-through;
  font-size: 14px;
}

.price-row .sales {
  margin-left: auto;
  color: var(--ink-soft);
  font-size: 12px;
}

.option-block {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.option-block > label {
  width: 42px;
  color: var(--ink-soft);
  font-size: 13px;
}

.stock-hint {
  color: var(--ink-soft);
  font-size: 12px;
}

.buy-row {
  display: flex;
  gap: 12px;
  margin-top: 30px;
}

.buy-row .el-button {
  min-width: 140px;
}

.service-row {
  display: flex;
  gap: 24px;
  margin-top: 26px;
  padding-top: 20px;
  border-top: 1px dashed var(--line);
  color: var(--ink-soft);
  font-size: 12px;
}

.desc-section {
  margin-top: 56px;
  padding: 30px 34px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius);
}

.desc-section h2 {
  margin: 0 0 14px;
  font-size: 20px;
}

.desc-section p {
  margin: 0;
  color: var(--ink-soft);
  line-height: 1.9;
}

.dialog-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 16px;
  background: var(--paper);
  border-radius: 12px;
  font-size: 13px;
}

.dialog-summary .price {
  font-size: 20px;
}

.success-box p {
  margin: 0 0 18px;
  color: var(--ink-soft);
  font-size: 13px;
}

.success-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 0;
  border-bottom: 1px dashed var(--line);
  font-size: 13px;
}

.success-row:last-child {
  border-bottom: 0;
}

.success-row .price {
  font-size: 22px;
}

@media (max-width: 860px) {
  .detail-grid {
    grid-template-columns: 1fr;
    gap: 32px;
  }
}
</style>
