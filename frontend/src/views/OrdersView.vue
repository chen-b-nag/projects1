<template>
  <div class="container orders-page">
    <div class="page-head">
      <div>
        <span class="eyebrow">MY ORDERS</span>
        <h1>我的订单</h1>
        <p>订单数据来自后端接口，也可以手动输入订单号查询。</p>
      </div>
      <div class="lookup">
        <el-input v-model="manualNo" placeholder="输入订单号" clearable @keyup.enter="lookup" />
        <el-button type="primary" @click="lookup">查询</el-button>
      </div>
    </div>

    <div v-loading="loading">
      <el-empty v-if="!loading && orders.length === 0" description="还没有订单，去首页挑一件吧">
        <el-button type="primary" @click="router.push('/')">去逛逛</el-button>
      </el-empty>

      <article v-for="order in orders" :key="order.orderNo" class="order-card">
        <header>
          <div class="order-head-main">
            <span class="order-no">{{ order.orderNo }}</span>
            <span class="order-time">{{ formatTime(order.createTime) }}</span>
          </div>
          <el-tag :type="statusMeta[order.status]?.type || 'info'" effect="light">
            {{ order.statusDesc }}
          </el-tag>
        </header>

        <div class="order-items">
          <div v-for="item in order.items" :key="`${item.skuId}-${item.goodsId}`" class="order-item">
            <div class="thumb">
              <el-image :src="item.coverImg" fit="cover">
                <template #error>
                  <div class="img-fallback small">{{ item.goodsName?.slice(0, 1) }}</div>
                </template>
              </el-image>
            </div>
            <div class="item-main">
              <strong>{{ item.goodsName }}</strong>
              <span>{{ item.skuSpec }} × {{ item.quantity }}</span>
            </div>
            <span class="item-price">¥{{ money(item.itemAmount) }}</span>
          </div>
        </div>

        <footer>
          <div class="order-total">
            实付 <strong>¥{{ money(order.payAmount) }}</strong>
          </div>
          <div class="order-actions">
            <el-button v-if="order.status === 0" type="primary" @click="handleAction(order, 'pay')">支付</el-button>
            <el-button v-if="order.status === 0" @click="handleAction(order, 'cancel')">取消</el-button>
            <el-button v-if="order.status === 1" type="primary" @click="handleAction(order, 'ship')">模拟发货</el-button>
            <el-button v-if="order.status === 2" type="primary" @click="handleAction(order, 'complete')">确认收货</el-button>
          </div>
        </footer>
      </article>
    </div>

    <div v-if="total > pageSize" class="pager">
      <el-pagination
        v-model:current-page="page"
        background
        layout="prev, pager, next"
        :total="total"
        :page-size="pageSize"
        @current-change="loadOrders"
      />
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelOrder, completeOrder, fetchOrders, getOrder, payOrder, shipOrder } from '../api/order'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const orders = ref([])
const manualNo = ref('')
const page = ref(1)
const pageSize = 20
const total = ref(0)

const statusMeta = {
  0: { type: 'warning' },
  1: { type: 'primary' },
  2: { type: 'info' },
  3: { type: 'success' },
  4: { type: 'info' },
  5: { type: 'warning' },
  6: { type: 'success' }
}

const actionLabels = {
  pay: '支付',
  cancel: '取消',
  ship: '发货',
  complete: '确认收货'
}

const actionHandlers = {
  pay: payOrder,
  cancel: cancelOrder,
  ship: shipOrder,
  complete: completeOrder
}

const money = (value) => Number(value ?? 0).toFixed(2)

function formatTime(value) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN')
}

async function loadOrders() {
  loading.value = true
  try {
    const data = await fetchOrders({ userId: 1, page: page.value, size: pageSize })
    let list = data.records ?? []
    total.value = Number(data.total ?? 0)

    if (route.query.orderNo) {
      const queryNo = String(route.query.orderNo)
      if (!list.some((order) => order.orderNo === queryNo)) {
        try {
          list = [await getOrder(queryNo), ...list]
        } catch {
          // 订单不存在时忽略，列表仍正常展示
        }
      }
    }
    orders.value = list
  } finally {
    loading.value = false
  }
}

async function lookup() {
  const orderNo = manualNo.value.trim()
  if (!orderNo) return
  try {
    const order = await getOrder(orderNo)
    orders.value = [order, ...orders.value.filter((item) => item.orderNo !== orderNo)]
    manualNo.value = ''
    ElMessage.success('订单已加载')
  } catch {
    // 错误提示由请求拦截器统一处理
  }
}

async function handleAction(order, action) {
  try {
    await ElMessageBox.confirm(
      `确认${actionLabels[action]}订单 ${order.orderNo}？`,
      '操作确认',
      { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  try {
    await actionHandlers[action](order.orderNo)
    ElMessage.success(`${actionLabels[action]}成功`)
    await loadOrders()
  } catch {
    // 错误提示由请求拦截器统一处理
  }
}

onMounted(loadOrders)
</script>

<style scoped>
.orders-page {
  padding-top: 40px;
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

.lookup {
  display: flex;
  gap: 10px;
  width: 340px;
  max-width: 100%;
}

.order-card {
  background: #fff;
  border: 1px solid rgba(231, 226, 215, 0.9);
  border-radius: var(--radius);
  padding: 22px 24px;
  margin-bottom: 18px;
  box-shadow: 0 8px 24px rgba(20, 35, 30, 0.04);
}

.order-card header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding-bottom: 16px;
  border-bottom: 1px dashed var(--line);
}

.order-head-main {
  display: flex;
  align-items: baseline;
  gap: 14px;
  flex-wrap: wrap;
}

.order-no {
  font-weight: 700;
  letter-spacing: 0.3px;
}

.order-time {
  color: var(--ink-soft);
  font-size: 12px;
}

.order-items {
  display: grid;
  gap: 14px;
  padding: 18px 0;
}

.order-item {
  display: flex;
  align-items: center;
  gap: 14px;
}

.thumb {
  width: 64px;
  height: 64px;
  border-radius: 12px;
  overflow: hidden;
  flex-shrink: 0;
  background: #eef0ea;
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
  gap: 4px;
  min-width: 0;
}

.item-main strong {
  font-size: 14px;
}

.item-main span {
  color: var(--ink-soft);
  font-size: 12px;
}

.item-price {
  margin-left: auto;
  font-weight: 700;
}

.order-card footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding-top: 16px;
  border-top: 1px dashed var(--line);
}

.order-total {
  color: var(--ink-soft);
  font-size: 13px;
}

.order-total strong {
  margin-left: 6px;
  color: #c2410c;
  font-size: 20px;
}

.order-actions {
  display: flex;
  gap: 10px;
}

.pager {
  display: flex;
  justify-content: center;
  margin-top: 28px;
}

@media (max-width: 720px) {
  .order-card footer {
    flex-direction: column;
    align-items: flex-start;
  }

  .lookup {
    width: 100%;
  }
}
</style>
