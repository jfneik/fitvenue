import {defineStore} from 'pinia'

const TOKEN_KEY = 'fitvenue_token'
const USER_KEY = 'fitvenue_user'

/**
 * 从 localStorage 恢复用户信息；JSON 被篡改/损坏时返回 null，保证 store 仍可初始化
 */
function loadUserInfo() {
    try {
        return JSON.parse(localStorage.getItem(USER_KEY)) || null
    } catch {
        return null
    }
}

/**
 * 登录态：token + 用户信息（含 role）
 * 登录响应 data = { token, ...用户信息 }，持久化到 localStorage
 */
export const useUserStore = defineStore('user', {
    state: () => ({
        token: localStorage.getItem(TOKEN_KEY) || '',
        userInfo: loadUserInfo()
    }),
    getters: {
        isLogin: (s) => !!s.token,
        isAdmin: (s) => s.userInfo?.role === 'ADMIN',
        displayName: (s) => s.userInfo?.nickname || s.userInfo?.username || '用户'
    },
    actions: {
        /**
         * 登录成功后写入登录态
         */
        setLogin(data) {
            const {token, ...info} = data || {}
            this.token = token || ''
            this.userInfo = info || null
            if (this.token) localStorage.setItem(TOKEN_KEY, this.token)
            else localStorage.removeItem(TOKEN_KEY)
            if (this.userInfo) localStorage.setItem(USER_KEY, JSON.stringify(this.userInfo))
            else localStorage.removeItem(USER_KEY)
        },
        /**
         * 局部更新用户信息（如修改资料后）
         */
        setUserInfo(partial) {
            this.userInfo = {...(this.userInfo || {}), ...(partial || {})}
            localStorage.setItem(USER_KEY, JSON.stringify(this.userInfo))
        },
        /** 退出登录，清除本地登录态 */
        logout() {
            this.token = ''
            this.userInfo = null
            localStorage.removeItem(TOKEN_KEY)
            localStorage.removeItem(USER_KEY)
        }
    }
})









