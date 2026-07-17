package itcast.cloud.mall.exercise.aop;

import java.time.LocalDateTime;

/**
 * 日志记录实体
 */
@lombok.Data
class LogRecord {
    private String module;          // 模块
    private String operation;       // 操作
    private String className;       // 类名
    private String methodName;      // 方法名
    private String params;          // 参数
    private String operator;        // 操作人
    private String ip;              // IP地址
    private LocalDateTime operationTime; // 操作时间
    private Long duration;          // 耗时(毫秒)
    private Boolean success;        // 是否成功
    private String errorMsg;        // 错误信息
}