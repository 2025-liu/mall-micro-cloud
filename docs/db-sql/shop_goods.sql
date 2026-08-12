/*
 Navicat Premium Data Transfer

 Source Server         : Linux
 Source Server Type    : MySQL
 Source Server Version : 90700
 Source Host           : 192.168.150.101:3306
 Source Schema         : shop_goods

 Target Server Type    : MySQL
 Target Server Version : 90700
 File Encoding         : 65001

 Date: 04/06/2026 16:35:51
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for brand
-- ----------------------------
DROP TABLE IF EXISTS `brand`;
CREATE TABLE `brand`  (
  `id` int(0) NOT NULL AUTO_INCREMENT COMMENT '品牌id',
  `name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '品牌名称',
  `logo` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '品牌logo',
  `image` varchar(256) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '品牌图片地址',
  `initial` varchar(1) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '品牌的首字母',
  `sort` int(0) NULL DEFAULT NULL COMMENT '排序',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '品牌表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of brand
-- ----------------------------
INSERT INTO `brand` VALUES (1, '小米', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20200607/5565f5a2N0b8169ae.jpg', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20221108/xiaomi_banner_01.png', 'M', 500);
INSERT INTO `brand` VALUES (2, 'Apple', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20200607/57201b47N7bf15715.jpg', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20221108/sanxing_banner_01.png', 'S', 100);
INSERT INTO `brand` VALUES (3, '华为', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20200607/5abf6f26N31658aa2.jpg', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20221108/huawei_banner_01.png', 'H', 100);
INSERT INTO `brand` VALUES (4, '格力', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20180607/timg (3).jpg', NULL, 'G', 30);
INSERT INTO `brand` VALUES (5, '方太', 'http://macro-oss.oss-cn-shenzhen.aliyuncs.com/mall/images/20180607/timg (4).jpg', NULL, 'F', 20);
INSERT INTO `brand` VALUES (6, 'eeee', NULL, NULL, NULL, NULL);

-- ----------------------------
-- Table structure for category
-- ----------------------------
DROP TABLE IF EXISTS `category`;
CREATE TABLE `category`  (
  `id` int(0) NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  `name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '分类名称',
  `parent_id` int(0) NULL DEFAULT NULL COMMENT '上级ID',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `parent_id`(`parent_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 110 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品类目' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of category
-- ----------------------------
INSERT INTO `category` VALUES (2, '手机', NULL);
INSERT INTO `category` VALUES (3, '家用电器', NULL);
INSERT INTO `category` VALUES (13, '手机通讯', 2);
INSERT INTO `category` VALUES (16, '大家电', 3);
INSERT INTO `category` VALUES (61, '手机', 13);
INSERT INTO `category` VALUES (86, '平板电视', 16);
INSERT INTO `category` VALUES (87, '秒杀', NULL);
INSERT INTO `category` VALUES (88, '优惠卷', NULL);
INSERT INTO `category` VALUES (89, 'PLUS会员', NULL);
INSERT INTO `category` VALUES (90, '品牌闪购', NULL);
INSERT INTO `category` VALUES (91, '拍卖', NULL);
INSERT INTO `category` VALUES (92, '手机配件', 2);
INSERT INTO `category` VALUES (93, '智能设备', 2);
INSERT INTO `category` VALUES (94, '空调', 3);
INSERT INTO `category` VALUES (95, '洗衣机', 3);
INSERT INTO `category` VALUES (96, '冰箱', 3);
INSERT INTO `category` VALUES (97, '游戏手机', 13);
INSERT INTO `category` VALUES (98, '拍照手机', 13);
INSERT INTO `category` VALUES (99, '全面屏手机', 13);
INSERT INTO `category` VALUES (100, '对讲机', 13);
INSERT INTO `category` VALUES (101, '以旧换新手机', 13);
INSERT INTO `category` VALUES (102, '维修AI手机', 13);
INSERT INTO `category` VALUES (103, '卫星通话手机', 13);
INSERT INTO `category` VALUES (104, '高端旗舰手机', 13);
INSERT INTO `category` VALUES (105, '合约机', 13);
INSERT INTO `category` VALUES (106, '游戏电视', 16);
INSERT INTO `category` VALUES (107, '游戏电视', 16);
INSERT INTO `category` VALUES (108, '艺术电视', 16);
INSERT INTO `category` VALUES (109, 'K歌电视', 16);
INSERT INTO `category` VALUES (110, '会议电视', 16);

-- ----------------------------
-- Table structure for category_brand
-- ----------------------------
DROP TABLE IF EXISTS `category_brand`;
CREATE TABLE `category_brand`  (
  `category_id` int(0) NOT NULL COMMENT '分类ID',
  `brand_id` int(0) NOT NULL COMMENT '品牌ID',
  PRIMARY KEY (`brand_id`, `category_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb3 COLLATE = utf8mb3_general_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of category_brand
-- ----------------------------
INSERT INTO `category_brand` VALUES (61, 1);
INSERT INTO `category_brand` VALUES (86, 1);
INSERT INTO `category_brand` VALUES (97, 1);
INSERT INTO `category_brand` VALUES (98, 1);
INSERT INTO `category_brand` VALUES (99, 1);
INSERT INTO `category_brand` VALUES (100, 1);
INSERT INTO `category_brand` VALUES (101, 1);
INSERT INTO `category_brand` VALUES (102, 1);
INSERT INTO `category_brand` VALUES (103, 1);
INSERT INTO `category_brand` VALUES (104, 1);
INSERT INTO `category_brand` VALUES (105, 1);
INSERT INTO `category_brand` VALUES (106, 1);
INSERT INTO `category_brand` VALUES (107, 1);
INSERT INTO `category_brand` VALUES (108, 1);
INSERT INTO `category_brand` VALUES (109, 1);
INSERT INTO `category_brand` VALUES (110, 1);
INSERT INTO `category_brand` VALUES (61, 2);
INSERT INTO `category_brand` VALUES (86, 2);
INSERT INTO `category_brand` VALUES (97, 2);
INSERT INTO `category_brand` VALUES (98, 2);
INSERT INTO `category_brand` VALUES (99, 2);
INSERT INTO `category_brand` VALUES (100, 2);
INSERT INTO `category_brand` VALUES (101, 2);
INSERT INTO `category_brand` VALUES (102, 2);
INSERT INTO `category_brand` VALUES (103, 2);
INSERT INTO `category_brand` VALUES (104, 2);
INSERT INTO `category_brand` VALUES (105, 2);
INSERT INTO `category_brand` VALUES (106, 2);
INSERT INTO `category_brand` VALUES (107, 2);
INSERT INTO `category_brand` VALUES (108, 2);
INSERT INTO `category_brand` VALUES (109, 2);
INSERT INTO `category_brand` VALUES (110, 2);
INSERT INTO `category_brand` VALUES (61, 3);
INSERT INTO `category_brand` VALUES (97, 3);
INSERT INTO `category_brand` VALUES (98, 3);
INSERT INTO `category_brand` VALUES (99, 3);
INSERT INTO `category_brand` VALUES (100, 3);
INSERT INTO `category_brand` VALUES (101, 3);
INSERT INTO `category_brand` VALUES (102, 3);
INSERT INTO `category_brand` VALUES (103, 3);
INSERT INTO `category_brand` VALUES (104, 3);
INSERT INTO `category_brand` VALUES (105, 3);
INSERT INTO `category_brand` VALUES (106, 3);
INSERT INTO `category_brand` VALUES (86, 4);
INSERT INTO `category_brand` VALUES (99, 4);
INSERT INTO `category_brand` VALUES (100, 4);
INSERT INTO `category_brand` VALUES (101, 4);
INSERT INTO `category_brand` VALUES (102, 4);
INSERT INTO `category_brand` VALUES (103, 4);
INSERT INTO `category_brand` VALUES (104, 4);
INSERT INTO `category_brand` VALUES (105, 4);
INSERT INTO `category_brand` VALUES (107, 4);
INSERT INTO `category_brand` VALUES (108, 4);
INSERT INTO `category_brand` VALUES (109, 4);
INSERT INTO `category_brand` VALUES (110, 4);

-- ----------------------------
-- Table structure for sale_attribute
-- ----------------------------
DROP TABLE IF EXISTS `sale_attribute`;
CREATE TABLE `sale_attribute`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '编号',
  `spu_id` bigint(0) NULL DEFAULT NULL COMMENT 'spuid',
  `base_sale_attr_id` bigint(0) NULL DEFAULT NULL COMMENT '属性id',
  `sale_attr_name` varchar(16) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '属性名称',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 16 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of sale_attribute
-- ----------------------------
INSERT INTO `sale_attribute` VALUES (1, 1, 1, '颜色');
INSERT INTO `sale_attribute` VALUES (2, 1, 2, '容量');
INSERT INTO `sale_attribute` VALUES (3, 2, 1, '颜色');
INSERT INTO `sale_attribute` VALUES (4, 2, 2, '容量');
INSERT INTO `sale_attribute` VALUES (5, 3, 1, '颜色');
INSERT INTO `sale_attribute` VALUES (6, 3, 2, '容量');
INSERT INTO `sale_attribute` VALUES (7, 4, 1, '颜色');
INSERT INTO `sale_attribute` VALUES (8, 4, 2, '容量');
INSERT INTO `sale_attribute` VALUES (9, 5, 3, '规格');
INSERT INTO `sale_attribute` VALUES (10, 6, 3, '规格');
INSERT INTO `sale_attribute` VALUES (11, 7, 4, '类别');
INSERT INTO `sale_attribute` VALUES (12, 8, 4, '类别');
INSERT INTO `sale_attribute` VALUES (13, 9, 4, '类别');
INSERT INTO `sale_attribute` VALUES (14, 10, 4, '类别');
INSERT INTO `sale_attribute` VALUES (15, 11, 4, '类别');
INSERT INTO `sale_attribute` VALUES (16, 12, 3, '规格');

-- ----------------------------
-- Table structure for sale_attribute_value
-- ----------------------------
DROP TABLE IF EXISTS `sale_attribute_value`;
CREATE TABLE `sale_attribute_value`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT '销售属性值编号',
  `spu_id` bigint(0) NULL DEFAULT NULL COMMENT '商品id',
  `base_sale_attr_id` bigint(0) NULL DEFAULT NULL COMMENT '销售属性id',
  `sale_attr_value_name` varchar(16) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '销售属性值名称',
  `sale_attr_name` varchar(16) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '销售属性名称',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 23 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of sale_attribute_value
-- ----------------------------
INSERT INTO `sale_attribute_value` VALUES (1, 1, 1, '陶瓷黑', '颜色');
INSERT INTO `sale_attribute_value` VALUES (2, 1, 1, '透明版', '颜色');
INSERT INTO `sale_attribute_value` VALUES (3, 1, 2, '8GB+128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (4, 1, 2, '12GB+256GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (5, 2, 1, '冰雾白', '颜色');
INSERT INTO `sale_attribute_value` VALUES (6, 2, 1, '明月灰', '颜色');
INSERT INTO `sale_attribute_value` VALUES (7, 2, 2, '4GB+128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (8, 2, 2, '8GB+128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (9, 3, 1, '黑色', '颜色');
INSERT INTO `sale_attribute_value` VALUES (10, 3, 1, '红色', '颜色');
INSERT INTO `sale_attribute_value` VALUES (11, 3, 1, '蓝色', '颜色');
INSERT INTO `sale_attribute_value` VALUES (12, 3, 1, '白色', '颜色');
INSERT INTO `sale_attribute_value` VALUES (13, 3, 2, '64GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (14, 3, 2, '128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (15, 4, 1, '亮黑色', '颜色');
INSERT INTO `sale_attribute_value` VALUES (16, 4, 1, '冰霜银', '颜色');
INSERT INTO `sale_attribute_value` VALUES (17, 4, 2, '6G+128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (18, 4, 2, '8G+128GB', '容量');
INSERT INTO `sale_attribute_value` VALUES (19, 5, 3, '65英寸', '规格');
INSERT INTO `sale_attribute_value` VALUES (20, 5, 3, '75英寸', '规格');
INSERT INTO `sale_attribute_value` VALUES (21, 5, 3, '85英寸', '规格');
INSERT INTO `sale_attribute_value` VALUES (22, 6, 3, '65英寸', '规格');
INSERT INTO `sale_attribute_value` VALUES (23, 6, 3, '70英寸', '规格');

-- ----------------------------
-- Table structure for sku_info
-- ----------------------------
DROP TABLE IF EXISTS `sku_info`;
CREATE TABLE `sku_info`  (
  `id` bigint(0) NOT NULL COMMENT '商品id',
  `spu_id` bigint(0) NULL DEFAULT NULL COMMENT 'SPUID',
  `price` double(10, 2) NULL DEFAULT NULL COMMENT '价格',
  `sku_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT 'sku名称',
  `sku_attribute` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '商品规格描述',
  `num` int(0) NOT NULL DEFAULT 0 COMMENT '数量',
  `brand_id` bigint(0) NULL DEFAULT NULL COMMENT '品牌',
  `brand_name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '品牌名称',
  `category_id` bigint(0) NULL DEFAULT NULL COMMENT '分类id',
  `category_name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '分类名称',
  `sku_default_img` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '商品图片',
  `images` varchar(1024) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '商品图片列表',
  `status` int(0) NOT NULL DEFAULT 0 COMMENT '商品状态（1：已下架 0：正常）',
  `create_time` datetime(0) NULL DEFAULT NULL COMMENT '创建时间',
  `update_time` datetime(0) NULL DEFAULT NULL COMMENT '更新时间',
  `deleted` int(0) NOT NULL DEFAULT 0 COMMENT '商品状态（1：已删除 0：正常）',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_delete`(`deleted`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '商品表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of sku_info
-- ----------------------------
INSERT INTO `sku_info` VALUES (1, 1, 5999.00, '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 陶瓷黑 游戏手机', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 陶瓷黑 游戏手机', 100, 1, '小米', 61, '手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png,https://img10.360buyimg.com/n5/s54x54_jfs/t1/162441/12/5574/57077/601a777dE2cb277bc/a9bb7fa1f9f26efc.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/166582/18/5358/42704/601a777dE590d823a/ea081f30a76ea9f1.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/154401/4/17194/80831/601a777dEcc23f1f1/a5a615e522cf2b5c.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/153489/24/17131/24976/601a777dEcf75d494/01e63e3209d0f62b.jpg', 1, '2025-02-11 14:07:35', '2025-02-23 21:17:08', 0);
INSERT INTO `sku_info` VALUES (2, 1, 7999.00, '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 12GB+256GB 陶瓷黑 游戏手机', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 12GB+256GB 陶瓷黑 游戏手机', 971, 1, '小米', 61, '手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png,https://img10.360buyimg.com/n5/s54x54_jfs/t1/162441/12/5574/57077/601a777dE2cb277bc/a9bb7fa1f9f26efc.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/166582/18/5358/42704/601a777dE590d823a/ea081f30a76ea9f1.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/154401/4/17194/80831/601a777dEcc23f1f1/a5a615e522cf2b5c.jpg,https://img10.360buyimg.com/n5/s54x54_jfs/t1/153489/24/17131/24976/601a777dEcf75d494/01e63e3209d0f62b.jpg', 0, '2025-02-11 14:09:10', '2025-04-09 14:40:15', 0);
INSERT INTO `sku_info` VALUES (3, 1, 5999.00, '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 透明版 游戏手机', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 透明版 游戏手机', 990, 1, '小米', 61, '手机', 'https://img14.360buyimg.com/n1/s450x450_jfs/t1/160945/15/5538/100557/601a7789Ea9ee11f0/5eb926721b7c2425.jpg.avif', 'https://img14.360buyimg.com/n1/s450x450_jfs/t1/160945/15/5538/100557/601a7789Ea9ee11f0/5eb926721b7c2425.jpg.avif,https://img14.360buyimg.com/n5/s54x54_jfs/t1/157436/39/5991/30124/601a7789E4c2e355b/8954a3af2457efd4.jpg.avif,https://img14.360buyimg.com/n5/s54x54_jfs/t1/163476/39/5352/25424/601a7789E05d47b86/967dc870f7e650a2.jpg.avif,https://img14.360buyimg.com/n5/s54x54_jfs/t1/167958/26/5182/470016/601a7789Eae9c2dd2/31d6cb8e5a6d8e3d.png.avif,https://img14.360buyimg.com/n5/s54x54_jfs/t1/162805/21/5391/24976/601a778eE7545daa7/4578bfb21d927fbe.jpg.avif', 0, '2025-02-11 14:09:56', '2025-02-11 14:09:56', 0);
INSERT INTO `sku_info` VALUES (4, 2, 999.00, 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 冰雾白 游戏智能手机 小米 红米', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 冰雾白 游戏智能手机 小米 红米', 102, 1, '小米', 61, '手机', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2f.zol-img.com.cn/product/205/673/ceNBeyrLsMDzI.jpg,https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2b.zol-img.com.cn/product/205/681/ceOP7feoTtYVU.jpg,https://2e.zol-img.com.cn/product/207/118/ce7X1c7DuDJ8k.jpg', 0, '2025-02-11 14:13:38', '2025-02-11 14:13:38', 0);
INSERT INTO `sku_info` VALUES (5, 2, 999.00, 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 明月灰 游戏智能手机 小米 红米', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 明月灰 游戏智能手机 小米 红米', 186, 1, '小米', 61, '手机', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2f.zol-img.com.cn/product/205/673/ceNBeyrLsMDzI.jpg,https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2b.zol-img.com.cn/product/205/681/ceOP7feoTtYVU.jpg,https://2e.zol-img.com.cn/product/207/118/ce7X1c7DuDJ8k.jpg', 0, '2025-02-11 14:14:11', '2025-02-11 14:14:11', 0);
INSERT INTO `sku_info` VALUES (6, 2, 1299.00, 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 8GB+128GB 冰雾白 游戏智能手机 小米 红米', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 8GB+128GB 冰雾白 游戏智能手机 小米 红米', 100, 1, '小米', 61, '手机', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2f.zol-img.com.cn/product/205/673/ceNBeyrLsMDzI.jpg,https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2b.zol-img.com.cn/product/205/681/ceOP7feoTtYVU.jpg,https://2e.zol-img.com.cn/product/207/118/ce7X1c7DuDJ8k.jpg', 0, '2025-02-11 14:14:39', '2025-02-11 14:14:39', 0);
INSERT INTO `sku_info` VALUES (7, 2, 1299.00, 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 8GB+128GB 明月灰 游戏智能手机 小米 红米', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 冰雾白 游戏智能手机 小米 红米', 98, 1, '小米', 61, '手机', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2f.zol-img.com.cn/product/205/673/ceNBeyrLsMDzI.jpg,https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg,https://2b.zol-img.com.cn/product/205/681/ceOP7feoTtYVU.jpg,https://2e.zol-img.com.cn/product/207/118/ce7X1c7DuDJ8k.jpg', 1, '2025-02-11 14:15:04', '2025-02-11 14:15:04', 0);
INSERT INTO `sku_info` VALUES (8, 3, 8197.00, 'Apple iPhone 12 (A2404) 64GB 黑色 支持移动联通电信5G 双卡双待手机', 'Apple iPhone 12 (A2404) 128GB 黑色 支持移动联通电信5G 双卡双待手机', 90, 2, 'Apple', 61, '手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 1, '2025-02-11 14:19:29', '2025-02-11 14:19:29', 0);
INSERT INTO `sku_info` VALUES (9, 3, 8197.00, 'Apple iPhone 12 (A2404) 64GB 红色 支持移动联通电信5G 双卡双待手机', 'Apple iPhone 12 (A2404) 128GB 红色 支持移动联通电信5G 双卡双待手机', 95, 2, 'Apple', 61, '手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 1, '2025-02-11 14:20:16', '2025-02-11 14:20:16', 0);
INSERT INTO `sku_info` VALUES (10, 3, 8197.00, 'Apple iPhone 12 (A2404) 64GB 蓝色 支持移动联通电信5G 双卡双待手机', 'Apple iPhone 12 (A2404) 128GB 红色 支持移动联通电信5G 双卡双待手机', 95, 2, 'Apple', 61, '手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 1, '2025-02-11 14:20:50', '2025-02-11 14:20:50', 0);
INSERT INTO `sku_info` VALUES (11, 3, 8197.00, 'Apple iPhone 12 (A2404) 64GB 白色 支持移动联通电信5G 双卡双待手机', 'Apple iPhone 12 (A2404) 128GB 红色 支持移动联通电信5G 双卡双待手机', 98, 2, 'Apple', 61, '手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 0, '2025-02-11 14:21:16', '2025-02-11 14:21:16', 0);
INSERT INTO `sku_info` VALUES (12, 3, 9197.00, 'Apple iPhone 12 (A2404) 128GB 黑色 支持移动联通电信5G 双卡双待手机', 'Apple iPhone 12 (A2404) 128GB 黑色 支持移动联通电信5G 双卡双待手机', 100, 2, 'Apple', 61, '手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg,https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 0, '2025-02-11 14:22:01', '2025-02-11 14:22:01', 0);
INSERT INTO `sku_info` VALUES (13, 4, 4188.00, '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB亮黑色全网通5G手机', ' 华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB亮黑色全网通5G手机', 1000, 3, '华为', 61, '手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif,https://img11.360buyimg.com/n5/s54x54_jfs/t1/68153/18/24818/29222/63f712acF145b8879/ef8fbb3cf9c080c1.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/129859/8/35078/16938/63f712acFac6f3dfc/8578cc0cfe924653.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/198514/33/30996/16406/63f712acF8f327790/c019421c07bb707b.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/158915/4/34727/15446/63f712acF0e520b2f/edbef20aefe66953.jpg.avif', 0, '2025-02-12 09:42:24', '2025-04-10 09:12:45', 0);
INSERT INTO `sku_info` VALUES (14, 4, 4188.00, '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB冰霜银全网通5G手机', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB冰霜银全网通5G手机', 100, 3, '华为', 61, '手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif,https://img11.360buyimg.com/n5/s54x54_jfs/t1/68153/18/24818/29222/63f712acF145b8879/ef8fbb3cf9c080c1.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/129859/8/35078/16938/63f712acFac6f3dfc/8578cc0cfe924653.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/198514/33/30996/16406/63f712acF8f327790/c019421c07bb707b.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/158915/4/34727/15446/63f712acF0e520b2f/edbef20aefe66953.jpg.avi', 0, '2025-02-12 09:43:08', '2025-02-12 09:43:08', 0);
INSERT INTO `sku_info` VALUES (15, 4, 4488.00, '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB冰霜银全网通5G手机', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB冰霜银全网通5G手机', 100, 3, '华为', 61, '手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif,https://img11.360buyimg.com/n5/s54x54_jfs/t1/68153/18/24818/29222/63f712acF145b8879/ef8fbb3cf9c080c1.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/129859/8/35078/16938/63f712acFac6f3dfc/8578cc0cfe924653.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/198514/33/30996/16406/63f712acF8f327790/c019421c07bb707b.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/158915/4/34727/15446/63f712acF0e520b2f/edbef20aefe66953.jpg.avi', 0, '2025-02-12 09:44:32', '2025-02-12 09:44:32', 0);
INSERT INTO `sku_info` VALUES (16, 4, 4488.00, '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB亮黑色全网通5G手机', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB亮黑色全网通5G手机', 100, 3, '华为', 61, '手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif,https://img11.360buyimg.com/n5/s54x54_jfs/t1/68153/18/24818/29222/63f712acF145b8879/ef8fbb3cf9c080c1.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/129859/8/35078/16938/63f712acFac6f3dfc/8578cc0cfe924653.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/198514/33/30996/16406/63f712acF8f327790/c019421c07bb707b.jpg.avif,https://img11.360buyimg.com/n1/s450x450_jfs/t1/158915/4/34727/15446/63f712acF0e520b2f/edbef20aefe66953.jpg.avi', 0, '2025-02-12 09:45:09', '2025-02-12 09:45:09', 0);
INSERT INTO `sku_info` VALUES (17, 5, 6699.00, 'TCL 65Q10 65英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 'TCL 65Q10 65英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 2300, 4, 'TCL', 86, '平板电视', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg,https://2e.zol-img.com.cn/product/222_320x240/10/cehzwWpRiAROc.jpg,https://2a.zol-img.com.cn/product/222_320x240/18/ce6HtRQeIpi7.jpg,https://2d.zol-img.com.cn/product/222_280x210/21/cegPNxuYEcLXw.jpg,https://2f.zol-img.com.cn/product/206_280x210/81/ceeLoCsW55afY.jpg', 0, '2025-02-18 11:01:53', '2025-02-18 11:01:53', 0);
INSERT INTO `sku_info` VALUES (18, 5, 9199.00, 'TCL 75Q10 75英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 'TCL 75Q10 75英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 2500, 4, 'TCL', 86, '平板电视', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg,https://2e.zol-img.com.cn/product/222_320x240/10/cehzwWpRiAROc.jpg,https://2a.zol-img.com.cn/product/222_320x240/18/ce6HtRQeIpi7.jpg,https://2d.zol-img.com.cn/product/222_280x210/21/cegPNxuYEcLXw.jpg,https://2f.zol-img.com.cn/product/206_280x210/81/ceeLoCsW55afY.jpg', 0, '2025-02-18 11:03:08', '2025-02-18 11:03:08', 0);
INSERT INTO `sku_info` VALUES (19, 5, 11999.00, 'TCL 85Q6 85英寸 巨幕私人影院电视 4K超高清 AI智慧屏 全景全面屏 MEMC运动防抖 2+16GB 液晶平板电视机', 'TCL 85Q6 85英寸 巨幕私人影院电视 4K超高清 AI智慧屏 全景全面屏 MEMC运动防抖 2+16GB 液晶平板电视机', 3000, 4, 'TCL', 86, '平板电视', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg,https://2e.zol-img.com.cn/product/222_320x240/10/cehzwWpRiAROc.jpg,https://2a.zol-img.com.cn/product/222_320x240/18/ce6HtRQeIpi7.jpg,https://2d.zol-img.com.cn/product/222_280x210/21/cegPNxuYEcLXw.jpg,https://2f.zol-img.com.cn/product/206_280x210/81/ceeLoCsW55afY.jpg', 0, '2025-02-18 11:03:59', '2025-02-18 11:03:59', 0);
INSERT INTO `sku_info` VALUES (20, 6, 2899.00, '小米电视E65X 65英寸 全面屏 4K超高清HDR 蓝牙遥控内置小爱 2+8GB AI人工智能液晶网络平板电视 L65M5-EA', '小米电视E65X 65英寸 全面屏 4K超高清HDR 蓝牙遥控内置小爱 2+8GB AI人工智能液晶网络平板电视 L65M5-EA', 2300, 1, '小米', 86, '平板电视', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg,https://2e.zol-img.com.cn/product/208_280x210/230/ceeM5P5Jr4YwM.jpg,https://2f.zol-img.com.cn/product/208_280x210/231/ce0Met2euyQM.jpg,https://2a.zol-img.com.cn/product/208_280x210/232/ceAieReLKFJX.jpg,https://2c.zol-img.com.cn/product/208_280x210/234/cesUmcqN4rYp.jpg', 0, '2025-02-18 11:11:36', '2025-02-18 11:11:36', 0);
INSERT INTO `sku_info` VALUES (21, 6, 3299.00, '小米电视4A 70英寸 4K超高清 HDR 二级能效 2GB+16GB L70M5-4A 内置小爱 智能网络液晶平板教育电视', '小米电视4A 70英寸 4K超高清 HDR 二级能效 2GB+16GB L70M5-4A 内置小爱 智能网络液晶平板教育电视', 2800, 1, '小米', 86, '平板电视', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg,https://2e.zol-img.com.cn/product/208_280x210/230/ceeM5P5Jr4YwM.jpg,https://2f.zol-img.com.cn/product/208_280x210/231/ce0Met2euyQM.jpg,https://2a.zol-img.com.cn/product/208_280x210/232/ceAieReLKFJX.jpg,https://2c.zol-img.com.cn/product/208_280x210/234/cesUmcqN4rYp.jpg', 0, '2025-02-18 11:13:17', '2025-02-18 11:13:17', 0);
INSERT INTO `sku_info` VALUES (34, 12, 3927.00, '华为智慧屏V55i-J 55英寸 HEGE-550B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 银钻灰 京品家电', '华为智慧屏V55i-J 55英寸 HEGE-550B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 银钻灰 京品家电', 3000, 3, '华为', 86, '平板电视', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg,https://img.pconline.com.cn/images/product/1266/1266727/V55i-45.jpg,https://res2.vmallres.com/pimages/uomcdn/CN/pms/202408/gbom/6942103129797/428_428_EFD5615424D7E3B20411C17AA61E8988mp.png,https://res2.vmallres.com/pimages/FssCdnProxy/vmall_product_uom/pmsSalesFile/428_428_0431B90944CDB1DC1F21E13A1263C4B2.png,https://res2.vmallres.com/pimages/uomcdn/CN/pms/202410/gbom/6942103129797/group/428_428_CA91072D1CCCD92CFB37F92E2E745CC9.jpg', 0, '2025-02-18 16:16:43', '2025-02-18 16:16:43', 0);
INSERT INTO `sku_info` VALUES (35, 12, 5499.00, '华为智慧屏V65i 65英寸 HEGE-560B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 4GB+32GB 星际黑', '华为智慧屏V65i 65英寸 HEGE-560B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 4GB+32GB 星际黑', 3500, 3, '华为', 86, '平板电视', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg,https://img.pconline.com.cn/images/product/1266/1266727/V55i-45.jpg,https://res2.vmallres.com/pimages/uomcdn/CN/pms/202408/gbom/6942103129797/428_428_EFD5615424D7E3B20411C17AA61E8988mp.png,https://res2.vmallres.com/pimages/FssCdnProxy/vmall_product_uom/pmsSalesFile/428_428_0431B90944CDB1DC1F21E13A1263C4B2.png,https://res2.vmallres.com/pimages/uomcdn/CN/pms/202410/gbom/6942103129797/group/428_428_CA91072D1CCCD92CFB37F92E2E745CC9.jpg', 0, '2025-02-18 16:17:37', '2025-02-18 16:17:37', 0);

-- ----------------------------
-- Table structure for spu_info
-- ----------------------------
DROP TABLE IF EXISTS `spu_info`;
CREATE TABLE `spu_info`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT COMMENT 'spuid',
  `spu_name` varchar(32) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT 'spu名称',
  `description` varchar(256) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '商品描述',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of spu_info
-- ----------------------------
INSERT INTO `spu_info` VALUES (1, '小米10', '小米10');
INSERT INTO `spu_info` VALUES (2, 'Redmi 10X', 'Redmi 10X');
INSERT INTO `spu_info` VALUES (3, 'Apple iPhone 12', 'Apple iPhone 12');
INSERT INTO `spu_info` VALUES (4, 'HUAWEI P40', 'HUAWEI P40');
INSERT INTO `spu_info` VALUES (5, 'TCL巨幕私人影院电视 4K超高清 AI智慧屏  液晶平板电视机', 'TCL巨幕私人影院电视 4K超高清 AI智慧屏  液晶平板电视机');
INSERT INTO `spu_info` VALUES (6, '小米电视 内置小爱 智能网络液晶平板教育电视', '小米电视 内置小爱 智能网络液晶平板教育电视');
INSERT INTO `spu_info` VALUES (12, '华为智慧屏', '华为智慧屏4K全面屏智能电视机');

SET FOREIGN_KEY_CHECKS = 1;
