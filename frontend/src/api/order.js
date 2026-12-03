import http from './http'

export const createOrder = (payload) => http.post('/orders', payload)

export const fetchOrders = (params) => http.get('/orders', { params })

export const getOrder = (orderNo) => http.get(`/orders/${orderNo}`)

export const payOrder = (orderNo) => http.post(`/orders/${orderNo}/pay`)

export const cancelOrder = (orderNo) => http.post(`/orders/${orderNo}/cancel`)

export const shipOrder = (orderNo) => http.post(`/orders/${orderNo}/ship`)

export const completeOrder = (orderNo) => http.post(`/orders/${orderNo}/complete`)
