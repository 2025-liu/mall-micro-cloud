package itcast.cloud.mall.exercise.aop;

/**
 * 权限拒绝异常
 * @author Yjson
 * @date 2026/6/19 16:31
 */
public class PermissionDeniedException extends RuntimeException {
    public PermissionDeniedException(String message) {
        super(message);
    }
}
