package itcast.cloud.mall.exercise.aop;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 性能监控切面
 * 练习重点: @Around + 时间统计 + 慢查询监控
 * @author Yjson
 * @date 2026/6/18 21:07
 */
@Slf4j
@Aspect
@Component
public class PerformanceMonitorAspect {

    // 慢查询阈值(毫秒)
    @Value("${monitor.slow-query-threshold:1000}")
    private long slowQueryThreshold;

    // 性能统计信息
    private final Map<String, MethodStatistics> statisticsMap = new ConcurrentHashMap<>();

    /**
     * 环绕通知: 监控方法执行时间
     */
    @Around("@annotation(itcast.cloud.mall.exercise.aop.PerformanceMonitor)")
    public Object monitor(ProceedingJoinPoint joinPoint) throws Throwable {
        // 【步骤1】获取方法信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = method.getName();
        String methodKey = className + "." + methodName;


        // 【步骤2】记录开始时间
        long startTime = System.currentTimeMillis();

        try {
            // 【步骤3】执行目标方法
            Object result = joinPoint.proceed();
            return result;
        } finally {
            // 【步骤4】计算耗时
            long endTime = System.currentTimeMillis();
            long duration = endTime - startTime;

            // 【步骤5】更新统计信息
            updateStatistics(methodKey,duration);

            // 【步骤6】判断是否慢查询
            if (duration > slowQueryThreshold) {
                log.warn("慢查询警告: {} 耗时 {}ms (阈值 {}ms)",
                        methodKey, duration, slowQueryThreshold);
            }else{
                log.debug("方法执行: {} 耗时 {}ms", methodKey, duration);
            }
        }

    }


    /**
     * 更新统计信息
     */
    private void updateStatistics(String methodKey, long duration) {
        statisticsMap.compute(methodKey,(key,stats) ->{
            if(stats == null) {
                stats = new MethodStatistics();
                stats.setMethodName(methodKey);
            }
            stats.incrementCount();
            stats.addTotalTime(duration);
            stats.updateMaxTime(duration);
            stats.updateMinTime(duration);
            return stats;
        });
    }

    /**
     * 获取性能统计信息
     */
    public Map<String, MethodStatistics> getStatistics() {
        return new ConcurrentHashMap<>(statisticsMap);
    }


    /**
     * 清空统计信息
     */
    public void clearStatistics() {
        statisticsMap.clear();
    }


    /**
     * 方法统计信息
     */
    @Data
    public static class MethodStatistics {
        private String methodName;
        private AtomicLong count = new AtomicLong(0);
        private AtomicLong totalTime = new AtomicLong(0);
        private volatile long maxTime = 0;
        private volatile long minTime = Long.MAX_VALUE;

        public void incrementCount() {
            count.incrementAndGet();
        }

        public void addTotalTime(long time) {
            totalTime.addAndGet(time);
        }

        public void updateMaxTime(long time) {
            if (time > maxTime) {
                maxTime = time;
            }
        }

        public void updateMinTime(long time) {
            if (time < minTime) {
                minTime = time;
            }
        }

        public double getAvgTime() {
            long c = count.get();
            return c > 0 ? (double) totalTime.get() / c : 0;
        }
    }
}
