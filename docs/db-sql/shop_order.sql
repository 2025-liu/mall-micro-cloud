/*
 Navicat Premium Dump SQL

 Source Server         : Linux
 Source Server Type    : MySQL
 Source Server Version : 90700 (9.7.0)
 Source Host           : 192.168.100.101:3306
 Source Schema         : shop_order

 Target Server Type    : MySQL
 Target Server Version : 90700 (9.7.0)
 File Encoding         : 65001

 Date: 19/07/2026 06:16:08
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for order_info
-- ----------------------------
DROP TABLE IF EXISTS `order_info`;
CREATE TABLE `order_info`  (
  `order_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '订单编号',
  `create_time` datetime NULL DEFAULT NULL COMMENT '提交时间',
  `user_id` bigint NOT NULL COMMENT '用户帐号',
  `total_amount` double(10, 2) NULL DEFAULT NULL COMMENT '订单总金额',
  `pay_type` int UNSIGNED NULL DEFAULT NULL COMMENT '支付方式：0->未支付；1->支付宝；2->微信；3->银行卡',
  `status` int UNSIGNED NULL DEFAULT NULL COMMENT '订单状态：0->待付款；1->待发货；2->已发货；3->已完成；4->已关闭；5->无效订单',
  `order_type` int UNSIGNED NULL DEFAULT NULL COMMENT '订单类型：0->正常订单；1->秒杀订单',
  `address_id` bigint NULL DEFAULT NULL COMMENT '收货人地址编号',
  `transaction_id` varchar(32) CHARACTER SET utf8mb3 COLLATE utf8mb3_bin NULL DEFAULT NULL COMMENT '交易流水号',
  `confirm_status` int UNSIGNED NULL DEFAULT NULL COMMENT '确认收货状态：0->未确认；1->已确认',
  `payment_time` datetime NULL DEFAULT NULL COMMENT '支付时间',
  `delivery_time` datetime NULL DEFAULT NULL COMMENT '发货时间',
  `receive_time` datetime NULL DEFAULT NULL COMMENT '确认收货时间',
  `update_time` datetime NULL DEFAULT NULL COMMENT '修改时间',
  PRIMARY KEY (`order_id`) USING BTREE,
  INDEX `idx_order_info_user_id`(`user_id` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of order_info
-- ----------------------------

-- ----------------------------
-- Table structure for order_items
-- ----------------------------
DROP TABLE IF EXISTS `order_items`;
CREATE TABLE `order_items`  (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '订单id',
  `price` double(10, 2) NULL DEFAULT NULL COMMENT '销售价格',
  `quantity` int NULL DEFAULT NULL COMMENT '购买数量',
  `sku_id` bigint NULL DEFAULT NULL COMMENT '商品SKU_ID',
  `sku_name` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '商品名称',
  `image` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '图片地址',
  `amount` double(10, 2) NULL DEFAULT NULL COMMENT '金额合计',
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_order_items_order_id`(`order_id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2078603666159923203 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单中所包含的商品' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of order_items
-- ----------------------------

SET FOREIGN_KEY_CHECKS = 1;
