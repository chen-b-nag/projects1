<template>
  <div class="container cart-page">
    <div class="page-head">
      <div>
        <span class="eyebrow">SHOPPING CART</span>
        <h1>购物车</h1>
        <p>勾选商品后统一结算，实际库存以下单时为准。</p>
      </div>
      <el-button text @click="router.push('/')">继续购物</el-button>
    </div>

    <div v-loading="loading">
      <el-empty v-if="!loading && items.length === 0" description="购物车还是空的">
        <el-button type="primary" @click="router.push('/')">去逛逛</el-button>
      </el-empty>

      <template v-else-if="items.length">
        <el-checkbox-group v-model="selectedIds" class="cart-list">
          <article v-for="item in items" :key="item.id" class="cart-row">
            <el-checkbox :value="item.id" />

            <div class="thumb" @click="router.push(`/goods/${item.goodsId}`)">
              <el-image :src="item.coverImg" fit="cover">
                <template #error>
                  <div class="img-fallback small">{{ item.goodsName?.slice(0, 1) }}</div>
                </template>
              </el-image>
            </div>

            <div class="item-main">
              <strong @click="router.push(`/goods/${item.goodsId}`)">{{ item.goodsName }}</strong>
              <span>{{ item.skuSpec }}</span>
              <span class="stock">可售 {{ item.availableStock }} 件</span>
            </div>

            <span class="unit-price">¥{{ money(item.price) }}</span>

            <el-input-number
              v-model="item.quantity"
              :min="1"
              :max="Math.max(1, item.availableStock)"
              size="small"
              @change="(value) => handleQuantityChange(item, value)"
            />

            <span class="subtotal">¥{{ money(item.subtotal) }}</span>

            <el-button text type="danger" @click="handleRemove(item)">删除</el-button>
          </article>
        </el-checkbox-group>

        <div class="cart-footer">
          <el-checkbox v-model="allSelected">全选</el-checkbox>
          <span class="selected-count">已选 {{ selectedIds.length }} 件</span>
          <div class="checkout">
            <span>合计</span>
            <strong>¥{{ money(selectedTotal) }}</strong>
            <el-button
              type="primary"
              size="large"
              :disabled="selectedIds.length === 0"
              @click="openCheckout"
            >
              去结算
            </el-button>
          </div>
        </div>
      </template>
    </div>

    <el-dialog v-model="checkoutVisible" title="确认收货信息" width="460px">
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
        <span>共 {{ selectedItems.length }} 件商品</span>
        <strong class="price">¥{{ money(selectedTotal) }}</strong>
      </div>

      <template #footer>
        <el-button @click="checkoutVisible = false">取消</el-button>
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
        <el-button @click="successVisible = false">继续购物</el-button>
        <el-button type="primary" @click="goOrders">查看订单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchCart, removeCart, updateCart } from '../api/cart'
import { createOrder } from '../api/order'

const USER_ID = 1
const router = useRouter()

const loading = ref(false)
const items = ref([])
const selectedIds = ref([])
const initialized = ref(false)

const checkoutVisible = ref(false)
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

const selectedItems = computed(() => items.value.filter((item) => selectedIds.value.includes(item.id)))
const selectedTotal = computed(() =>
  selectedItems.value.reduce((sum, item) => sum + Number(item.subtotal ?? 0), 0)
)
const allSelected = computed({
  get: () => items.value.length > 0 && selectedIds.value.length === items.value.length,
  set: (value) => {
    selectedIds.value = value ? items.value.map((item) => item.id) : []
  }
})

const money = (value) => Number(value ?? 0).toFixed(2)

async function load() {
  loading.value = true
  try {
    items.value = await fetchCart(USER_ID)
    const validIds = new Set(items.value.map((item) => item.id))
    selectedIds.value = selectedIds.value.filter((id) => validIds.has(id))
    if (!initialized.value && items.value.length > 0) {
      selectedIds.value = items.value.map((item) => item.id)
      initialized.value = true
    }
  } finally {
    loading.value = false
  }
}

async function handleQuantityChange(item, value) {
  if (!value) {
    await load()
    return
  }
  try {
    await updateCart(item.id, { userId: USER_ID, quantity: value })
    await load()
  } catch {
    await load()
  }
}

async function handleRemove(item) {
  try {
    await ElMessageBox.confirm(`确认从购物车删除「${item.goodsName}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }

  try {
    await removeCart(item.id, USER_ID)
    ElMessage.success('已删除')
    await load()
  } catch {
    // 错误提示由请求拦截器统一处理
  }
}

function openCheckout() {
  if (selectedItems.value.length === 0) return
  checkoutVisible.value = true
}

async function submitOrder() {
  if (!formRef.value || selectedItems.value.length === 0) return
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
      userId: USER_ID,
      clientToken,
      items: selectedItems.value.map((item) => ({ skuId: item.skuId, quantity: item.quantity })),
      receiverName: form.receiverName,
      receiverPhone: form.receiverPhone,
      receiverAddress: form.receiverAddress,
      remark: form.remark
    })

    const purchasedIds = selectedItems.value.map((item) => item.id)
    checkoutVisible.value = false
    successOrder.value = order
    successVisible.value = true

    await Promise.allSettled(purchasedIds.map((id) => removeCart(id, USER_ID)))
    selectedIds.value = []
    await load()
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
.cart-page {
  padding-top: 40px;
  padding-bottom: 80px;
}

.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 24px;
  margin-bottom: 28px;
  flex-wrap: wrap;
}

.page-head h1 {
  margin: 8px 0 6px;
  font-size: 34px;
}

.page-head p {
  margin: 0;
  color: var(--ink-soft);
  font-size: 13px;
}

.cart-list {
  display: grid;
  gap: 14px;
}

.cart-row {
  display: flex;
  align-items: center;
  gap: 18px;
  background: #fff;
  border: 1px solid rgba(231, 226, 215, 0.9);
  border-radius: 16px;
  padding: 16px 20px;
  box-shadow: 0 8px 24px rgba(20, 35, 30, 0.04);
}

.thumb {
  width: 84px;
  height: 84px;
  border-radius: 12px;
  overflow: hidden;
  flex-shrink: 0;
  background: #eef0ea;
  cursor: pointer;
}

.thumb :deep(.el-image),
.thumb :deep(img) {
  width: 100%;
  height: 100%;
  display: block;
}

.item-main {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
  flex: 1;
}

.item-main strong {
  font-size: 14px;
  cursor: pointer;
}

.item-main strong:hover {
  color: #1f6f5c;
}

.item-main span {
  color: var(--ink-soft);
  font-size: 12px;
}

.item-main .stock {
  color: #2b8a71;
}

.unit-price {
  width: 90px;
  text-align: right;
  color: var(--ink-soft);
  font-size: 13px;
}

.subtotal {
  width: 100px;
  text-align: right;
  font-weight: 700;
  color: #c2410c;
}

.cart-footer {
  position: sticky;
  bottom: 16px;
  display: flex;
  align-items: center;
  gap: 18px;
  margin-top: 22px;
  padding: 16px 24px;
  background: rgba(255, 255, 255, 0.96);
  border: 1px solid rgba(231, 226, 215, 0.9);
  border-radius: 16px;
  box-shadow: 0 12px 32px rgba(20, 35, 30, 0.08);
  backdrop-filter: blur(8px);
}

.selected-count {
  color: var(--ink-soft);
  font-size: 13px;
}

.checkout {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 14px;
}

.checkout > span {
  color: var(--ink-soft);
  font-size: 13px;
}

.checkout strong {
  color: #c2410c;
  font-size: 24px;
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
  .unit-price {
    display: none;
  }

  .cart-row {
    flex-wrap: wrap;
  }

  .cart-footer {
    flex-wrap: wrap;
  }

  .checkout {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
