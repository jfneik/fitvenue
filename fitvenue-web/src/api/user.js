import request from '../utils/request'

/**
 * 用户模块接口
 */
// 发送验证码（模拟）body: {phone}
export const sendCode = (phone) =>
    request.post('/api/user/code', {phone})

// 注册 {username, password, nickname, phone, code}
export const register = (data) => request.post('/api/user/register', data)

// 登录 {username, password} → {token, ...用户摘要}
export const login = (data) => request.post('/api/user/login', data)

// 当前用户详情
export const getMe = () => request.get('/api/user/me')

// 修改昵称/头像/性别
export const updateMe = (data) => request.put('/api/user/me', data)

// 每日运动打卡
export const checkin = () => request.post('/api/user/checkin')

// 打卡日历 ?month=yyyy-MM → 当月打卡天数组 + 累计/连续
export const checkinCalendar = (month) => request.get('/api/user/checkin/calendar', {params: {month}})





