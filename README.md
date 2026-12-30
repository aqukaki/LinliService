# 邻里通 · 社区邻里事务服务管理系统

居民可以查看公告、提交报修和建议、预约访客、报名活动、分享闲置物品。还可以发布失物招领、申请邻里互助、预约公共设施，在消息中心跟进结果。社区工作人员负责审核和办理，系统管理员维护账号、楼栋和房屋信息，查看业务统计。

![邻里通居民首页](linli-service/docs/screenshots/resident.png)

## 在 Windows 上体验

1. 安装 JDK 21 和 Node.js 24。首次启动需要联网下载依赖。
2. 双击根目录的 `一键启动邻里通.cmd`，等待浏览器打开[登录页](http://127.0.0.1:5173/login)。
3. 使用[演示账号](linli-service/README.md#在-windows-上运行)登录。可以先用居民账号提交报修，再切换到工作人员账号办理。

演示环境使用本地 H2 数据库，请勿录入真实个人信息。结束演示时，在仓库根目录打开 PowerShell，运行 `.\linli-service\Stop-Demo.ps1`。停止服务会保留演示数据。

新版保留原有业务和入口。图片、催办、签到、设施管理与 E 盘虚拟环境使用说明见[扩展功能与验证](linli-service/docs/09-扩展功能与验证.md)。

## 项目导航

- [后端](linli-service/backend)使用 Spring Boot、MyBatis-Plus 和 Spring JDBC，支持 H2 和 MySQL 8。
- [前端](linli-service/frontend)使用 Vue 3 和 Vite，包含 Playwright 浏览器测试。
- [项目说明](linli-service/README.md)汇总角色权限、业务流程、接口、数据库设计和验收方案。
- [运行与测试记录](linli-service/docs/08-运行与测试记录.md)介绍 MySQL 配置、独立启动方式和测试命令。
