import request from '../utils/request'

/** 拼场模块接口（order-service） */
// 拼场大厅（招募中、未满员、未过期）
export const groupOngoing = () => request.get('/api/group/ongoing')

// 拼场详情（成员昵称脱敏）
export const groupDetail = (groupNo) => request.get(`/api/group/${groupNo}`)