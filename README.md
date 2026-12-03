[Uploading README.md…]()
# TianBot 假人插件

面向 **Folia / Lophine 26.3** 的 Minecraft 假人（Bot）插件。玩家可以在 GUI 里创建、召唤、控制假人，支持完整的动作、移动、视角、聊天与脚本能力，并带金币计费。

---

## 功能概览

- **全图形化操作**：所有管理功能都能在 GUI 内完成，每个子页面都有返回键
- **命名创建**：点击创建后在聊天栏输入名字，输入 `stop` 取消
- **金币计费**：创建收费 + 召唤预扣 + 每小时续费，余额不足无法召唤
- **完整动作系统**：攻击、使用/放置、丢弃、换手、跳跃、潜行、冲刺、骑乘
- **移动与视角**：前后左右移动、八方向转向、左转/右转/转身、看向玩家
- **聊天与脚本**：让假人说话、执行 JSON 脚本
- **Ghost 模式**：假人不会出现在 Tab 列表
- **死亡即下线**：假人被打死后自动下线，不会卡在死亡状态
- **数据持久化**：SQLite 保存假人属性，YAML 保存归属档案

---

## 运行环境

| 项目 | 要求 |
| --- | --- |
| 服务端 | Lophine 26.3（Folia 分支）或兼容的 Folia 26.3 |
| Java | 25 |
| 经济（可选） | Vault + CMI / EssentialsX，或直接安装 CMI |

> 没有经济插件时插件会自动降级为「免费模式」，假人功能不受影响。

---

## 安装

1. 将 `Tianbot-core-*.jar` 放入服务端 `plugins/` 目录
2. 启动服务器，生成 `plugins/Tianbot-core/config.yml` 与 `messages.yml`
3. 重启服务器使配置生效

首次启动会自动创建：

```
plugins/Tianbot-core/
├── config.yml        # 主配置
├── messages.yml      # 语言文件
├── bots.db           # 假人属性（SQLite）
└── owners.yml        # 假人归属档案
```

---

## 快速开始

1. 玩家执行 `/player` 打开管理面板
2. 点击「创建假人」，聊天栏会提示费用与输入方式
3. 输入名字（字母/数字/下划线，最长受名称前缀限制）
4. 创建成功后档案进入列表，状态为「未召唤」
5. 点击「召唤上线」并支付首小时费用，假人出现在你当前位置
6. 点击列表里的假人进入详情，可传送、打开背包、执行动作

---

## 命令

根命令：`/player`

### 玩家命令

| 命令 | 说明 |
| --- | --- |
| `/player` | 打开假人管理面板 |
| `/player economy` | 查看经济后端、余额与当前价格 |

### 管理命令

> 玩家只能操作自己的假人；拥有 `tianbot.admin` 的管理员可以操作全部假人。

| 命令 | 说明 |
| --- | --- |
| `/player botlist` | 列出在线假人 |
| `/player botlist ghost` / `visible` | 按显示模式筛选 |
| `/player spawn <名字>` | 直接创建并召唤假人（会计费） |
| `/player <假人> stop` | 停止所有动作 |
| `/player <假人> kill` | 下线并删除假人档案 |
| `/player <假人> tp` | 把假人传送到自己身边 |
| `/player <假人> chat <内容>` | 让假人说话 |
| `/player <假人> script <JSON>` | 执行动作脚本 |

### 动作命令

以下动作均支持 `once`（一次）、`continuous`（持续）、`interval <tick>`（按间隔循环）：

```
/player <假人> attack [once|continuous|interval <ticks>]
/player <假人> use [once|continuous|interval <ticks>]
/player <假人> jump [once|continuous|interval <ticks>]
/player <假人> drop [once|continuous|interval <ticks>]
/player <假人> dropStack [once|continuous|interval <ticks>]
/player <假人> swapHands [once|continuous|interval <ticks>]
```

状态类动作：

```
/player <假人> sneak | unsneak
/player <假人> sprint | unsprint
/player <假人> mount | mount anything | dismount
```

### 移动与视角

```
/player <假人> move [forward|backward|left|right]
/player <假人> look <north|south|east|west|up|down>
/player <假人> look at <x> <y> <z>
/player <假人> turn <left|right|back>
```

> 假人固定为 Ghost 模式，`ghostmode false` 不会让它出现在 Tab 列表。

---

## 权限

| 权限 | 说明 |
| --- | --- |
| `tianbot.admin` | 管理员：查看并管理所有玩家的假人 |
| 无权限 | 普通玩家：只能管理自己的假人（通过 GUI） |

`/player` 根命令对所有玩家开放，管理类子命令会在执行时校验归属。

---

## 金币计费

| 时机 | 金额 | 说明 |
| --- | --- | --- |
| 创建假人 | **100 金币** | 一次性，档案永久保留 |
| 召唤上线 | **预扣 6 金币** | 余额不足时**召唤失败** |
| 每满 1 小时 | **预扣 6 金币** | 覆盖下一小时 |
| 主动下线 | 不退 | 已扣费用不返还 |
| 余额不足续费 | 自动下线 | 并私聊通知主人 |

计费对象是**假人的主人**，不是操作者。

### 经济后端选择

插件按以下顺序自动检测：

1. **Vault**：适用于 CMI（需开启经济并安装 CMIInjector 或使用定制 Vault）、EssentialsX 等
2. **CMI 直连**：Vault 不可用时直接调用 CMI 账户接口
3. **无**：以上都不可用时进入免费模式

使用 CMI 时务必确认：

```yaml
# plugins/CMI/config.yml
Economy:
  Enabled: true
```

---

## 配置

```yaml
bot:
  name-prefix: "[假人]"
  # 自动保存间隔（秒）
  auto-save-interval-seconds: 300
  # 假人区块加载半径，越小越省内存与磁盘 IO
  # 纯挂机建议 3-4，需要频繁交互建议 6-8
  view-distance: 6
  # 自动补货检查间隔（tick）
  auto-refill-interval-ticks: 4
  # 同时在线假人上限，0 为不限制
  max-online-bots: 0
  # GUI 点击调试日志（排查问题时开启，稳定后可设为 false）
  gui-debug: true

economy:
  enabled: true
  # 创建假人的一次性费用
  create-cost: 100
  # 召唤时预扣、之后每小时续费的金额
  hourly-cost: 6
  # 计费检查间隔（秒）
  check-period-seconds: 60
```

旧版本 `config.yml` 在升级后会自动补齐缺失的配置项，无需手动修改。

---

## GUI 结构

| 页面 | 内容 |
| --- | --- |
| 假人列表 | 档案列表（离线也显示）、筛选（全部/在线/离线）、分页、刷新、创建、关闭 |
| 假人详情 | 召唤/下线、传送到我身边、打开背包、动作面板、移动与视角、让假人说话、执行脚本、停止动作、删除（二次确认）、返回 |
| 动作面板 | 持续攻击/使用/长按右键、攻击一次、使用一次、跳跃一次/持续、丢弃/丢弃整组、换主副手、潜行/取消、冲刺/取消、骑乘/任意/下骑、停止 |
| 移动与视角 | 前进/后退/左移/右移/停止移动、六方向朝向、左转 90°/右转 90°/转身 180°、看向我 |
| 背包 | 装备槽、副手、快捷栏选择、主背包编辑、停止动作、返回详情 |

---

## 性能

每个假人的开销约等于**一个挂机玩家**（每 tick 走完整的 `doTick`），主要成本在区块加载与实体 tick。

| 假人数 | 影响 |
| --- | --- |
| 1 - 20 | 几乎无感 |
| 20 - 50 | 注意内存占用，尽量分散在不同区域 |
| 50 以上 | 建议把 `view-distance` 降到 3-4，并设置 `max-online-bots` |

实测 5 个假人同时在线：TPS `20.0 / 20.0 / 19.84 / 19.92 / 19.92`。

优化点：

- 假人视距默认 6（169 区块），而非服务端默认 10（441 区块）
- 自动补货检查从每 tick 降至每 4 tick
- 存档带 0-30 秒随机错峰，避免多假人同时写盘
- 计费任务每 60 秒执行一次，仅遍历在线假人
- 假人 tick 运行在所属区域线程，不会阻塞全局

---

## 兼容性说明

- **CraftEngine**：假人死亡时不要触发原版死亡事件，插件在血量归零前直接让其下线，避免第三方死亡监听器报错
- **AuthMe**：假人上线会跳过登录/注册流程
- **LuckPerms**：假人触发 `PlayerJoinEvent` 前预加载权限用户
- **CMI**：经济开关需手动开启，否则 Vault 拿不到 Economy

---

## 从源码构建

需要 JDK 25 与服务端 jar（Lophine 26.3）及其 `libraries/` 依赖：

```bash
javac -encoding UTF-8 \
  -cp "server.jar;libraries/*" \
  -d classes $(find src -name "*.java")

jar --create --file Tianbot-core.jar -C classes . -C resources .
```

---

## 许可

请遵循原项目与依赖组件的许可协议。
