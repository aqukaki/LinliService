import { defineConfig } from '@playwright/test'
const mysql = process.env.E2E_DB_URL
// Browser tests create accounts and business records. Only accept disposable test databases.
if (mysql && !/^jdbc:mysql:\/\/[^/]+\/linli_e2e_[a-z0-9_]+(?:\?|$)/i.test(mysql)) {
  throw new Error('浏览器测试只允许使用独立的 linli_e2e_ 前缀数据库')
}
export default defineConfig({
  testDir: 'tests',
  workers: 1,
  retries: 0,
  timeout: 30000,
  use: { baseURL: 'http://127.0.0.1:5174', channel: process.env.BROWSER_CHANNEL || 'chrome', trace: 'off' },
  webServer: [
    {
      command: 'java -jar ../backend/target/linli-service-1.0.0.jar',
      env: {
        DEMO_DATA: 'true',
        DEMO_SAMPLES: 'false',
        PORT: '18081',
        DB_URL: mysql || 'jdbc:h2:mem:linliweb;MODE=MySQL;DATABASE_TO_LOWER=TRUE',
        DB_USER: mysql ? process.env.E2E_DB_USER : 'sa',
        DB_PASSWORD: mysql ? process.env.E2E_DB_PASSWORD : '',
      },
      url: 'http://127.0.0.1:18081/api/v1/auth/csrf',
      timeout: 60000,
    },
    {
      command: 'npm run dev -- --port 5174',
      env: { API_TARGET: 'http://127.0.0.1:18081' },
      url: 'http://127.0.0.1:5174',
    },
  ],
})
