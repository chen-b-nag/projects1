-- =====================================================================
-- 演示数据（开发环境使用，可重复执行）
-- =====================================================================
USE mall;
SET NAMES utf8mb4;

INSERT IGNORE INTO t_category (id, parent_id, name, sort, status) VALUES
(1, 0, '数码配件', 1, 1),
(2, 0, '办公外设', 2, 1);

INSERT IGNORE INTO t_goods (id, category_id, goods_name, goods_title, goods_desc, cover_img, price, original_price, sales, status) VALUES
(1, 1, '轻量蓝牙耳机 Pro', '学生党高性价比蓝牙耳机，续航30小时',
 '半入耳设计，蓝牙5.3，单次续航8小时，配合充电仓可达30小时，支持双设备连接。',
 'https://picsum.photos/seed/earphone/400/400', 129.00, 199.00, 320, 1),
(2, 1, '快充充电宝 20000mAh', '22.5W 双向快充，自带双线',
 '20000mAh 大容量，支持 PD/QC 快充，可同时给三台设备充电，符合民航携带标准。',
 'https://picsum.photos/seed/powerbank/400/400', 99.00, 149.00, 510, 1),
(3, 2, '机械键盘 87键', '青轴热插拔，RGB 背光',
 '87 键紧凑布局，热插拔轴座，全键无冲，支持有线/蓝牙/2.4G 三模连接。',
 'https://picsum.photos/seed/keyboard/400/400', 199.00, 299.00, 180, 1);

INSERT IGNORE INTO t_goods_sku (id, goods_id, sku_spec, stock, locked_stock, version, price) VALUES
(1, 1, '白色', 100, 5, 0, 129.00),
(2, 1, '黑色', 80, 0, 0, 129.00),
(3, 2, '标准版', 200, 0, 0, 99.00),
(4, 3, '青轴', 60, 2, 0, 199.00);
