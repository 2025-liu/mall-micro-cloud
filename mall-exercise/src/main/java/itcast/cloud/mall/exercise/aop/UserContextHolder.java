package itcast.cloud.mall.exercise.aop;

/**
 * 用户上下文持有者 - 用于存储当前用户和IP信息
 * @author Yjson
 * @date 2026/6/18
 */
public class UserContextHolder {
    private static final ThreadLocal<String> userHolder = new ThreadLocal<>();
    private static final ThreadLocal<String> ipHolder = new ThreadLocal<>();

    public static void setCurrentUser(String user) {
        userHolder.set(user);
    }

    public static String getCurrentUser() {
        return userHolder.get();
    }

    public static void setCurrentIp(String ip) {
        ipHolder.set(ip);
    }

    public static String getCurrentIp() {
        return ipHolder.get();
    }

    public static void clear() {
        userHolder.remove();
        ipHolder.remove();
    }
}