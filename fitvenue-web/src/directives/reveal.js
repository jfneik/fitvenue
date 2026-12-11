/**
 * v-reveal：进入视口时渐显（IntersectionObserver，一次性触发）
 * 用法：<div v-reveal> 或 <div v-reveal="150">（transition-delay 毫秒，用于列表交错入场）
 */
const observer =
    typeof IntersectionObserver !== 'undefined'
        ? new IntersectionObserver(
            (entries) => {
                for (const entry of entries) {
                    if (entry.isIntersecting) {
                        entry.target.classList.add('reveal-show')
                        observer.unobserve(entry.target)
                    }
                }
            },
            { threshold: 0.08 }
        )
        : null

export default {
    mounted(el, binding) {
        // 无 IO 环境 / 用户偏好减少动效：直接显示
        const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches
        if (!observer || reduced) return
        el.classList.add('reveal-init')
        if (binding.value) {
            el.style.setProperty('--reveal-delay', `${binding.value}ms`)
        }
        observer.observe(el)
    },
    unmounted(el) {
        observer && observer.unobserve(el)
    }
}