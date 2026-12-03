-- =====================================================================
-- 智能AI电商商城 数据库初始化脚本（修订版 v1.0）
-- 适用：MySQL 8.0.16+（CHECK 约束生效），字符集 utf8mb4_0900_ai_ci
-- 使用方式：
--   CREATE DATABASE IF NOT EXISTS mall DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
--   USE mall;
--   然后执行本脚本。
-- 修订要点：
--   1. 支付流水号唯一键，保证支付回调幂等
--   2. 评价按订单明细唯一，防止重复评价
--   3. 订单补物流字段、幂等令牌、运费/优惠/关闭时间
--   4. 购物车改为物理删除，避免逻辑删除与唯一键冲突
--   5. 新增订单状态流转日志表、售后单表
--   6. SKU 规格唯一 + 乐观锁 + 库存非负约束
--   7. RAG 新增知识切片表与向量化状态
--   8. AI 消息表增加 token 统计，AI 任务表增加重试字段
-- =====================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- 1. t_user 用户表
-- ----------------------------
DROP TABLE IF EXISTS t_user;
CREATE TABLE t_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    username VARCHAR(50) NOT NULL COMMENT '账号',
    password VARCHAR(100) NOT NULL COMMENT '加密密码',
    phone VARCHAR(20) COMMENT '手机号',
    avatar VARCHAR(255) COMMENT '头像地址',
    real_name VARCHAR(20) COMMENT '真实姓名',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0禁用 1正常',
    is_deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username),
    UNIQUE KEY uk_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户表';

-- ----------------------------
-- 2. t_category 商品分类表
-- ----------------------------
DROP TABLE IF EXISTS t_category;
CREATE TABLE t_category (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父分类id，0为一级分类',
    name VARCHAR(50) NOT NULL COMMENT '分类名称',
    sort INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '0禁用 1启用',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品分类';

-- ----------------------------
-- 3. t_goods 商品表
-- ----------------------------
DROP TABLE IF EXISTS t_goods;
CREATE TABLE t_goods (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_id BIGINT NOT NULL COMMENT '分类id',
    goods_name VARCHAR(200) NOT NULL COMMENT '商品名称',
    goods_title VARCHAR(255) COMMENT '商品短标题（AI可生成）',
    goods_desc TEXT COMMENT '商品详情',
    cover_img VARCHAR(255) COMMENT '主图',
    price DECIMAL(10,2) NOT NULL COMMENT '售价',
    original_price DECIMAL(10,2) COMMENT '原价',
    sales INT NOT NULL DEFAULT 0 COMMENT '销量',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '0下架 1上架',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_category_status (category_id, status, is_deleted),
    INDEX idx_status_sales (status, is_deleted, sales)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品主表';

-- ----------------------------
-- 4. t_goods_sku SKU库存表（超卖核心）
-- 唯一键保证同一商品规格不重复；stock为可售库存，locked_stock为下单预扣
-- ----------------------------
DROP TABLE IF EXISTS t_goods_sku;
CREATE TABLE t_goods_sku (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    goods_id BIGINT NOT NULL COMMENT '商品id',
    sku_spec VARCHAR(100) NOT NULL COMMENT '规格：颜色+尺寸',
    stock INT NOT NULL DEFAULT 0 COMMENT '可售库存',
    locked_stock INT NOT NULL DEFAULT 0 COMMENT '锁定库存（下单预扣）',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    price DECIMAL(10,2) NOT NULL COMMENT 'sku售价',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_goods_spec (goods_id, sku_spec),
    CONSTRAINT chk_stock CHECK (stock >= 0 AND locked_stock >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SKU库存表';

-- ----------------------------
-- 5. t_cart 购物车（物理删除，不做逻辑删除）
-- 逻辑删除会与 uk_user_goods_sku 冲突：删掉再加同一商品会报 Duplicate entry
-- ----------------------------
DROP TABLE IF EXISTS t_cart;
CREATE TABLE t_cart (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    goods_id BIGINT NOT NULL,
    sku_id BIGINT NOT NULL,
    quantity INT NOT NULL DEFAULT 1 COMMENT '购买数量',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_goods_sku (user_id, goods_id, sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='购物车（物理删除）';

-- ----------------------------
-- 6. t_order 订单主表【状态机核心】
-- 状态枚举：0待支付 1已支付 2已发货 3已完成 4已取消 5售后中 6售后完成
-- 金额关系：pay_amount = total_amount - discount_amount + freight
-- 幂等：uk_user_client 防止同一用户重复提交同一请求
-- 索引：idx_status_create 供超时关单定时任务扫描
-- ----------------------------
DROP TABLE IF EXISTS t_order;
CREATE TABLE t_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(32) NOT NULL COMMENT '订单编号，唯一',
    user_id BIGINT NOT NULL,
    client_token VARCHAR(64) COMMENT '下单幂等令牌（客户端生成）',
    total_amount DECIMAL(10,2) NOT NULL COMMENT '订单总金额',
    pay_amount DECIMAL(10,2) NOT NULL COMMENT '实付金额',
    freight DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '运费',
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '优惠金额',
    pay_type VARCHAR(20) COMMENT '支付方式：alipay沙箱等',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '订单状态，状态机流转',
    receiver_name VARCHAR(50) NOT NULL COMMENT '收件人',
    receiver_phone VARCHAR(20) NOT NULL,
    receiver_address VARCHAR(255) NOT NULL,
    pay_time DATETIME COMMENT '支付时间',
    delivery_time DATETIME COMMENT '发货时间',
    logistics_company VARCHAR(50) COMMENT '物流公司',
    logistics_no VARCHAR(64) COMMENT '物流单号',
    finish_time DATETIME COMMENT '完成时间',
    cancel_time DATETIME COMMENT '取消时间',
    close_time DATETIME COMMENT '关闭时间',
    remark VARCHAR(255) COMMENT '用户备注',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_order_no (order_no),
    UNIQUE KEY uk_user_client (user_id, client_token),
    INDEX idx_user_create (user_id, create_time),
    INDEX idx_status_create (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单主表';

-- ----------------------------
-- 7. t_order_item 订单明细（保存下单快照）
-- ----------------------------
DROP TABLE IF EXISTS t_order_item;
CREATE TABLE t_order_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_no VARCHAR(32) NOT NULL,
    goods_id BIGINT NOT NULL,
    sku_id BIGINT NOT NULL,
    goods_name VARCHAR(200) NOT NULL COMMENT '下单快照商品名',
    cover_img VARCHAR(255) COMMENT '下单快照商品图',
    sku_spec VARCHAR(100) COMMENT '下单快照规格',
    price DECIMAL(10,2) NOT NULL COMMENT '下单快照单价',
    quantity INT NOT NULL COMMENT '购买数量',
    item_amount DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '明细小计=单价*数量',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单明细';

-- ----------------------------
-- 8. t_payment_record 支付记录
-- uk_platform_trade_no 保证第三方回调幂等（NULL 不参与唯一冲突）
-- ----------------------------
DROP TABLE IF EXISTS t_payment_record;
CREATE TABLE t_payment_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_no VARCHAR(32) NOT NULL,
    pay_platform VARCHAR(20) COMMENT 'alipay沙箱 / wx',
    platform_trade_no VARCHAR(64) COMMENT '第三方支付流水号',
    pay_amount DECIMAL(10,2) NOT NULL,
    pay_status TINYINT NOT NULL DEFAULT 0 COMMENT '0待支付 1支付成功 2支付失败',
    pay_time DATETIME COMMENT '支付成功时间',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_platform_trade_no (platform_trade_no),
    INDEX idx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付流水';

-- ----------------------------
-- 9. t_comment 评价表（AI情感分析目标）
-- uk_order_item 保证同一订单明细只能评价一次
-- ----------------------------
DROP TABLE IF EXISTS t_comment;
CREATE TABLE t_comment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_item_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    goods_id BIGINT NOT NULL,
    content TEXT NOT NULL COMMENT '评价内容',
    star TINYINT NOT NULL COMMENT '评分1~5星',
    sentiment TINYINT COMMENT 'AI分析：1好评 0中评 -1差评',
    summary_tag VARCHAR(255) COMMENT 'AI提取标签：续航差、性价比高',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_order_item (order_item_id),
    INDEX idx_goods_create (goods_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商品评价';

-- ----------------------------
-- 10. t_order_status_log 订单状态流转日志
-- 每次状态变更写一条，支撑状态机审计与简历中的状态机亮点
-- ----------------------------
DROP TABLE IF EXISTS t_order_status_log;
CREATE TABLE t_order_status_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_no VARCHAR(32) NOT NULL,
    from_status TINYINT NOT NULL COMMENT '原状态',
    to_status TINYINT NOT NULL COMMENT '新状态',
    operator_type TINYINT NOT NULL DEFAULT 0 COMMENT '0用户 1商家 2系统',
    operator_id BIGINT COMMENT '操作人id',
    remark VARCHAR(255) COMMENT '流转原因',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_order (order_id),
    INDEX idx_order_create (order_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单状态流转日志';

-- ----------------------------
-- 11. t_after_sale 售后单
-- 订单状态5/6的支撑表，二期AI售后工单直接复用
-- status：0待审核 1通过 2驳回 3退款中 4完成
-- ----------------------------
DROP TABLE IF EXISTS t_after_sale;
CREATE TABLE t_after_sale (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    after_sale_no VARCHAR(32) NOT NULL COMMENT '售后单号',
    order_id BIGINT NOT NULL,
    order_item_id BIGINT COMMENT '可整单或单明细售后',
    user_id BIGINT NOT NULL,
    type TINYINT NOT NULL COMMENT '1仅退款 2退货退款',
    reason VARCHAR(255) COMMENT '售后原因',
    apply_amount DECIMAL(10,2) COMMENT '申请退款金额',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审核 1通过 2驳回 3退款中 4完成',
    ai_suggestion TEXT COMMENT 'AI预判结果JSON（二期）',
    audit_remark VARCHAR(255) COMMENT '审核备注',
    finish_time DATETIME,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_after_sale_no (after_sale_no),
    INDEX idx_order (order_id),
    INDEX idx_user (user_id),
    INDEX idx_status_create (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='售后单';

-- ===================== AI新增表 =====================

-- ----------------------------
-- 12. t_ai_chat_session AI对话会话
-- 会话元信息持久化，对话上下文放 Redis
-- ----------------------------
DROP TABLE IF EXISTS t_ai_chat_session;
CREATE TABLE t_ai_chat_session (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '用户id，游客为0',
    session_id VARCHAR(64) NOT NULL COMMENT '会话唯一标识，传给前端',
    title VARCHAR(100) COMMENT '对话标题，AI自动总结',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '会话状态',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_session_id (session_id),
    INDEX idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI导购会话';

-- ----------------------------
-- 13. t_ai_chat_message AI单条消息记录
-- role：system / user / assistant / tool
-- prompt_tokens/completion_tokens 用于 token 成本统计
-- ----------------------------
DROP TABLE IF EXISTS t_ai_chat_message;
CREATE TABLE t_ai_chat_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL,
    role VARCHAR(20) NOT NULL COMMENT 'system / user / assistant / tool',
    content TEXT NOT NULL COMMENT '消息内容',
    use_tool TINYINT NOT NULL DEFAULT 0 COMMENT '是否调用了工具（Function Calling）',
    tool_name VARCHAR(50) COMMENT '调用的工具名称，如searchProduct',
    prompt_tokens INT NOT NULL DEFAULT 0 COMMENT '输入token数',
    completion_tokens INT NOT NULL DEFAULT 0 COMMENT '输出token数',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_session_id (session_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI对话消息';

-- ----------------------------
-- 14. t_ai_knowledge RAG知识库原文表
-- 原文落库，切片后向量写入 Redis Stack，切片映射见 t_ai_knowledge_chunk
-- ----------------------------
DROP TABLE IF EXISTS t_ai_knowledge;
CREATE TABLE t_ai_knowledge (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL COMMENT '知识标题',
    content MEDIUMTEXT NOT NULL COMMENT '原文',
    type VARCHAR(30) NOT NULL COMMENT 'knowledge平台规则 / goods商品资料',
    goods_id BIGINT COMMENT '如果是商品资料，绑定商品id',
    vector_status TINYINT NOT NULL DEFAULT 0 COMMENT '0未向量化 1成功 2失败',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_goods (goods_id),
    INDEX idx_type (type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='RAG知识库原文';

-- ----------------------------
-- 15. t_ai_knowledge_chunk RAG知识切片
-- 记录原文切片与向量键的映射，检索命中后可回溯来源，支持增量重向量化
-- ----------------------------
DROP TABLE IF EXISTS t_ai_knowledge_chunk;
CREATE TABLE t_ai_knowledge_chunk (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    knowledge_id BIGINT NOT NULL COMMENT '所属知识id',
    chunk_index INT NOT NULL COMMENT '切片序号，从0开始',
    content TEXT NOT NULL COMMENT '切片文本',
    vector_key VARCHAR(128) COMMENT 'Redis Stack 中的向量键',
    is_deleted TINYINT NOT NULL DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_knowledge_chunk (knowledge_id, chunk_index),
    INDEX idx_knowledge (knowledge_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='RAG知识切片';

-- ----------------------------
-- 16. t_ai_task AI异步任务表
-- 用于批量评论摘要、批量生成商品文案等耗时任务
-- status：0待执行 1执行中 2成功 3失败
-- ----------------------------
DROP TABLE IF EXISTS t_ai_task;
CREATE TABLE t_ai_task (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_no VARCHAR(64) NOT NULL COMMENT '任务编号',
    task_type VARCHAR(30) NOT NULL COMMENT 'comment_analyse / goods_copy',
    ref_id BIGINT COMMENT '关联商品id',
    task_param TEXT COMMENT '任务入参JSON',
    task_result MEDIUMTEXT COMMENT '返回结果JSON',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1执行中 2成功 3失败',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '重试次数',
    error_msg VARCHAR(500) COMMENT '失败原因',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    finish_time DATETIME,
    UNIQUE KEY uk_task_no (task_no),
    INDEX idx_status_create (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI异步任务';

SET FOREIGN_KEY_CHECKS = 1;
