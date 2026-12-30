import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import App from './App.vue'
import './style.css'
import { useAuth, home } from './api'
const router = createRouter({
  history: createWebHistory(),
  routes: [{ path: '/:pathMatch(.*)*', component: App }],
})
const app = createApp(App).use(createPinia())
router.beforeEach(async (to) => {
  const a = useAuth()
  if (!a.ready) await a.init()
  const p = to.path
  if (!a.user) return ['/login', '/register','/forgot'].includes(p) ? true : '/login'
  if (a.user.mustChangePassword) return p === '/password' ? true : '/password'
  if (['/profile','/messages'].includes(p)) return true
  if (p === '/chat' && ['STAFF','RESIDENT'].includes(a.user.role)) return true
  const root = home[a.user.role]
  const allowed = {
    RESIDENT:
      /^\/r(?:\/(?:lost|help|facilities)|\/notices|\/neighbors(?:\/(?:activities|items))?|\/mine(?:\/(?:repairs|feedback|visits|enrollments|mine|intents))?)?$/,
    STAFF: /^\/s(?:\/(?:lost|help|facilities)|\/tasks(?:\/(?:repairs|feedback|visits))?|\/notices|\/activities|\/items)?$/,
    ADMIN: /^\/a(?:\/facilities|\/users(?:\/roles)?|\/catalog(?:\/(?:houses|dictionary))?|\/events)?$/,
  }
  if (!allowed[a.user.role].test(p)) return root
})
window.addEventListener('session-expired', () => {
  const auth = useAuth()
  if (auth.ready && auth.user) {
    auth.user = null
    router.replace('/login')
  }
})
app.use(router)
router.isReady().then(() => app.mount('#app'))
