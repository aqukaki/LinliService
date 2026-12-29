import { test, expect } from '@playwright/test'
import { login, button } from './util.js'
test('居民服务入口和待办工作台', async ({ page: p, browser }) => {
  await login(p, 'resident')
  await expect(p.locator('.quick a')).toHaveCount(6)
  await p.setViewportSize({ width: 375, height: 812 })
  await p.locator('.quick a').filter({ hasText: '社区公告' }).click()
  await expect(p).toHaveURL(/\/r\/notices$/)
  await p.getByRole('link', { name: '首页' }).click()
  await p.locator('.quick a').first().click()
  await expect(p.getByRole('dialog')).toBeVisible()
  await button(p, '关闭').click()
  const s = await browser.newPage()
  await login(s, 'staff')
  await expect(s.locator('.quick strong').first()).toHaveText(/\d+ 件/)
  await s.locator('.quick a').first().click()
  await expect(s.getByLabel('状态')).toHaveValue('PENDING')
  await s.close()
})
