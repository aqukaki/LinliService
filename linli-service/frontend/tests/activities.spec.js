import { test, expect } from '@playwright/test'
import { login, button } from './util.js'
test('发布活动、报名、核对名单、取消报名', async ({ page: s, browser }) => {
  await login(s, 'staff')
  await s.goto('/s/activities')
  await button(s, '新建活动').click()
  for (const [name, val] of Object.entries({
    title: '周末读书会',
    description: '轮流阅读',
    location: '广场',
    capacity: '5',
    startAt: '2034-03-12T10:00',
    endAt: '2034-03-12T12:00',
    deadline: '2034-03-11T18:00',
  }))
    await s.locator('[name=' + name + ']').fill(val)
  await button(s, '提交').click()
  await button(s, '发布活动').click()
  await button(s, '确认').click()
  await expect(s.locator('.detail')).toContainText('报名中')
  const r = await browser.newPage()
  await login(r, 'neighbor')
  await r.goto('/r/neighbors')
  await r.locator('.line').filter({ hasText: '周末读书会' }).getByText('查看详情').click()
  await button(r, '报名参加').click()
  await button(r, '确认').click()
  await expect(r.locator('.detail')).toContainText('剩余 4')
  await button(s, '报名名单').click()
  await expect(s.locator('.related')).toContainText('吴青')
  await button(r, '取消报名').click()
  await button(r, '确认').click()
  await expect(r.locator('.detail')).toContainText('剩余 5')
  await r.close()
})
