import http from './http'

const USER_ID = 1

export const fetchCart = (userId = USER_ID) => http.get('/cart', { params: { userId } })

export const addCart = (payload) => http.post('/cart', payload)

export const updateCart = (id, payload) => http.put(`/cart/${id}`, payload)

export const removeCart = (id, userId = USER_ID) =>
  http.delete(`/cart/${id}`, { params: { userId } })

export const clearCart = (userId = USER_ID) => http.delete('/cart', { params: { userId } })
