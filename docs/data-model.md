# 数据模型

## 1. 总原则

| 约定 | 原因 |
| --- | --- |
| 金额一律 `Long`，单位**分** | 避免 `0.1 + 0.2` 类浮点误差；所有格式化/解析集中在 `Money` |
| 时间一律 `Long`，Unix 毫秒 | 与时区无关地存储，展示时再转 `LocalDate` |
| 枚举以字符串落库 | 便于用 SQLite 工具直接排查，且不随枚举声明顺序变化 |
| 列表型字段用 `\|` 分隔存 TEXT | 快递房关键词数量少（个位数），无需独立关联表 |
| 逻辑删除用 `archived` 标记 | 账户被历史账目引用，物理删除会破坏余额一致性 |

## 2. 记账相关表

### 2.1 `ledger` 账本

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `name` | TEXT | 种子值「日常账本」 |
| `currency_symbol` | TEXT | 默认 `¥`，设置页可改，同时会写回模型参与格式化 |

当前版本为单账本（`selectLedger` 取第一条），表结构预留多账本能力。

### 2.2 `account` 账户

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `name` | TEXT | 现金 / 支付宝 / 微信 / 银行卡 |
| `type` | TEXT | `CASH` / `ALIPAY` / `WECHAT` / `BANK` |
| `balance_cents` | INTEGER | 当前余额（分），**由账目驱动维护** |
| `icon_key` | TEXT | 图标键，映射到 `CouiIcons` |
| `sort_order` | INTEGER | 展示顺序 |
| `archived` | INTEGER | 1 表示隐藏但保留 |

余额维护规则（`LedgerRepository.applyBalanceDelta`）：

| 账目类型 | 源账户 | 目标账户 |
| --- | --- | --- |
| `EXPENSE` | `-amount` | — |
| `INCOME` | `+amount` | — |
| `TRANSFER` | `-amount` | `+amount` |

不变量：`balance = Σ(INCOME) - Σ(EXPENSE) + Σ(转入) - Σ(转出)`。编辑时先冲销旧值再记新值，删除时反向冲销，`clearEntries()` 时余额统一归零。

### 2.3 `category` 分类

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `parent_id` | INTEGER NULL | 预留多级分类（当前种子数据为一级） |
| `name` | TEXT | 餐饮 / 交通 / 购物 … |
| `kind` | TEXT | `EXPENSE` / `INCOME`，与账目类型对应 |
| `icon_key` | TEXT | 图标键 |
| `color_argb` | INTEGER | 分类色，用于环形图与图例 |
| `sort_order` | INTEGER | 记账面板中的排列顺序 |

### 2.4 `entry` 账目

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `kind` | TEXT | `EXPENSE` / `INCOME` / `TRANSFER` |
| `amount_cents` | INTEGER | 金额（分），恒为正数，方向由 `kind` 决定 |
| `account_id` | INTEGER | 源账户 |
| `target_account_id` | INTEGER NULL | 仅 `TRANSFER` 使用 |
| `category_id` | INTEGER NULL | 转账无分类 |
| `note` | TEXT | 备注，去除首尾空白 |
| `occurred_at` | INTEGER | 发生时间（毫秒），决定归属月份与分组 |
| `created_at` | INTEGER | 记录创建时间，用于审计 |

索引：`entry_occurred_index(occurred_at)`，支撑按月/按区间查询。

## 3. 取件码相关表

### 3.1 `station` 快递房 / 驿站

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `number` | INTEGER | 序号，1..20 显示为 ①..⑳，超出显示数字 |
| `name` | TEXT | 展示名，如「1号快递房」 |
| `keywords` | TEXT | `\|` 分隔的匹配关键词，如 `1号快递房\|1号房\|1号驿站\|1号柜` |
| `sort_order` | INTEGER | 分组顺序 |

关键词是短信归类的唯一依据：命中任一关键词即归入该快递房；全部未命中时用「N号快递房 / N号房 / N号驿站 / N号柜」再匹配一次序号。

### 3.2 `pickup` 包裹

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `station_id` | INTEGER | 所属快递房；解析不出时为 0（展示为「未归类」） |
| `code` | TEXT | 取件码，**同码唯一**（新增时按 code 去重） |
| `shelf` | TEXT | 货架号，参与自然升序排序 |
| `phone_tail` | TEXT | 手机尾号，便于代取时核对 |
| `note` | TEXT | 备注，短信解析时取原文前 38 字 |
| `source` | TEXT | `MANUAL` / `SMS` / `IMPORT` |
| `status` | TEXT | `PENDING` / `PICKED` |
| `received_at` | INTEGER | 到件时间（毫秒） |
| `picked_at` | INTEGER NULL | 取件时间，保留期清理依据 |
| `raw_sms` | TEXT | 原始短信全文，便于回溯识别错误 |

索引：`pickup_status_index(status)`，支撑「待取 / 已取」两个列表的切换。

## 4. 工时相关表

### 4.1 `work_shift` 班次

| 列 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PK | |
| `started_at` | INTEGER | 开工时间（毫秒），按它归入自然日，也决定列表里的时段显示 |
| `ended_at` | INTEGER NULL | 开工时间 + 时长；`NULL` 只出现在历史数据里（按 `now` 计算） |
| `break_minutes` | INTEGER | 休息扣除分钟数，默认 0；新记录一律为 0（时长即计薪时长） |
| `hourly_rate_cents` | INTEGER | **当时的**时薪（分），改默认时薪不影响历史 |
| `note` | TEXT | 备注（哪个店 / 哪条线） |

索引：`work_shift_started_index(started_at)`，月度查询靠它。

界面按「日期 + 开工时刻 + 时长」录入，由 `WorkShift.of(...)` 一次性算出 `started_at` 与 `ended_at`，
跨夜不需要特殊处理。收入仍不落库：
`paidMinutes = (end - start) / 60000 - break`，`pay = round(paidMinutes × hourlyRateCents / 60)`。

数据库版本从 1 升到 2，迁移脚本 `1.sqm` 只做 `CREATE TABLE work_shift` + 索引；
全新安装由 `Schema.create` 直接建表，两边结构保持一致。

## 5. 短信解析规则

`PickupSmsParser.parse(rawText, stations, options)` 全程本地正则匹配，返回 `List<ParsedPickup>`（一信多码时为多条）。
规则由 `ParseOptions` 决定，设置页可改，并带现场预览：

| 步骤 | 默认规则 | 开关 |
| --- | --- | --- |
| 取件码 | 命中关键词（取件码/取货码/提货码/取件号/取货号/领取码/开箱码/开柜码/取件密码/提货密码/取件口令）后跟 `[:：]|为|是`，再抓 `[A-Za-z0-9][A-Za-z0-9-]{2,15}` | 关键词清单可编辑 |
| 取件码（回退 1） | `\d{1,2}-\d{1,2}-\d{3,6}` | `fallbackCode` |
| 取件码（回退 2） | `[A-Za-z0-9]{1,3}-[A-Za-z0-9]{1,4}-[A-Za-z0-9]{2,6}` | `fallbackCode` |
| 货架 | `货架/货位/格口/箱门/柜门` 后的编号；缺失时取件码前两段（`8-3-1024` → `8-3`） | `detectShelf` |
| 快递柜柜号 | `N号柜` / `柜机号：N`，归一成「N号柜」，优先于货架 | `detectLocker` |
| 手机尾号 | `尾号\s*[:：]?\s*(\d{4})` | `detectPhoneTail` |
| 归类 | 依次匹配各 `station.keywords`；未命中则用 `序号+快递房/驿站/柜` 回退 | `autoStation` |
| 备注 | 压缩空白后截断到 `noteLength`（默认 40） | `noteLength` |
| 去重 | 同一条短信内相同取件码只保留一次 | 固定 |

## 5. 设置项存储

键值存 `SharedPreferences`，由 `SettingsRepository` 聚合为 `StateFlow<AppSettings>`。

| 键 | 类型 | 对应字段 |
| --- | --- | --- |
| `nav.position` | String | `NavPosition.TOP` / `BOTTOM` |
| `theme.mode` | String | `SYSTEM` / `LIGHT` / `DARK` |
| `theme.accent` | String | `blue` / `green` / `orange` / `red` / `purple` / `cyan` |
| `ledger.currency` | String | 货币符号 |
| `ledger.budget` | Long | 月度预算（分） |
| `pickup.retentionDays` | Int | 已取记录保留天数 |
| `update.mirrorId` | String | 镜像预设 id 或 `custom` |
| `update.mirrorCustom` | String | 自定义前缀 |
| `update.mirrorOverride` | String | 临时修正前缀（优先级最高） |
| `update.auto` | Boolean | 启动时自动检查更新 |
| `ui.haptics` | Boolean | 触感反馈 |
| `update.lastCheck` | Long | 上次检查时间 |
| `ui.startPage` | String | 启动页面 id（`ledger` / `pickup` / `work` / `settings`） |
| `work.hourlyRate` | Long | 默认时薪（分） |
| `backup.webdavUrl` | String | WebDAV 服务器地址 |
| `backup.webdavUser` | String | 用户名 |
| `backup.webdavPassword` | String | 密码（**不写进备份文件**） |
| `backup.webdavPath` | String | 云端文件路径，默认 `pocketbox/backup.json` |
| `pickup.parse.keywords` | String | 识别关键词，`\|` 分隔 |
| `pickup.parse.locker` | Boolean | 识别快递柜柜号 |
| `pickup.parse.shelf` | Boolean | 识别货架 / 格口 |
| `pickup.parse.tail` | Boolean | 识别手机尾号 |
| `pickup.parse.fallback` | Boolean | 无关键词时按形状兜底 |
| `pickup.parse.station` | Boolean | 自动归入快递房 |
| `pickup.parse.noteLength` | Int | 备注截断长度 |

镜像前缀优先级：`mirrorPrefixOverride` > 自定义前缀（当 `mirrorId == custom`）> 预设前缀。

## 6. 备份格式

`BackupExporter.export(...)` 输出 `schema = 1` 的结构化 JSON：

```json
{
  "schema": 1,
  "exportedAt": 1700000000000,
  "ledger": { "name": "日常账本", "currencySymbol": "¥" },
  "accounts": [ { "id": 1, "name": "现金", "type": "CASH", "balanceCents": 0 } ],
  "categories": [ { "id": 1, "name": "餐饮", "kind": "EXPENSE", "colorArgb": -1153091 } ],
  "entries": [ { "kind": "EXPENSE", "amountCents": 3550, "occurredAt": 1700000000000 } ],
  "stations": [ { "number": 1, "name": "1号快递房", "keywords": ["1号快递房"] } ],
  "pickups": [ { "code": "8-3-1024", "shelf": "A-12", "status": "PICKED" } ]
}
```

`schema` 字段用于后续做迁移；导入功能尚未实现，当前仅保证「导出可读、字段自解释」。
