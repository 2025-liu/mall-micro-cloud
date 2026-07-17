package itcast.cloud.mall.exercise.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 权限控制切面
 * 练习重点: @Before前置通知 + 权限校验
 * @author Yjson
 * @date 2026/6/19 16:33
 */
@Slf4j
@Aspect
@Component
public class PermissionAspect {


    /**
     * 前置通知: 权限校验
     */
    @Before("@annotation(requirePermission)")
    public void checkPermission(JoinPoint joinPoint, RequirePermission requirePermission) {
        // 【步骤1】获取所需权限
        String[] permissions = requirePermission.value();
        RequirePermission.Logical logical = requirePermission.logical();

        // 【步骤2】获取当前用户权限
        Set<String> userPermissions = getCurrentUserPermissions();

        // 【步骤3】权限校验
        boolean hasPermission = false;

        if(logical == RequirePermission.Logical.AND){
            // 必须拥有所有权限
            hasPermission =userPermissions.containsAll(Arrays.asList(permissions));
        }else{
            // 拥有任意一个权限即可
            hasPermission = Arrays.stream(permissions)
                    .anyMatch(userPermissions::contains);
        }


        // 【步骤4】无权限则抛出异常
        if(!hasPermission){
            String methodInfo = getMethodInfo(joinPoint);
            log.warn("权限不足: 用户权限{}, 所需权限{}", userPermissions, permissions);

            throw new PermissionDeniedException(
                    "没有访问权限: " + methodInfo
            );
        }

        log.debug("权限校验通过: {}", getMethodInfo(joinPoint));
    }

    /**
     * 角色校验
     */
    @Before("@annotation(requireRole)")
    public void checkRole(JoinPoint joinPoint, RequireRole requireRole) {
        // 获取所需角色
        String[] roles = requireRole.value();
        RequireRole.Logical logical = requireRole.logical();

        // 获取当前用户角色
        Set<String> userRoles = getCurrentUserRoles();

        // 角色校验
        boolean hasRole = false;

        if(logical == RequireRole.Logical.AND){
            hasRole = userRoles.containsAll(Arrays.asList(roles));
        }else{
            hasRole = Arrays.stream(roles).anyMatch(userRoles::contains);
        }

        if (!hasRole) {
            String methodInfo = getMethodInfo(joinPoint);
            log.warn("角色不足: 用户角色{}, 所需角色{}", userRoles, roles);

            throw new PermissionDeniedException(
                    "角色权限不足: " + methodInfo
            );
        }

        log.debug("角色校验通过: {}", getMethodInfo(joinPoint));

    }

    /**
     * 获取当前用户权限
     */
    private Set<String> getCurrentUserPermissions() {
        // 实际项目中从SecurityContext或数据库获取
        return SecurityContext.getCurrentUserPermissions();
    }

    /**
     * 获取当前用户角色
     */
    private Set<String> getCurrentUserRoles() {
        // 实际项目中从SecurityContext或数据库获取
        return SecurityContext.getCurrentUserRoles();
    }

    /**
     * 获取方法信息
     */
    private String getMethodInfo(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String className = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = signature.getName();
        return className + "." + methodName;
    }
}
