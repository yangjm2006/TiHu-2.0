# TiHu 2.0 后端

项目使用 Java 21、Spring Boot 4、MySQL 8 和 Redis。图书列表、详情和标签查询使用 Spring Data JPA，其他模块继续使用现有 Mapper，接口沿用 `{code, message, data}`。开发模式下，Web 工程通过 Vite 代理请求同源 `/api`。

## 初始化与启动

先在 MySQL 创建一个空库，并为项目账号授予该库的迁移及读写权限。使用本地或专门的开发数据库。若与 TiHu 1.0 共用 Redis 实例，使用不同的逻辑库。

| 环境变量 | 用途 | 默认值 |
| --- | --- | --- |
| `TIHU_DB_URL` | MySQL JDBC 地址 | `jdbc:mysql://127.0.0.1:3306/tihu` |
| `TIHU_DB_USER` | MySQL 用户 | `tihu` |
| `TIHU_DB_PASSWORD` | MySQL 密码 | 空 |
| `TIHU_REDIS_HOST`、`TIHU_REDIS_PORT` | Redis 地址 | `127.0.0.1:6379` |
| `TIHU_REDIS_DATABASE` | Redis 逻辑库 | `1` |
| `TIHU_REDIS_PASSWORD` | Redis 密码 | 空 |
| `TIHU_PORT` | HTTP 端口 | `22224` |
| `TIHU_ADMIN_INVITE_CODE` | 可选的管理员注册邀请码 | 空，邀请码注册关闭 |

在 `TiHu 2.0/backend` 运行：

```bash
./mvnw spring-boot:run
```

Windows 使用 `mvnw.cmd spring-boot:run`。Web 开发服务在 `TiHu 2.0/web` 使用 `npm ci` 和 `npm run dev`。若修改了后端端口，在启动 Vite 前设置 `TIHU_API_TARGET`。

如需在空库创建首个管理员，设置临时邀请码后向 `POST /api/users/register?inviteCode=…` 提交含用户名和密码的 JSON。账号创建完成后移除该环境变量并重启。复用已有库时，原有管理员角色随用户数据保留。

## 邮箱验证与找回密码

邮箱功能默认关闭。使用阿里云 DirectMail 等 SMTP 服务时，在受限的环境文件中设置以下变量：

| 环境变量 | 用途 |
| --- | --- |
| `TIHU_MAIL_ENABLED` | `true` 启用邮箱绑定、换绑和找回密码 |
| `TIHU_SMTP_HOST`、`TIHU_SMTP_PORT` | DirectMail 杭州 SMTP 为 `smtpdm.aliyun.com:465` |
| `TIHU_SMTP_USER`、`TIHU_SMTP_PASSWORD` | TiHu 的专用发信地址及该地址的 SMTP 密码 |
| `TIHU_OTP_SECRET` | 至少 32 字节的独立随机密钥，用于保护 Redis 中的验证码 |
| `TIHU_MAIL_DAILY_LIMIT` | 每 24 小时的发信尝试额度，默认 30 |

线上 SMTP 使用 TLS 并校验证书。仅在本机连接邮件捕获器时，可将 `TIHU_SMTP_SSL` 和 `TIHU_SMTP_AUTH` 设为 `false`。ECS 由 systemd 加载仅 root 可读的 `/etc/tihu/mail.env`。

登录后在账号设置验证邮箱。绑定与换绑都要求当前密码，账号没有验证过的旧邮箱不会用于找回。登录页用已验证邮箱申请验证码，重置完成后旧会话失效。验证码 10 分钟内有效，单次使用，连续 5 次错误后失效。申请和确认受 IP、发信地址及总额度限制。找回申请统一返回接收结果，发信在后台执行，以免公开接口泄露邮箱是否绑定。

## 从 1.0 升级

1. 备份旧数据库，把备份恢复到独立库。如果使用仓库自带的 TiHu 1.0 快照，可运行下面的恢复工具。它使用显式指定的本机数据库，先导入临时命名的表，成功后才发布到空库。快照里写死的旧库名不用于选择目标；已有的角色 ID 和时间戳会保留。
2. 在副本执行 `database/check-legacy.sql`。确认 14 张表齐全，`user.avatar` 和 `book.cover` 为 `LONGTEXT`，并检查关键关联的孤立行和重复项。审计脚本只查询，不修改表或数据。V1 的建表脚本可作为逐项比较依据。
3. 配置应用连接该副本。首次启动时仅对已确认与 V1 基线相符的副本设置 `TIHU_BASELINE_EXISTING_SCHEMA=true`。Flyway 记录基线版本 1 后顺序执行所有后续迁移。空库保持默认配置，由 Flyway 从 V1 开始执行。
4. 基线登记成功后取消该变量。检查 `flyway_schema_history`，抽查原有用户、图书、评分与书单 ID，同时验证过滤、分页和公开权限。

在 `TiHu 2.0/backend` 中，使用已配置的 MySQL 登录路径运行：

```bash
python3 database/restore-legacy.py --database tihu
```

默认会在本次检查专属的临时表上，按版本顺序执行 V1 之后的所有 SQL 迁移，核对 14 张原表的原始字段和既有收藏、私信的回填结果。遇到无法隔离执行的新 SQL 语法会中止检查。结束后移除本次检查创建的表。要实际恢复，预先创建空的开发库并给登录账号授权，然后运行同一命令，将库名改为目标库并追加 `--restore`。随后按上面的步骤登记 Flyway V1 基线。若审计发现孤立记录，先核查其来源再决定如何清理。

仓库自带的 1.0 快照含有 20 条找不到关联记录的数据，其中图书标签 10 条、评分 6 条、收藏 2 条、书评投票 2 条。这些记录在迁移前已经存在，升级工具会报告数量并保留原记录。

V5 给 `collection` 增加 `status`、`update_time`，给 `message` 增加 `read_at`。已有收藏默认记为想读，升级前的历史私信视为已读。

JPA 启动时校验其映射的表。已有记录的主键、评分和书单归属沿用原表，讨论区的外键约束位于新增的讨论表中。

## 新增 API

| 方法和路径 | 访问规则 |
| --- | --- |
| `GET /api/books/showcase` | 访客可查。返回至多 3 本上架图书的书名、作者与封面，优先展示有封面的图书 |
| `GET /api/book-lists/public` | 访客可查，分页参数为 `page`、`size` |
| `GET /api/book-lists/public/{id}` | 访客可查。私密或不存在的书单返回业务码 404 |
| `POST /api/book-lists` | 创建书单。可传 `initialBookId` 同时加入第一本书，两项在同一事务内完成 |
| `GET /api/book-lists/mine` | 登录后查询自己的书单，服务端分页 |
| `PUT /api/book-lists/{id}` | 书单所有者可更新 `title`、`description` |
| `PUT /api/comments/{id}` | 作者可更新 `content` |
| `GET /api/dashboard/admin/overview` | 管理员可查看总量、评分排行、上架图书标签分布、每日一级书评和 API 运行指标 |
| `GET /api/comments/book/{bookId}` | 登录后分页查看书评和回复，包含点赞数、点踩数及当前用户的 `myVote` |
| `POST /api/comments/{id}/like`、`POST /api/comments/{id}/dislike`、`DELETE /api/comments/{id}/like` | 设置点赞、设置点踩、撤回投票。重复提交同一状态不会改变计数 |
| `GET /api/readers/search?username=…`、`GET /api/readers/{id}` | 登录后按用户名查找读者，或查看读者资料、关注计数、最近书评和公开书单 |
| `GET /api/messages/conversation/{peer}?newestFirst=true` | 登录后分页读取本人参与的对话。Web 端从最新一页开始，旧客户端可沿用默认顺序 |
| `GET /api/books?keyword=…` | 关键词同时匹配书名和作者 |
| `POST /api/collections?bookId=…&status=WANT\|READING\|READ` | 收藏并设置阅读状态（想读、在读、读过），已收藏时只改状态。不带 `status` 时新收藏记为想读，已有收藏保持原状态 |
| `GET /api/collections?status=…`、`GET /api/collections/counts` | 按阅读状态分页查看收藏，统计各状态的图书数。`/collections/check` 额外返回 `status` |
| `PUT /api/book-lists/{id}/books/order` | 书单所有者提交 `{"bookIds": [...]}` 调整书单内顺序。只能包含书单内已有图书，未提交的条目（如已下架图书）排在最后 |
| `PUT /api/users/me` | 新增可选字段 `bio`（最多 500 字，空字符串清空）。头像 data URI 最长 40 万字符 |
| `GET /api/messages/unread-count`、`PUT /api/messages/conversation/{peer}/read` | 未读私信数；把对方发来的消息标为已读。会话列表每项新增 `unreadCount` |
| `GET /api/feed?page=…&size=…` | 登录后查看关注对象的动态：一级书评、公开书单和收藏状态变化，按时间倒序，每页最多 30 条 |

看板默认按数据库日期统计最近 14 天，包含当天。可同时传入 `startDate` 和 `endDate`（`YYYY-MM-DD`）筛选书评趋势和 API 指标，起止日均计入，最多 90 天。总量和图书评分排行反映当前数据。标签分布按关联的上架图书数排列，展示前 10 个标签。一本图书可计入多个标签。

API 错误率为失败请求数除以请求总数，失败包含 HTTP 状态码或业务码大于等于 400 的请求，以及异常退出的请求。同一次请求只记一次。登录次数只统计成功的登录请求。V3 只存每日计数，统计从部署 V3 后开始。

`myVote` 取值为 `1`（赞）、`-1`（踩）或 `0`（未投票）。旧版 `POST /api/comments/{id}/votes?target=1|-1|0` 保留原有的同向投票切换行为。

Web 端通过「发现」进入关注与粉丝、站内私信。登录后可在读者主页关注对方或发私信，也可在私信页按用户名打开会话。顶栏的夜间主题开关适用于访客和登录用户，选择保存在当前浏览器。

## 打包为单 JAR

从 `TiHu 2.0/backend` 运行：

```bash
(cd ../web && npm ci && npm run build)
./mvnw clean package
java -jar target/tihu-backend-2.0.0-SNAPSHOT.jar
```

Maven 会将 `web/dist` 纳入后端静态资源。启动后访问 `http://localhost:22224/`。运行仍需配置 MySQL 和 Redis。
