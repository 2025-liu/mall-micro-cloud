/*
 Navicat Premium Dump SQL

 Source Server         : Linux
 Source Server Type    : MySQL
 Source Server Version : 90700 (9.7.0)
 Source Host           : 192.168.150.101:3306
 Source Schema         : shop_seckill

 Target Server Type    : MySQL
 Target Server Version : 90700 (9.7.0)
 File Encoding         : 65001

 Date: 22/07/2026 14:20:35
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for seckill_activity
-- ----------------------------
DROP TABLE IF EXISTS `seckill_activity`;
CREATE TABLE `seckill_activity`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `activity_name` varchar(60) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NOT NULL COMMENT '活动名字',
  `type` int NOT NULL COMMENT '活动分类:1-shop秒杀、2-每日特价、3-大牌闪购、4-节日活动',
  `start_time` datetime NOT NULL COMMENT '开始时间',
  `end_time` datetime NOT NULL COMMENT '结束时间',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 101 CHARACTER SET = utf8mb3 COLLATE = utf8mb3_general_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of seckill_activity
-- ----------------------------
INSERT INTO `seckill_activity` VALUES (1, 'shop秒杀', 1, '2027-06-14 08:00:00', '2027-06-14 09:00:00');
INSERT INTO `seckill_activity` VALUES (2, 'shop秒杀', 1, '2027-06-14 09:00:00', '2027-06-14 10:00:00');
INSERT INTO `seckill_activity` VALUES (3, 'shop秒杀', 1, '2027-06-14 10:00:00', '2027-06-14 11:00:00');
INSERT INTO `seckill_activity` VALUES (4, 'shop秒杀', 1, '2027-06-14 11:00:00', '2027-06-14 12:00:00');
INSERT INTO `seckill_activity` VALUES (5, 'shop秒杀', 1, '2025-06-14 12:00:00', '2025-06-14 13:00:00');
INSERT INTO `seckill_activity` VALUES (6, 'shop秒杀', 1, '2025-06-14 13:00:00', '2025-06-14 14:00:00');
INSERT INTO `seckill_activity` VALUES (7, 'shop秒杀', 1, '2025-06-14 14:00:00', '2025-06-14 15:00:00');
INSERT INTO `seckill_activity` VALUES (8, 'shop秒杀', 1, '2025-06-14 15:00:00', '2025-06-14 16:00:00');
INSERT INTO `seckill_activity` VALUES (10, 'shop秒杀', 1, '2025-06-15 17:00:00', '2025-06-15 18:00:00');
INSERT INTO `seckill_activity` VALUES (11, 'shop秒杀', 1, '2025-06-15 18:00:00', '2025-06-15 19:00:00');
INSERT INTO `seckill_activity` VALUES (12, 'shop秒杀', 1, '2025-06-15 19:00:00', '2025-06-15 20:00:00');
INSERT INTO `seckill_activity` VALUES (13, 'shop秒杀', 1, '2025-06-15 20:00:00', '2025-06-15 21:00:00');
INSERT INTO `seckill_activity` VALUES (14, 'shop秒杀', 1, '2025-06-15 21:00:00', '2025-06-15 22:00:00');
INSERT INTO `seckill_activity` VALUES (100, 'shop秒杀', 1, '2025-06-14 08:00:00', '2025-06-14 09:00:00');

-- ----------------------------
-- Table structure for seckill_goods
-- ----------------------------
DROP TABLE IF EXISTS `seckill_goods`;
CREATE TABLE `seckill_goods`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `spu_id` varchar(60) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT 'spu ID',
  `sku_id` varchar(60) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT 'sku ID',
  `sku_name` varchar(100) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '标题',
  `image` varchar(300) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '商品图片',
  `price` int NULL DEFAULT NULL COMMENT '原价格',
  `secki11_price` int NULL DEFAULT NULL COMMENT '秒杀价格',
  `num` int NULL DEFAULT NULL COMMENT '秒杀商品数',
  `store_count` int NULL DEFAULT NULL COMMENT '剩余库存数',
  `content` varchar(2000) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL COMMENT '描述',
  `activity_id` int NULL DEFAULT NULL COMMENT '活动ID',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 27 CHARACTER SET = utf8mb3 COLLATE = utf8mb3_general_ci ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of seckill_goods
-- ----------------------------
INSERT INTO `seckill_goods` VALUES (1, '1', '1', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 陶瓷黑 游戏手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 6999, 4799, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (2, '1', '2', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 12GB+256GB 陶瓷黑 游戏手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 7999, 6399, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (3, '1', '3', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 透明版 游戏手机', 'https://img14.360buyimg.com/n1/s450x450_jfs/t1/160945/15/5538/100557/601a7789Ea9ee11f0/5eb926721b7c2425.jpg.avif', 5999, 4799, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (4, '2', '4', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 冰雾白 游戏智能手机 小米 红米', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 999, 799, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (5, '2', '5', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 4GB+128GB 明月灰 游戏智能手机 小米 红米', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 999, 799, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (6, '2', '6', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 8GB+128GB 冰雾白 游戏智能手机 小米 红米', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 1299, 1039, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (7, '2', '7', 'Redmi 10X 4G Helio G85游戏芯 4800万超清四摄 5020mAh大电量 小孔全面屏 128GB大存储 8GB+128GB 明月灰 游戏智能手机 小米 红米', 'https://2e.zol-img.com.cn/product/205/678/ce3A06HGixpVo.jpg', 1299, 1039, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (8, '3', '8', 'Apple iPhone 12 (A2404) 64GB 黑色 支持移动联通电信5G 双卡双待手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_second__e1xvbvxfc5oy_large.jpg', 8197, 6558, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (9, '3', '9', 'Apple iPhone 12 (A2404) 64GB 红色 支持移动联通电信5G 双卡双待手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_last__cr0lx069vzu6_large.jpg', 8197, 6558, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (10, '3', '10', 'Apple iPhone 12 (A2404) 64GB 蓝色 支持移动联通电信5G 双卡双待手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/innovation/modal_ease__bws9p4d54tn6_large.jpg', 8197, 6558, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (11, '3', '11', 'Apple iPhone 12 (A2404) 64GB 白色 支持移动联通电信5G 双卡双待手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/environment/modal_trade_in__k5xx81wg61ei_large.jpg', 8197, 6558, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (12, '3', '12', 'Apple iPhone 12 (A2404) 128GB 黑色 支持移动联通电信5G 双卡双待手机', 'https://www.apple.com.cn/iphone/home/images/overview/consider_modals/personalize/modal_customization__bs2lbc8h65n6_large.jpg', 9197, 7358, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (13, '4', '13', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB亮黑色全网通5G手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 4188, 3350, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (14, '4', '14', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 6GB+128GB冰霜银全网通5G手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 4188, 3350, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (15, '4', '15', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB冰霜银全网通5G手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 4488, 3590, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (16, '4', '16', '华为 HUAWEI P40 麒麟990 5G SoC芯片 5000万超感知徕卡三摄 30倍数字变焦 8GB+128GB亮黑色全网通5G手机', 'https://img11.360buyimg.com/n1/s450x450_jfs/t1/114067/28/32283/44716/63f712acF6a0004fd/0dd8be73ab25882e.jpg.avif', 4488, 3590, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (17, '5', '17', 'TCL 65Q10 65英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 6699, 5359, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (18, '5', '18', 'TCL 75Q10 75英寸 QLED原色量子点电视 安桥音响 AI声控智慧屏 超薄全面屏 MEMC防抖 3+32GB 平板电视', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 9199, 7359, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (19, '5', '19', 'TCL 85Q6 85英寸 巨幕私人影院电视 4K超高清 AI智慧屏 全景全面屏 MEMC运动防抖 2+16GB 液晶平板电视机', 'https://2c.zol-img.com.cn/product/222_320x240/20/ceCp3dgxJwppY.jpg', 11999, 9599, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (20, '6', '20', '小米电视E65X 65英寸 全面屏 4K超高清HDR 蓝牙遥控内置小爱 2+8GB AI人工智能液晶网络平板电视 L65M5-EA', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg', 2899, 2319, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (21, '6', '21', '小米电视4A 70英寸 4K超高清 HDR 二级能效 2GB+16GB L70M5-4A 内置小爱 智能网络液晶平板教育电视', 'https://2b.zol-img.com.cn/product/208_280x210/233/ceFR4A2WWYmI.jpg', 3299, 2639, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (22, '12', '34', '华为智慧屏V55i-J 55英寸 HEGE-550B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 银钻灰 京品家电', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg', 3927, 3142, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (23, '12', '35', '华为智慧屏V65i 65英寸 HEGE-560B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 4GB+32GB 星际黑', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg', 5499, 4399, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (24, '12', '135', '华为智慧屏V65i 65英寸 HEGE-560B 4K全面屏智能电视机 多方视频通话 AI升降摄像头 4GB+32GB 星际黑', 'https://img.pconline.com.cn/images/product/1266/1266727/V55i-Q.jpg', 5499, 4399, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (25, '1', '200', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 陶瓷黑 游戏手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 5999, 4799, 100, 100, 'shop秒杀', 1);
INSERT INTO `seckill_goods` VALUES (26, '1', '201', '小米10 至尊纪念版 双模5G 骁龙865 120HZ高刷新率 120倍长焦镜头 120W快充 8GB+128GB 陶瓷黑 游戏手机', 'https://img10.360buyimg.com/n1/s450x450_jfs/t1/156222/20/8718/508825/601a777eE85253f45/e5b62ada134dc9ef.png', 5999, 4799, 100, 100, 'shop秒杀', 1);

SET FOREIGN_KEY_CHECKS = 1;
