import { expect } from '@playwright/test'
export const button = (p, name) => p.getByRole('button', { name, exact: true })
export async function login(p, name) {
  await p.goto('/login')
  await p.getByLabel('登录名').fill(name)
  await p.getByLabel('密码', { exact: true }).fill('Linli@2026')
  await button(p, '登录').click()
  await expect(p).toHaveURL(/\/[rsa]$/)
}
