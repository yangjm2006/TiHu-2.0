# TiHu 2.0 Web 前端美化交接

更新于 2026 年 11 月 25 日 · 接手人 Claude

请在 `TiHu 2.0/web/` 内完成 TiHu 鹈鹕图书分享平台的界面改版。用户从首页找书，在图书广场搜索和筛选，进入详情看评分、写书评、收藏或加入书单。后台还承担图书管理、书评管理和数据展示。先打磨这条课程演示主线，再把公共样式应用到其他页面。`TiHu 1.0/` 是 JavaFX 旧版，`web技术/` 是课程资料和示例。

## 启动和预览

从仓库根目录运行。`package.json` 要求 Node.js `^22.12.0 || >=24`。

```bash
cd 'TiHu 2.0/web'
npm ci
npm run dev:demo
```

按终端给出的地址打开浏览器，默认是 `http://localhost:5173/#/`。演示模式无需数据库或后端。在登录页点「进入演示」即可成为普通读者。图书、书架、公开与个人书单、收藏、评分和书评均可预览。演示会话和写入的数据保存在当前标签页的 `sessionStorage`，用独立会话可以从默认数据重新开始。

- 快速演示路径：从首页搜索「三体」→ 图书广场 → 图书详情 →「登录后查看书评、评分和收藏」→「进入演示」→ 回到详情。点「加入书单」，先新建书单，再点「添加到此书单」，详情会列出《三体》。
- 想看其他状态：`/#/public-book-lists/1` 是内置公开书单「周末阅读」。在 `/#/catalog` 找「围城」可看缺失封面的占位样式。初次进入「我的书单」可看空状态。
- 管理员、关注与私信、真实账号注册和邮箱流程需要后端联调。按 [后端运行说明](../backend/README.md) 配置本地 MySQL、Redis 和测试账号，在 `TiHu 2.0/backend/` 执行 `./mvnw spring-boot:run`，另开终端在 `TiHu 2.0/web/` 执行 `npm run dev`。Vite 默认把 `/api` 代理到 `http://127.0.0.1:22224`，可在启动前设置 `TIHU_API_TARGET`。邮箱默认关闭，验证绑定和找回流程时使用配置了邮件服务的测试环境。

## 页面与代码入口

表中源码路径相对于 `TiHu 2.0/web/src/`。使用 Hash 路由，浏览器地址保留 `/#/` 前缀。全局入口为 `main.ts`，路由和角色守卫在 `router/index.ts`，公共页面外壳在 `App.vue`，顶部二级导航、头像、登录状态和主题开关在 `components/SiteHeader.vue`。

| 页面 | 浏览器路径 | 主要源码 |
| --- | --- | --- |
| 首页和团队 | `/#/`、`/#/team` | `views/Home.vue`、`views/Team.vue` |
| 图书广场 | `/#/catalog` | `views/BookCatalog.vue`、`components/BookCover.vue` |
| 图书详情、评分与书评 | `/#/books/:id` | `views/BookDetail.vue`、`components/BookCover.vue`、`components/BookDiscussion.vue` |
| 公开书单、登录后的书单及详情 | `/#/public-book-lists`、`/#/book-lists`，详情在对应路径后接 `/:id` | `views/BookLists.vue`、`views/BookListDetail.vue` |
| 登录、注册、找回密码和账号设置 | `/#/login`、`/#/register`、`/#/password-reset`、`/#/account` | `views/AccountForm.vue`、`views/PasswordReset.vue`、`views/Profile.vue`、`components/EmailCodeForm.vue` |
| 收藏、关注与粉丝、读者主页及私信 | `/#/favorites`、`/#/connections`、`/#/readers/:id`、`/#/readers/:id/connections`、`/#/messages`（可带读者 ID） | `views/Favorites.vue`、`views/Connections.vue`、`views/ReaderProfile.vue`、`views/Messages.vue`、`components/ReaderAvatar.vue`、`components/ReaderSearch.vue` |
| 管理员图书、书评、用户、看板 | `/#/admin/books`、`/#/admin/reviews`、`/#/admin/users`、`/#/admin/dashboard` | `views/AdminBooks.vue`、`views/AdminModeration.vue`（书评和用户共用）、`views/AdminDashboard.vue` |

当前前端用 Vue 3、TypeScript、Vue Router、Pinia、Axios 和 SCSS。`styles/index.scss` 集中定义主题变量、公共按钮和表单、状态提示、图书卡、书单及聊天等布局。页面模板主要使用原生 HTML 控件，`element-plus` 已列在依赖中。优先复用已有的 `BookCover`、`ReaderAvatar` 和 `PageControls`，按需调整模板和局部布局。主题由 `theme.ts` 设置 `<html data-theme>`，通过 `localStorage` 记住用户选择，未选择时跟随系统。

## 视觉方向与实施顺序

建议延续现有的暖纸底、深绿和琥珀色，用书封面、中文标题和留白建立阅读氛围。标题可保留宋体风格，正文优先使用系统中文字体。让真实书名、评分、标签和当前可用操作承担信息层级。全站共用一组颜色、间距、字级、边框、圆角和焦点规则，昼夜主题同步调整。

1. **公共框架与首页。** 整理品牌、二级导航、账号入口、主题开关和页脚。首页首屏保留搜索和可点击的书架，书封面作为主视觉。先在窄屏上确认「发现」和管理员的「管理」菜单仍能完整展开，再确定桌面布局。
2. **图书广场、详情与书评。** 把搜索、标签、排序和结果数量组织成容易扫读的筛选区。图书卡统一封面容器和文字层级，保留完整封面比例、缺图回退和长书名换行。详情突出封面、书名、作者和阅读操作，分组展示简介、评分分布和书评。明确回复层级、投票选中状态和编辑状态。
3. **书单与账号。** 区分公开书单、我的书单和从图书详情过来的选单状态。让公开或私密标记、所有者、册数及下一步操作清晰可见。登录、注册、找回密码和设置页共用表单样式，字段错误紧邻操作，保留提交中的反馈。
4. **后台与其余页面。** 管理界面用紧凑的筛选、结果列表、分页和操作区，明确区分新增、编辑与危险操作。看板保留日期、指标名、数量或单位以及空数据提示。将公共样式应用到收藏、团队、读者关系和私信，私信重点检查窄屏上的会话列表、消息正文和输入区。

## 功能约束

- 保留现有路由名、路径和参数。图书广场用 `keyword`、`tag`、`sort`、`page` 还原筛选，详情返回广场要带回这些条件。登录回跳使用 `next`，从图书详情加入书单使用 `book`，我的书单用 `scope=mine`。
- 保留 `stores/session.ts` 和 `services/` 的业务契约。会话继续经过 Pinia 和路由守卫，真实请求使用同源 `/api` 与现有 `Authorization` 头，兼容 `{code, message, data}`。图书和用户等历史 ID 可能超过 JavaScript 安全整数范围，沿用 `services/request.ts` 的解析和现有字符串 ID。
- 保留访客、登录读者、书单所有者、书评作者及管理员各自可见的操作。访客可浏览图书和公开书单，读者登录后才能看书评和参与互动，私密书单及管理入口沿用现有权限校验。保留进行中禁用、失败重试、删除确认和表单校验。替换交互组件时，将事件、键盘行为和 ARIA 状态一并迁移。
- 保留跳到正文、可见焦点、表单标签、菜单键盘操作和 `prefers-reduced-motion`。封面和头像兼容后端提供的 URL、已有的 data URI、空值和加载失败。演示封面在 `public/demo-covers/`，线上预览继续使用业务数据里的封面。
- 改动范围以 `web/src/` 的界面为主，新增静态素材放在 `web/public/`。后端、数据库和部署阶段由项目维护者处理。若需要额外数据才能实现某个设计，交付时列出对应页面、字段和原因。

## 验收与交付

- **浏览器。** 建议至少检查约 1440、768、390 px 的宽度和浅色、深色主题。窄屏没有整页横向滚动，菜单和按钮可触达，长书名、用户名和书评能正常换行。检查加载、无结果、请求失败、缺图、提交中、选中和禁用状态。通过键盘走一遍菜单、搜索和表单。
- **演示链路。** 检查首页搜索、图书筛选与返回、演示登录回跳、评分、收藏、书评，以及新建书单、加入图书、编辑和切换公开状态。至少覆盖一个无封面条目和一个空列表。
- **后端联调。** 在测试环境分别用访客、普通读者和管理员检查刷新恢复会话、私密书单越权、图书新增与编辑、后台书评和用户操作、看板日期筛选。邮箱已启用时检查绑定和找回密码。记录未实际跑通的场景。
- **构建。** 在 `TiHu 2.0/web/` 运行 `npm run typecheck` 和 `npm run build`。当前交付流程由 Maven 将 `web/dist` 纳入 Spring Boot 静态资源，浏览器仍通过同一个应用访问页面和 `/api`。需要验收单 JAR 时按后端 README 打包并验证首页和 `/#/books/<id>` 直达刷新。
- **交付记录。** 简要列出修改的页面、公共组件和样式，附上首页、图书广场、图书详情和书单的改版截图，至少包含一个移动端和一个深色界面。注明已跑过的流程及仍待联调的功能。

## 当前验证记录

交接前已对本地 `TiHu 2.0/web` 完成 TypeScript 类型检查和生产构建，并在演示模式中实际验证首页搜索《三体》、打开详情、演示登录回跳、创建私密书单和添加图书。真实后端、多角色权限、邮箱以及不同屏幕尺寸留作改版后的验收项。课程验收要求见 [Web 升级规划](TiHu-Web-Upgrade-Plan.md)。

工作区里的 `TiHu 2.0/` 尚未被当前 Git 版本跟踪。接手时请让 Claude 打开这份本地工作区。如果 Claude 使用独立克隆，交接时需要将当前 2.0 源码一并提供。
