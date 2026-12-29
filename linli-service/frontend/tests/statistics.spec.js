import { test, expect } from '@playwright/test'
import { login, button } from './util.js'
test('管理员首页六项统计与无数据日期', async ({ page: p }) => {
  await login(p, 'admin')
  await expect(p.locator('.metrics .panel')).toHaveCount(6)
  await p.getByLabel('起始日期').fill('2001-01-01')
  await p.getByLabel('结束日期').fill('2001-01-02')
  await button(p, '查询统计').click()
  await expect(p.locator('.charts')).toContainText('办结率 —')
  await expect(p.locator('.metrics strong').first()).toHaveText('0')
  await p.getByText('核对居民登记').click()
  await expect(p.getByLabel('状态')).toHaveValue('PENDING')
})
