import http from './http'

export const fetchGoods = (params) => http.get('/goods', { params })

export const fetchGoodsDetail = (id) => http.get(`/goods/${id}`)
