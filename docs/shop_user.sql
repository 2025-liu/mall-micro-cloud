/*
 Navicat Premium Data Transfer

 Source Server         : Linux
 Source Server Type    : MySQL
 Source Server Version : 90700
 Source Host           : 192.168.150.101:3306
 Source Schema         : shop_user

 Target Server Type    : MySQL
 Target Server Version : 90700
 File Encoding         : 65001

 Date: 09/06/2026 17:08:41
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for login_log
-- ----------------------------
DROP TABLE IF EXISTS `login_log`;
CREATE TABLE `login_log`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT,
  `username` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `create_time` datetime(0) NULL DEFAULT NULL,
  `terminal` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `ip` varchar(64) CHARACTER SET utf8mb3 COLLATE utf8mb3_general_ci NULL DEFAULT NULL,
  `remark` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1935260942244253698 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户登录日志表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of login_log
-- ----------------------------

-- ----------------------------
-- Table structure for shipping_address
-- ----------------------------
DROP TABLE IF EXISTS `shipping_address`;
CREATE TABLE `shipping_address`  (
  `id` bigint(0) NOT NULL AUTO_INCREMENT,
  `user_id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '用户ID',
  `name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '收货人名称',
  `phone_number` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '收货人电话',
  `default_status` int(0) NULL DEFAULT 0 COMMENT '是否为默认:1-默认,0-不默认',
  `post_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '邮政编码',
  `province` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '省份/直辖市',
  `city` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '城市',
  `region` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '区',
  `detail_address` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '详细地址(街道)',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1933419482326769666 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户收货地址表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of shipping_address
-- ----------------------------
INSERT INTO `shipping_address` VALUES (1, '1', '悟空', '18033441849', 1, '518000', '广东省', '深圳市', '南山区', '科兴科学园');
INSERT INTO `shipping_address` VALUES (2, '1', '悟空', '18033441849', 0, '518000', '广东省', '深圳市', '福田区', '清水河街道');
INSERT INTO `shipping_address` VALUES (3, '2', '老八', '18033551888', 1, '518000', '广东省', '深圳市', '福田区', '东晓街道');
INSERT INTO `shipping_address` VALUES (4, '3', '小李', '18961511111', 1, '518000', '广东省', '深圳市', '福田区', '东晓街道');
INSERT INTO `shipping_address` VALUES (5, '3', '小李', '18961511111', 0, '518000', '广东省', '深圳市', '福田区', '清水河街道');
INSERT INTO `shipping_address` VALUES (1895874493057335297, '116', NULL, '13979108889', 0, NULL, '江西省', '南昌市', '新建区', 'kkICij3V915GeLdlcgm7SSjhOwycxlkguTjiTeKQ4/U=');
INSERT INTO `shipping_address` VALUES (1895877684125786113, '116', NULL, '13979108889', 0, NULL, '江西省', '南昌市', '新建区', 'kkICij3V915GeLdlcgm7SSjhOwycxlkguTjiTeKQ4/U=');
INSERT INTO `shipping_address` VALUES (1895877869178478594, '116', NULL, '13979108889', 0, NULL, '江西省', '南昌市', '新建区', 'kkICij3V915GeLdlcgm7SSjhOwycxlkguTjiTeKQ4/U=');
INSERT INTO `shipping_address` VALUES (1933336993713426434, '1933080231198404609', NULL, '111111', 0, NULL, '江西省', '南昌市', '新建区', '5NIPPIc+QJE0fYYWOevIUFd2v/Lxm7hlhY1//fUtkIA=');
INSERT INTO `shipping_address` VALUES (1933365196557488129, '1933084980106838018', '李四', '111111', 0, NULL, '江西省', '南昌市', '新建区', '5NIPPIc+QJE0fYYWOevIUFd2v/Lxm7hlhY1//fUtkIA=');
INSERT INTO `shipping_address` VALUES (1933419482326769665, '116', '李四', '11111111111', 0, NULL, '江西省', '南昌市', '新建区', 'dnuSFS2GwqE+jqZNErYpudvcKayVUVTVlOYAU0INY6A=');

-- ----------------------------
-- Table structure for user_info
-- ----------------------------
DROP TABLE IF EXISTS `user_info`;
CREATE TABLE `user_info`  (
  `id` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '编号',
  `username` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '用户名',
  `password` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '密码',
  `email` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '邮箱',
  `nick_name` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '昵称',
  `note` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL COMMENT '备注信息',
  `create_time` datetime(0) NULL DEFAULT NULL COMMENT '创建时间',
  `status` int(0) NULL DEFAULT 0 COMMENT '帐号启用状态：1->禁用；0->启用',
  `deleted` int(0) NULL DEFAULT NULL COMMENT '删除标记：1->已删除；0->正常',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `idx_user_info_username`(`username`) USING BTREE,
  INDEX `idx_user_info_create_time`(`create_time`) USING BTREE,
  INDEX `idx_user_info_uen`(`username`, `email`, `nick_name`) USING BTREE,
  INDEX `idx_user_info_uet`(`username`, `email`, `create_time`) USING BTREE,
  INDEX `idx_user_info_uen1`(`username`, `email`, `nick_name`) USING BTREE,
  INDEX `idx_user_info_deleted`(`deleted`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '后台用户表' ROW_FORMAT = DYNAMIC;

-- ----------------------------
-- Records of user_info
-- ----------------------------
INSERT INTO `user_info` VALUES ('1', 'a', '123456', 'admin@163.com', '系统管理员', '最高权限', '2025-02-10 12:45:16', 0, 0);
INSERT INTO `user_info` VALUES ('116', 'zs', '$2a$10$QO.IA.oske3rmI8/gOLVK.2yQVaBILoArllDY0OwqcNc2dhjqMQDa', 'zs@123.com', '张三', NULL, '2025-03-01 17:54:17', 0, 0);
INSERT INTO `user_info` VALUES ('1932266335160090625', 'cx1000', NULL, 'cx1000@qq.com', '测试用户1001', NULL, NULL, 0, 1);
INSERT INTO `user_info` VALUES ('1933080231198404609', 'keke', '123456', 'keke@qq.com', '阿五', '测试', '2025-06-12 16:33:37', 0, 0);
INSERT INTO `user_info` VALUES ('1933081066263392258', 'keke1', '$2a$10$SLYp/dbTg3SzFz8AMxsJk.OvUQ9lEm/Y1nJiE3siRXwULKyj27NRe', 'keke@qq.com', '阿景', '测试', '2025-06-12 16:36:56', 0, 0);
INSERT INTO `user_info` VALUES ('1933084980106838018', 'xx', '$2a$10$CshqzHFnSOXz1lOBhHP3remOrLMs5xrZmJzgjmXk/oIjYmwXi0PoK', '527966384@qq.com', ' 小刘', '测试', '2025-06-12 16:52:29', 0, 0);
INSERT INTO `user_info` VALUES ('2', 'test', '123456', 'test@qq.com', '测试账号', NULL, '2025-02-10 13:55:30', 0, 0);
INSERT INTO `user_info` VALUES ('2063915075726532610', 'xxxxx', '$2a$10$LUPaDDLLQPiaNqit1mPpoO8LnNzT1wYLq8uyfeDgckc6wRB1Ylhfa', 'xx@c.com', 'xx', NULL, '2026-06-08 17:24:34', 0, 0);
INSERT INTO `user_info` VALUES ('2063916798679506946', 'yyy', '$2a$10$C2Ea3EQeCJLXIgoHzzXFq.x37wDbbcP1iqfLqUWr8SwZlMU3XCxgG', 'xx@c.com', 'xx', NULL, '2026-06-08 17:31:25', 0, 0);
INSERT INTO `user_info` VALUES ('2063928656538947586', 'yyy111', '$2a$10$wFd4XVtz.0dIh2lblnp0veLx/FV7ereoWn9jJdUAQKalJjpMYd1uO', 'xx@c.com', 'xx', NULL, '2026-06-08 18:18:32', 0, 0);
INSERT INTO `user_info` VALUES ('2063929117136388098', 'yyy121', '$2a$10$L/jubHDOd2rtbeybpzJnJexLrTHOdQVFBoa3/P3Mi8.GZB1YRQpBC', 'xx@c.com', 'xx', NULL, '2026-06-08 18:20:22', 0, 0);
INSERT INTO `user_info` VALUES ('3', 'macro', '111111', 'macro@qq.com', 'macro', '特殊权限', '2025-02-10 16:15:05', 0, 0);
INSERT INTO `user_info` VALUES ('4', 'productAdmin', '123456', 'product@qq.com', '商品管理员', '只有商品权限', '2025-02-10 16:15:08', 0, 0);

SET FOREIGN_KEY_CHECKS = 1;
