import { test, expect } from "@playwright/test";
import { login } from "./util.js";

test("窄屏深色模式下可访问全部事项分类及报修弹窗", async ({ page }) => {
  await page.emulateMedia({ colorScheme: "dark", reducedMotion: "reduce" });
  await page.setViewportSize({ width: 375, height: 667 });
  await login(page, "resident");
  await page.locator(".quick a").first().click();
  const dialog = page.getByRole("dialog");
  await expect(dialog).toBeVisible();
  await expect(
    dialog.getByRole("button", { name: "提交", exact: true }),
  ).toBeInViewport();
  await page.keyboard.press("Escape");
  await expect(dialog).not.toBeVisible();
  for (const width of [320, 375]) {
    await page.setViewportSize({ width, height: 667 });
    const tabs = page.locator(".tabs a");
    await expect(tabs).toHaveCount(6);
    for (const tab of await tabs.all())
      await expect(tab).toBeInViewport({ ratio: 1 });
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(width);
  }
  await page.locator(".tabs a").first().focus();
  await page.keyboard.press("Tab");
  await expect(page.locator(".tabs a").nth(1)).toBeFocused();
  await expect(page.locator(".tabs a:focus-visible")).toHaveCSS(
    "outline-style",
    "solid",
  );
});

test("老年人模式放大文字，刷新及登录后保留设置，可恢复字号", async ({
  page,
}) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await page.goto("/login");
  const field = page.getByLabel("登录名");
  await field.fill("resident");
  const fontSize = (locator) =>
    locator.evaluate((el) => parseFloat(getComputedStyle(el).fontSize));
  const normal = await fontSize(field);
  await page.getByRole("button", { name: "老年人模式" }).click();
  await expect(field).toHaveValue("resident");
  expect(await fontSize(field)).toBeGreaterThan(normal * 1.25);
  await page.reload();
  expect(await fontSize(field)).toBeGreaterThan(normal * 1.25);
  await login(page, "resident");
  const heading = page.locator(".quick h3").first();
  const large = await fontSize(heading);
  for (const width of [320, 375, 1090, 1340]) {
    await page.setViewportSize({ width, height: 812 });
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBe(width);
  }
  await page.setViewportSize({ width: 375, height: 812 });
  await page.getByRole("button", { name: "恢复字号" }).click();
  expect(await fontSize(heading)).toBeLessThan(large);
  await page.reload();
  await expect(page.getByRole("button", { name: "老年人模式" })).toBeVisible();
});
