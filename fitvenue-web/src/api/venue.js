import request from '../utils/request'

/** 场馆/时段/评价模块接口（venue-service），含管理端 */
// 分页浏览 ?current&size&city&keyword&sportType
export const venuePage = (params) => request.get('/api/venue/page', {params})

// 热门场馆榜（前 10）
export const venueHot = () => request.get('/api/venue/hot')

// 附近场馆 ?lng&lat&radiusKm（默认 5）
export const venueNearby = (params) => request.get('/api/venue/nearby', {params})

// 场馆详情
export const venueDetail = (id) => request.get(`/api/venue/${id}`)

// 场馆下场地列表
export const venueCourts = (id) => request.get(`/api/venue/${id}/courts`)

// 时段日历 ?date=yyyy-MM-dd
export const courtSlots = (courtId, date) => request.get(`/api/court/${courtId}/slots`, {params: {date}})

// 评价分页
export const reviewPage = (venueId, params) => request.get(`/api/review/venue/${venueId}`, {params})

// 发表评价 {venueId, orderNo, score, content}
export const addReview = (data) => request.post('/api/review', data)

/* ================= 管理端（ADMIN） ================= */
// 新增场馆
export const adminAddVenue = (data) => request.post('/api/admin/venue', data)

// 更新场馆
export const adminUpdateVenue = (id, data) => request.put(`/api/admin/venue/${id}`, data)

// 上下架 status: 0下架 1上架
export const adminVenueStatus = (id, status) => request.post(`/api/admin/venue/${id}/status/${status}`)

// 新增场地 {venueId, name, sportType}
export const adminAddCourt = (data) => request.post('/api/admin/court', data)

// 上传场馆图片（multipart）→ 返回 URL
export const adminUploadVenueImage = (venueId, formData) =>
    request.post(`/api/admin/venue/${venueId}/image`, formData, {
        headers: {'Content-Type': 'multipart/form-data'},
        timeout: 60000
    })