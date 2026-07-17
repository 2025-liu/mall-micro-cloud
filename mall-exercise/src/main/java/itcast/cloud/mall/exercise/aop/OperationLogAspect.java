package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;

/**
 * 操作日志切面
 * 练习重点: @Aspect + @Around + 方法信息获取
 * @author Yjson
 * @date 2026/6/18 20:09
 */
@Slf4j
@Aspect
@Component
public class OperationLogAspect {

    /**
     * 定义切点: 所有带@OperationLog注解的方法
     */
    @Pointcut("@annotation(itcast.cloud.mall.exercise.aop.OperationLog)")
    public void operationLogPointcut(){}

    /**
     * 环绕通知: 记录操作日志
     */
    @Around("operationLogPointcut()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable{
        // 【步骤1】记录开始时间
        long startTime = System.currentTimeMillis();
        LocalDateTime operationTime = LocalDateTime.now();

        // 【步骤2】获取方法信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = method.getName();

        // 【步骤3】获取注解信息
        OperationLog operationLog = method.getAnnotation(OperationLog.class);
        String operation = operationLog.value();
        String module = operationLog.module();

        // 【步骤4】获取方法参数
        Object[] args = joinPoint.getArgs();
        String params = Arrays.toString(args);

        // 【步骤5】获取操作人信息(从ThreadLocal或SecurityContext)
        String operator = getCurrentUser();
        String ip = getCurrentIp();

        // 【步骤6】执行目标方法
        Object result = null;
        boolean success = true;
        String errorMsg = null;

        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable throwable) {
            success = false;
            errorMsg = throwable.getMessage();
            throw throwable;

        }finally {
            // 【步骤7】记录日志
            long endTime = System.currentTimeMillis();
            long duration = endTime - startTime;

            LogRecord logRecord = new LogRecord();
            logRecord.setModule(module);
            logRecord.setOperation(operation);
            logRecord.setClassName(className);
            logRecord.setMethodName(methodName);
            logRecord.setParams(params);
            logRecord.setOperator(operator);
            logRecord.setIp(ip);
            logRecord.setOperationTime(operationTime);
            logRecord.setDuration(duration);
            logRecord.setSuccess(success);
            logRecord.setErrorMsg(errorMsg);

            // 【步骤8】保存日志(实际项目中保存到数据库)
            saveLog(logRecord);

            // 控制台输出
            log.info("操作日志: {}", logRecord);
        }
    }

    /**
     * 获取当前用户
     */
    private String getCurrentUser() {
        return UserContextHolder.getCurrentUser();
    }

    /**
     * 获取当前IP
     */
    private String getCurrentIp() {
        return UserContextHolder.getCurrentIp();
    }

    /**
     * 保存日志
     */
    private void saveLog(LogRecord logRecord) {
        log.info("保存日志: {}", logRecord);
    }
}