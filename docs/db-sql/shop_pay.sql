/*
 Navicat Premium Data Transfer

 Source Server         : linux-mysql
 Source Server Type    : MySQL
 Source Server Version : 90200
 Source Host           : 192.168.100.104:3306
 Source Schema         : shop_pay

 Target Server Type    : MySQL
 Target Server Version : 90200
 File Encoding         : 65001

 Date: 02/07/2025 10:00:36
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for pay_log
-- ----------------------------
DROP TABLE IF EXISTS `pay_log`;
CREATE TABLE `pay_log`  (
  `id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '支付流水号',
  `order_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '订单编号',
  `amount` decimal(10, 0) NULL DEFAULT NULL COMMENT '支付金额',
  `create_time` datetime NULL DEFAULT NULL COMMENT '提交时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `ux_pay_log`(`order_id` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '支付记录表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of pay_log
-- ----------------------------

SET FOREIGN_KEY_CHECKS = 1;
