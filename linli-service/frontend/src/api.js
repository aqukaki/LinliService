import axios from 'axios'
import { defineStore } from 'pinia'
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import 'element-plus/es/components/message/style/css'
export const home = { RESIDENT: '/r', STAFF: '/s', ADMIN: '/a' }
export const roles = { RESIDENT: '居民', STAFF: '社区工作人员', ADMIN: '系统管理员' }
export const success = (message) => ElMessage({ message, type: 'success', duration: 2000 })
export const warn = (message) => ElMessage({ message, type: 'error', duration: 3500 })
export const http = axios.create({ baseURL: '/api/v1', timeout: 15000 })
function randomKey() {
  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
}
const tabKey = (() => {
  const owner = randomKey()
  const name = (key) => 'linli.tab.' + key
  const claim = (key) => {
    try {
      const now = Date.now()
      const held = JSON.parse(localStorage.getItem(name(key)) || 'null')
      if (held && held.owner !== owner && now - held.at < 8000) return false
      localStorage.setItem(name(key), JSON.stringify({ owner, at: now }))
    } catch {}
    return true
  }
  let key = sessionStorage.getItem('linli.tab')
  if (!key || !/^[a-f0-9]{32}$/.test(key) || !claim(key)) {
    key = randomKey()
    sessionStorage.setItem('linli.tab', key)
    claim(key)
  }
  const beat = setInterval(() => {
    try {
      const held = JSON.parse(localStorage.getItem(name(key)) || 'null')
      if (held?.owner === owner) {
        localStorage.setItem(name(key), JSON.stringify({ owner, at: Date.now() }))
      }
    } catch {}
  }, 3000)
  window.addEventListener('pagehide', () => {
    clearInterval(beat)
    try {
      const held = JSON.parse(localStorage.getItem(name(key)) || 'null')
      if (held?.owner === owner) localStorage.removeItem(name(key))
    } catch {}
  })
  return key
})()
http.defaults.headers.common['X-Tab-Session'] = tabKey
let token
export async function send(path, body, method = body === undefined ? 'GET' : 'POST', key) {
  try {
    let headers = {}
    if (method !== 'GET') {
      if (!token) token = (await http.get('/auth/csrf')).data.data.token
      headers['X-CSRF-TOKEN'] = token
      if (key) headers['Idempotency-Key'] = key
    }
    const { data } = await http.request({ url: path, method, data: body, headers })
    if (['/auth/login', '/auth/logout', '/auth/reset','/me/password'].includes(path)) token = null
    return data.data
  } catch (e) {
    const { code, message, data } = e.response?.data || {}
    if (code === 'UNAUTHENTICATED') {
      token = null
      window.dispatchEvent(new Event('session-expired'))
    }
    if (code === 'CSRF_INVALID') token = null
    const err = new Error(message || '服务暂时无法连接，请稍后重试')
    err.field = Object.keys(data?.fieldErrors || {})[0]
    err.status = e.response?.status
    throw err
  }
}
export const useAuth = defineStore('auth', () => {
  const user = ref(null),
    ready = ref(false)
  async function init() {
    try {
      user.value = await send('/me')
    } catch (e) {
      if (e.status !== 401) warn(e.message)
    } finally {
      ready.value = true
    }
  }
  async function logout() {
    await send('/auth/logout', {})
    user.value = null
  }
  return { user, ready, init, logout }
})
const shanghaiDay = () =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date()).slice(0, 10)
export const timeText = (v) => (v ? String(v).slice(11, 16) : '')
export const monthDay = (v) => {
  if (!v) return '—'
  const match = /^\d{4}-(\d{2})-(\d{2})/.exec(String(v))
  return match ? `${Number(match[1])}月${Number(match[2])}日` : String(v)
}
export const dateText = (v) => {
  if (!v) return '—'
  const s = String(v),
    match = /^(\d{4})-(\d{2})-(\d{2})/.exec(s)
  if (!match) return s
  const [, y, m, d] = match,
    today = shanghaiDay(),
    diff =
      (Date.UTC(+y, +m - 1, +d) -
        Date.UTC(+today.slice(0, 4), +today.slice(5, 7) - 1, +today.slice(8, 10))) /
      86400000
  if (diff === 0) return '今天'
  if (diff === -1) return '昨天'
  if (diff === 1) return '明天'
  if (y === today.slice(0, 4)) return `${Number(m)}月${Number(d)}日`
  return `${Number(y)}年${Number(m)}月${Number(d)}日`
}
export const dateTime = (v) => {
  const day = dateText(v)
  if (day === '—') return day
  const time = timeText(v)
  return time ? `${day} ${time}` : day
}
export const stamp = (v) => v.slice(0, 16) + ':00+08:00'
export const qs = (obj) =>
  new URLSearchParams(Object.entries(obj).filter(([, v]) => v != null && v !== '')).toString()
