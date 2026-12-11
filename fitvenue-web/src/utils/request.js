import axios from 'axios'
import {ElMessage} from 'element-plus'
import {useUserStore} from '../stores/user'
import router from '../router'

/**
 * axios 统一封装
 * - 请求拦截器：自动携带 Authorization: Bearer {token}
 * - 响应拦截器：code===0 时直接 resolve(data)；否则 ElMessage 报错并 reject
 * - HTTP 401：清除登录态并跳转 /login
 */
const service = axios.create({
    baseURL: '',
    timeout: 15000
})

service.interceptors.request.use((config) => {
    const userStore = useUserStore()
    if (userStore.token) {
        config.headers.Authorization = `Bearer ${userStore.token}`
    }
    return config
})

service.interceptors.response.use(
    (response) => {
        const res = response.data
        // 统一响应 {code, msg, data}；非标准结构（如文件流）原样返回
        if (res === null || typeof res !== 'object' || !('code' in res)) {
            return res
        }
        if (res.code === 0) {
            return res.data
        }
        ElMessage.error(res.msg || '操作失败，请稍后重试')
        return Promise.reject(new Error(res.msg || '业务错误'))
    },
    (error) => {
        const status = error.response?.status
        if(status === 401){
            const userStore = useUserStore()
            userStore.logout()
            ElMessage.error('登录已过期，请重新登录')
            const current = router.currentRoute.value
            if (current.path !== '/login') {
                router.push({ path: '/login', query: { redirect: current.fullPath } })
            }
        } else {
            const msg = error.response?.data?.msg || error.message || '网络异常，请稍后重试'
            ElMessage.error(msg)
        }
        return Promise.reject(error)
    }
)

export default service















