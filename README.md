# 智选商城（AI MALL）

基于 Spring Boot 3 + Vue 3 的商城演示项目，包含商品浏览、下单、支付、订单状态机、Redis 库存预扣与防超卖、超时关单、商品详情缓存等能力。

## 项目截图

| 首页 | 商品详情 |
|---|---|
| ![首页](docs/screenshots/home.jpg) | ![商品详情](docs/screenshots/detail.jpg) |

| 购物车 | 我的订单 |
|---|---|
| ![购物车](docs/screenshots/cart.jpg) | ![我的订单](docs/screenshots/orders.jpg) |

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.5、MyBatis-Plus 3.5 |
| 数据库 | MySQL 8.0 |
| 缓存 | Redis 5（商品详情缓存、库存预扣） |
| 前端 | Vue 3、Vite 5、Element Plus、Vue Router、Axios |
| 构建 | Maven、npm |

## 运行环境

本机已验证的环境：

| 软件 | 版本 | 安装位置 |
|---|---|---|
| JDK | 17.0.8 | - |
| Maven | 3.x | - |
| Node.js | 26.13.1（建议 18+） | `D:\App\nodejs` |
| MySQL | 8.0.46 | - |
| Redis | 5.0.14.1 | `D:\App\redis-5` |
| Git | 2.56.1 | `D:\App\Git` |

默认端口：

| 服务 | 端口 |
|---|---|
| 后端 | 8080 |
| 前端开发服务器 | 5173 |
| MySQL | 3306 |
| Redis | 6379 |

## 目录结构

```text
projects1/
├── pom.xml
├── sql/
│   ├── schema.sql          # 16 张建表语句
│   └── seed.sql            # 演示商品与库存数据
├── src/main/java/com/chenbang/mall/
│   ├── cache/              # Redis 库存预扣
│   ├── common/             # 统一返回、全局异常处理
│   ├── config/             # MyBatis-Plus 分页配置
│   ├── controller/         # 商品、订单、健康检查
│   ├── dto/                # 请求参数
│   ├── entity/             # 数据库实体
│   ├── enums/              # 订单状态机
│   ├── mapper/             # MyBatis-Plus Mapper 与库存原子 SQL
│   ├── service/            # 商品、分类、购物车、订单业务
│   ├── task/               # 超时关单定时任务
│   └── vo/                 # 返回结构
├── src/main/resources/application.yml
├── frontend/
│   ├── src/api/            # Axios 封装与接口
│   ├── src/views/          # 首页、商品详情、购物车、我的订单
│   ├── src/router/
│   ├── src/styles/
│   └── vite.config.js      # /api 代理到 8080
└── scripts/
    ├── loadtest.mjs        # 通用 HTTP 压测脚本
    └── rush-test.mjs       # 并发抢购防超卖测试
```

## 启动步骤

请严格按顺序启动：MySQL → Redis → 后端 → 前端。

### 1. 启动 MySQL 并导入数据

确保 MySQL 服务已启动，然后执行：

```powershell
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS mall DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p mall -e "source D:/App/JetBrains/IdeaProjects/projects1/sql/schema.sql"
mysql -u root -p mall -e "source D:/App/JetBrains/IdeaProjects/projects1/sql/seed.sql"
```

`seed.sql` 会写入 2 个分类、3 个商品、4 个 SKU，可重复执行。

### 2. 启动 Redis

Windows 服务方式：

```powershell
Get-Service Redis5 | Start-Service
D:\App\redis-5\redis-cli.exe ping
```

看到 `PONG` 即正常。也可以手动启动：

```powershell
cd D:\App\redis-5
.\redis-server.exe redis.windows.conf
```

### 3. 启动后端

方式一：IDEA 运行 `AiMallApplication`（项目已带运行配置）。

方式二：命令行：

```powershell
$env:MYSQL_PASSWORD='你的MySQL密码'
mvn clean package -DskipTests
java -jar target\ai-mall-0.0.1-SNAPSHOT.jar
```

数据库密码不在代码中保存明文，通过环境变量配置（IDEA 运行配置里已设置，命令行需手动设置）：

```powershell
$env:MYSQL_USERNAME='root'
$env:MYSQL_PASSWORD='你的密码'
$env:REDIS_HOST='127.0.0.1'
$env:REDIS_PORT='6379'
```

验证后端：

```powershell
curl.exe http://127.0.0.1:8080/api/health
```

预期返回 `"status":"UP"`。

### 4. 启动前端

```powershell
cd frontend
npm install
npm run dev
```

浏览器打开 `http://localhost:5173`。

开发服务器已配置代理，`/api` 请求会转发到 `http://127.0.0.1:8080`，不需要额外处理跨域。

前端生产构建：

```powershell
npm run build
```

产物在 `frontend/dist`。

## 功能说明

### 后端接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/health` | 健康检查 |
| GET | `/api/goods` | 商品列表，支持 keyword、categoryId、minPrice、maxPrice、sort、page、size |
| GET | `/api/goods/{id}` | 商品详情（Redis 缓存，含 SKU 库存） |
| GET | `/api/categories` | 启用中的分类列表 |
| GET | `/api/cart?userId=1` | 购物车列表 |
| POST | `/api/cart` | 加入购物车，返回 201 |
| PUT | `/api/cart/{id}` | 修改购物车商品数量 |
| DELETE | `/api/cart/{id}?userId=1` | 删除购物车商品 |
| DELETE | `/api/cart?userId=1` | 清空购物车 |
| POST | `/api/orders` | 创建订单，返回 201 |
| GET | `/api/orders?userId=1&status=&page=1&size=10` | 用户订单分页列表 |
| GET | `/api/orders/{orderNo}` | 订单详情 |
| POST | `/api/orders/{orderNo}/pay` | 支付（演示） |
| POST | `/api/orders/{orderNo}/cancel` | 取消待支付订单 |
| POST | `/api/orders/{orderNo}/ship` | 模拟商家发货 |
| POST | `/api/orders/{orderNo}/complete` | 确认收货 |

商品排序 `sort` 可选值：`sales`、`new`、`price_asc`、`price_desc`。

创建订单示例：

```json
{
  "userId": 1,
  "clientToken": "demo-20261202-001",
  "items": [{ "skuId": 1, "quantity": 1 }],
  "receiverName": "Chen",
  "receiverPhone": "13800000000",
  "receiverAddress": "Shanghai Pudong",
  "remark": "演示订单"
}
```

`clientToken` 是幂等令牌，重复提交相同值会返回同一笔订单。

### 订单状态机

```text
0 待支付 → 1 已支付 / 4 已取消
1 已支付 → 2 已发货 / 5 售后中
2 已发货 → 3 已完成 / 5 售后中
3 已完成 → 5 售后中
5 售后中 → 6 售后完成
```

每次状态流转都会写入 `t_order_status_log`，并使用带旧状态条件的更新防止并发重复流转。

### 库存与防超卖

- 下单：Redis Lua 原子预扣 + 数据库条件更新双重保障
- 支付：数据库同步扣减 `stock` 与 `locked_stock`
- 取消/超时关单：释放预扣库存，事务提交后回补 Redis
- 超过 30 分钟未支付自动关单，扫描命中 `idx_status_create` 索引

### 前端页面

| 路径 | 页面 |
|---|---|
| `/` | 首页：搜索、分类筛选、排序、价格筛选、商品列表、分页 |
| `/goods/:id` | 商品详情：SKU 选择、数量、加入购物车、立即购买 |
| `/cart` | 购物车：勾选商品、修改数量、删除、批量结算 |
| `/orders` | 我的订单：后端订单列表、订单号查询、支付/取消/发货/收货 |

演示用户固定为 `userId=1`，暂无登录体系；订单通过后端接口按用户查询。

## 测试脚本

### 接口压测

```powershell
node scripts/loadtest.mjs http://127.0.0.1:8080/api/goods/1 8000 100 1000
```

参数依次为：地址、总请求数、并发数、预热请求数。

### 并发抢购防超卖

先准备一个测试 SKU，然后运行：

```powershell
node scripts/rush-test.mjs http://127.0.0.1:8080/api/orders 9001 300 100
```

脚本会统计 201、409 和其他状态码。预期成功数严格等于测试 SKU 的库存数。测试结束后请自行清理测试订单和 SKU。

## 常见问题

| 现象 | 原因与处理 |
|---|---|
| 前端报 `http proxy error ... ECONNREFUSED 127.0.0.1:8080` | 后端尚未启动完成。先启动后端，等 `/api/health` 返回 200 后再打开前端 |
| 后端启动报数据库连接失败 | 检查 MySQL 是否启动、`mall` 库是否已创建、密码是否正确 |
| 接口报 Redis 连接失败 | 检查 Redis 服务是否启动，6379 端口是否被占用 |
| 8080 端口被占用 | `netstat -ano \| findstr :8080` 找到 PID 后结束进程，或修改 `server.port` |
| 商品图片不显示 | 演示图使用 picsum.photos，网络不可达时会显示文字占位图，不影响功能 |
| 下单后详情页库存短暂不变 | 商品详情缓存 TTL 为 5 分钟，库存展示存在延迟；下单扣减始终以数据库为准 |
| 后台日志中文乱码 | Windows 控制台编码问题，只影响日志显示，不影响接口与数据库 |

## 当前限制

- 未实现登录注册，用户固定为 `userId=1`
- 支付为本地模拟，未接入支付宝沙箱
- 商品详情缓存更新依赖 TTL，后台改商品后不会立即失效
- 前端全量引入 Element Plus，构建包体较大，后续可改为按需引入
- AI 导购、RAG、评论分析等模块尚未开始

## 后续计划

1. AI 模块一期：Spring AI + RAG 商品知识库 + Function Calling 智能导购
2. 评论情感分析与商品文案生成
3. 登录鉴权、支付宝沙箱、商品评价
4. 缓存失效策略与热点 key 重建
