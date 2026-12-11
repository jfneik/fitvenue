import {onBeforeUnmount, ref, watch} from 'vue'

/**
 * 数字滚动动画（金额/计数展示）：值变化时从旧值平滑滚动到新值
 */
export function useCountUp(source, {duration = 600} = {}) {
    const display = ref(Number(source.value) || 0)
    let raf = null

    /**
     * 用 requestAnimationFrame 以 easeOutCubic 缓动把展示值滚到 target；期间再次触发会取消上一帧
     */
    function animateTo(target) {
        if (raf) cancelAnimationFrame(raf)
        const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches
        const from = display.value
        const delta = target - from
        // 动效退化：差值极小或系统减少动效时直接落位
        if (Math.abs(delta) < 0.01 || reduced) {
            display.value = target
            return
        }
        const start = performance.now()
        const tick = (now) => {
            const p = Math.min((now - start) / duration, 1)
            const eased = 1 - Math.pow(1 - p, 3) // easeOutCubic
            display.value = from + delta * eased
            if (p < 1) raf = requestAnimationFrame(tick)
        }
        raf = requestAnimationFrame(tick)
    }

    watch(source, (v) => animateTo(Number(v) || 0), {immediate: true})
    onBeforeUnmount(() => raf && cancelAnimationFrame(raf))

    return display
}
