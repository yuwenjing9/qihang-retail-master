import { onMounted, onUnmounted } from 'vue'
import { hardwareAPI, isElectron } from '@/api/hardware'

/**
 * 扫码枪监听（Electron 主进程捕获 + 浏览器键盘模拟兜底）。
 * 桌面端由主进程 before-input-event 捕获，不依赖焦点；
 * 浏览器端在页面非输入框焦点时用「按键间隔 < 60ms + Enter 结束」识别扫码枪连续输入。
 */
export function useBarcodeScanner(onScan: (code: string) => void) {
  let stopDesktop: (() => void) | null = null
  let buffer = ''
  let lastTime = 0
  let timer: ReturnType<typeof setTimeout> | null = null

  const reset = () => {
    buffer = ''
    lastTime = 0
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  const onKeyDown = (e: KeyboardEvent) => {
    const target = e.target as HTMLElement | null
    if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return
    if (e.ctrlKey || e.altKey || e.metaKey) return

    if (e.key === 'Enter') {
      if (buffer.length >= 6) {
        const code = buffer
        reset()
        onScan(code)
      } else {
        reset()
      }
      return
    }
    if (e.key.length !== 1) return

    const now = Date.now()
    if (lastTime && now - lastTime > 60) buffer = ''
    buffer += e.key
    lastTime = now
    if (timer) clearTimeout(timer)
    timer = setTimeout(reset, 120)
  }

  const start = () => {
    if (isElectron()) {
      stopDesktop = hardwareAPI.onBarcode(onScan)
    } else {
      window.addEventListener('keydown', onKeyDown)
    }
  }

  const stop = () => {
    stopDesktop?.()
    stopDesktop = null
    window.removeEventListener('keydown', onKeyDown)
    reset()
  }

  onMounted(start)
  onUnmounted(stop)

  return { stop }
}
