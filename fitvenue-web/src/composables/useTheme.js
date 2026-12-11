import { ref, watchEffect } from 'vue'

const KEY = 'fv-theme'

/**
 * 初始主题：优先取用户上次的手动选择，否则跟随系统 prefers-color-scheme
 */
function initial() {
    const saved = localStorage.getItem(KEY)
    if (saved === 'light' || saved === 'dark') return saved
    return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches
        ? 'dark'
        : 'light'
}

const theme = ref(initial())

watchEffect(() => {
    // Element Plus 暗色模式：html.dark（官方 dark/css-vars.css 已在 main.js 引入）
    document.documentElement.classList.toggle('dark', theme.value === 'dark')
    localStorage.setItem(KEY, theme.value)
})

/**
 * 主题切换：light/dark 持久化，跟随系统初始化
 */
export function useTheme() {
    function toggle() {
        theme.value = theme.value === 'dark' ? 'light' : 'dark'
    }
    return { theme, toggle }
}
