-- =====================================================
-- MyBatis-Plus 非法SQL拦截器测试与索引效果演示
-- =====================================================
-- MySQL 8.0+ 使用 EXPLAIN FORMAT=TRADITIONAL 输出传统表格格式
-- =====================================================

-- 一、IllegalSQLInnerInterceptor 作用说明
-- -----------------------------------------------------
-- 1. 拦截全表更新操作（没有WHERE条件的UPDATE）
-- 2. 拦截全表删除操作（没有WHERE条件的DELETE）
-- 3. 防止误操作导致数据丢失
-- 4. 提高SQL安全性

-- 二、创建测试表
-- -----------------------------------------------------

DROP TABLE IF EXISTS `sku_info_test`;

CREATE TABLE `sku_info_test` (
    `id` BIGINT(32) NOT NULL AUTO_INCREMENT COMMENT '商品id',
    `spu_id` BIGINT(20) NULL DEFAULT NULL COMMENT 'SPUID',
    `price` DOUBLE NULL DEFAULT NULL COMMENT '价格',
    `sku_name` VARCHAR(100) NULL DEFAULT NULL COMMENT 'sku名称',
    `sku_attribute` VARCHAR(200) NULL DEFAULT NULL COMMENT '商品规格描述',
    `num` INT(11) NULL DEFAULT NULL COMMENT '数量',
    `brand_id` BIGINT(20) NULL DEFAULT NULL COMMENT '品牌',
    `brand_name` VARCHAR(50) NULL DEFAULT NULL COMMENT '品牌名称',
    `category_id` BIGINT(20) NULL DEFAULT NULL COMMENT '分类id',
    `category_name` VARCHAR(50) NULL DEFAULT NULL COMMENT '分类名称',
    `sku_default_img` VARCHAR(255) NULL DEFAULT NULL COMMENT '商品图片',
    `images` VARCHAR(500) NULL DEFAULT NULL COMMENT '商品图片列表',
    `status` INT(1) NULL DEFAULT 0 COMMENT '商品状态',
    `create_time` DATETIME NULL DEFAULT NULL COMMENT '创建时间',
    `update_time` DATETIME NULL DEFAULT NULL COMMENT '更新时间',
    `deleted` INT(1) NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COMMENT = '商品测试表';

-- 三、插入测试数据
-- -----------------------------------------------------

INSERT INTO `sku_info_test` VALUES
(1, 1, 5999.00, 'iPhone 15 Pro Max 256GB', '颜色:原色钛金属;存储:256GB', 100, 1, 'Apple', 1, '手机', 'img1.jpg', 'img1.jpg,img2.jpg', 0, NOW(), NOW(), 0),
(2, 1, 6999.00, 'iPhone 15 Pro Max 512GB', '颜色:蓝色钛金属;存储:512GB', 80, 1, 'Apple', 1, '手机', 'img1.jpg', 'img1.jpg,img2.jpg', 0, NOW(), NOW(), 0),
(3, 2, 3999.00, '小米14 徕卡镜头', '颜色:白色;存储:256GB', 200, 2, '小米', 1, '手机', 'img1.jpg', 'img1.jpg,img2.jpg', 0, NOW(), NOW(), 0),
(4, 2, 4299.00, '小米14 Pro', '颜色:黑色;存储:256GB', 150, 2, '小米', 1, '手机', 'img1.jpg', 'img1.jpg,img2.jpg', 0, NOW(), NOW(), 0),
(5, 3, 2999.00, '华为Mate60', '颜色:雅丹黑;存储:512GB', 120, 3, '华为', 1, '手机', 'img1.jpg', 'img1.jpg,img2.jpg', 0, NOW(), NOW(), 0),
(6, 4, 299.00, '小米手环8', '颜色:黑色', 500, 2, '小米', 2, '智能穿戴', 'img1.jpg', 'img1.jpg', 0, NOW(), NOW(), 0),
(7, 5, 1299.00, 'Apple Watch SE', '颜色:银色', 80, 1, 'Apple', 2, '智能穿戴', 'img1.jpg', 'img1.jpg', 0, NOW(), NOW(), 0),
(8, 6, 599.00, 'AirPods 3代', '颜色:白色', 300, 1, 'Apple', 3, '耳机', 'img1.jpg', 'img1.jpg', 0, NOW(), NOW(), 0),
(9, 7, 1999.00, '小米降噪耳机4Pro', '颜色:黑色', 200, 2, '小米', 3, '耳机', 'img1.jpg', 'img1.jpg', 0, NOW(), NOW(), 0),
(10, 8, 4999.00, 'MacBook Air M2', '颜色:深空灰', 50, 1, 'Apple', 4, '电脑', 'img1.jpg', 'img1.jpg', 0, NOW(), NOW(), 0);

-- 四、创建索引
-- -----------------------------------------------------

CREATE INDEX idx_brand_name ON sku_info_test(brand_name);
CREATE INDEX idx_price ON sku_info_test(price);
CREATE INDEX idx_category_id ON sku_info_test(category_id);
CREATE INDEX idx_brand_category ON sku_info_test(brand_id, category_id);
CREATE INDEX idx_status ON sku_info_test(status);

-- 查看索引（表格格式）
SHOW INDEX FROM sku_info_test;

-- 五、索引效果测试 - 使用 FORMAT=TRADITIONAL 输出表格格式
-- -----------------------------------------------------

-- 5.1 主键查询（type=const，性能最优）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE id = 1;

-- 5.2 品牌索引查询（type=ref，使用非唯一索引）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE brand_name = 'Apple';

-- 5.3 价格范围查询（type=range，范围扫描）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE price BETWEEN 1000 AND 5000;

-- 5.4 无索引字段查询（type=ALL，全表扫描）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE sku_attribute = '颜色:黑色';

-- 5.5 创建索引后再测试
CREATE INDEX idx_sku_name ON sku_info_test(sku_name);
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE sku_name = 'iPhone 15 Pro Max 256GB';

-- 六、索引失效场景对比
-- -----------------------------------------------------

-- 6.1 索引列运算（失效）vs 正确写法（有效）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE price + 100 > 3000;
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE price > 2900;

-- 6.2 前缀模糊（失效）vs 后缀模糊（有效）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE sku_name LIKE '%Pro';
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE sku_name LIKE 'iPhone%';

-- 6.3 OR条件一边无索引
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE brand_name = 'Apple' OR sku_attribute = '颜色:黑色';

-- 七、联合索引测试
-- -----------------------------------------------------

-- 使用第一列（有效）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE brand_id = 1;

-- 使用两列（有效）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE brand_id = 1 AND category_id = 1;

-- 跳过第一列（失效，违反最左前缀）
EXPLAIN FORMAT=TRADITIONAL SELECT * FROM sku_info_test WHERE category_id = 1;

-- 八、使用 EXPLAIN ANALYZE 查看实际执行时间（MySQL 8.0.18+）
-- -----------------------------------------------------

EXPLAIN ANALYZE SELECT * FROM sku_info_test WHERE id = 1;
EXPLAIN ANALYZE SELECT * FROM sku_info_test WHERE brand_name = 'Apple';

-- 九、非法SQL拦截器测试
-- -----------------------------------------------------

-- 以下操作会被 MyBatis-Plus 的 IllegalSQLInnerInterceptor 拦截：
-- UPDATE sku_info_test SET status = 1;  -- 全表更新，报错！
-- DELETE FROM sku_info_test;            -- 全表删除，报错！

-- 正确写法：带WHERE条件
UPDATE sku_info_test SET status = 1 WHERE id = 1;
DELETE FROM sku_info_test WHERE id = 100;

-- 十、清理测试数据
-- -----------------------------------------------------

-- DROP TABLE IF EXISTS `sku_info_test`;
