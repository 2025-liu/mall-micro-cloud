package itcast.cloud.mall.exercise.reflection;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * 数据权限代理
 * 练习重点: 动态代理 + 方法拦截 + 权限控制
 * @author Yjson
 * @date 2026/6/17 22:03
 */
public class DataPermissionProxy implements InvocationHandler {

    private Object target; // 被代理对象
    private String currentUser; // 当前用户

    public DataPermissionProxy(Object target, String currentUser) {
        this.target = target;
        this.currentUser = currentUser;
    }

    /**
     * 创建代理对象
     */
    @SuppressWarnings("unchecked")
    public static <T> T createProxy(T target, String currentUser) {
        return (T) Proxy.newProxyInstance(
                target.getClass().getClassLoader(),
                target.getClass().getInterfaces(),
                new DataPermissionProxy(target,currentUser)
        );
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // 【步骤1】前置处理:权限校验
        checkPermission(method);

        // 【步骤2】执行原方法
        Object result = method.invoke(target, args);

        // 【步骤3】后置处理:数据脱敏
        result = desensitizeData(result);

        return result;
    }

    /**
     * 权限校验
     */
    private void checkPermission(Method method) {
        // 检查方法上的权限注解
        PermissionRequired permission = method.getAnnotation(PermissionRequired.class);

        // 如果接口方法上没有注解，检查实现类方法
        if (permission == null) {
            try {
                Method targetMethod = target.getClass().getMethod(
                        method.getName(),
                        method.getParameterTypes()
                );
                permission = targetMethod.getAnnotation(PermissionRequired.class);
            } catch (NoSuchMethodException ignored) {
            }
        }

        if(permission != null) {
            String requiredRole = permission.role();

            // 模拟权限校验逻辑
            if (!hasPermission(currentUser, requiredRole)) {
                throw new SecurityException(
                        "用户[" + currentUser + "]没有[" + requiredRole + "]权限"
                );
            }
        }
    }

    /**
     * 模拟权限检查
     */
    private boolean hasPermission(String user, String role) {
        // 实际项目中从数据库或缓存查询用户权限
        // 这里简化为: admin用户拥有所有权限
        return "admin".equals(user) || "user".equals(role);
    }

    /**
     * 数据脱敏
     */
    private Object desensitizeData(Object data) {
        if (data == null) {
            return null;
        }

        // 只处理自定义对象，跳过基本类型和核心类
        Class<?> clazz = data.getClass();
        if (clazz.isPrimitive() || clazz.getName().startsWith("java.") || clazz.getName().startsWith("javax.")) {
            return data;
        }

        // 如果是列表,处理每个元素
        if (data instanceof List) {
            List<?> list = (List<?>) data;
            for (Object item : list) {
                desensitizeObject(item);
            }
        } else {
            desensitizeObject(data);
        }

        return data;
    }

    /**
     * 对象脱敏处理
     */
    private void desensitizeObject(Object obj) {
        if (obj == null) {
            return;
        }

        Class<?> clazz = obj.getClass();

        // 遍历所有字段
        for (Field field : getAllFields(clazz)) {
            try {
                field.setAccessible(true);

                // 检查脱敏注解
                Desensitize desensitize = field.getAnnotation(Desensitize.class);
                if (desensitize != null) {
                    Object value = field.get(obj);
                    if (value instanceof String) {
                        String maskedValue = maskString(
                                (String) value,
                                desensitize.type()
                        );
                        field.set(obj, maskedValue);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }


    /**
     * 获取类所有字段(包括父类)
     */
    private List<Field> getAllFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();
        while (clazz != null && clazz != Object.class) {
            for (Field field : clazz.getDeclaredFields()) {
                fields.add(field);
            }
            clazz = clazz.getSuperclass();
        }
        return fields;
    }

    /**
     * 字符串脱敏
     */
    private String maskString(String value, DesensitizeType type) {
        if (value == null || value.isEmpty()) {
            return value;
        }

        switch (type) {
            case PHONE:
                // 手机号: 138****1234
                if (value.length() >= 7) {
                    return value.substring(0, 3) + "****" +
                            value.substring(value.length() - 4);
                }
                break;

            case EMAIL:
                // 邮箱: t***@example.com
                int atIndex = value.indexOf('@');
                if (atIndex > 1) {
                    return value.charAt(0) + "***" + value.substring(atIndex);
                }
                break;

            case ID_CARD:
                // 身份证: 110***********1234
                if (value.length() >= 15) {
                    return value.substring(0, 3) + "***********" +
                            value.substring(value.length() - 4);
                }
                break;

            case NAME:
                // 姓名: 张**
                if (value.length() > 1) {
                    return value.charAt(0) + "**";
                }
                break;

            default:
                return value;
        }

        return value;
    }

    /**
     * 权限注解
     */
    @Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @Target(java.lang.annotation.ElementType.METHOD)
    public @interface PermissionRequired {
        String role() default "user";
    }

    /**
     * 脱敏注解
     */
    @Retention(java.lang.annotation.RetentionPolicy.RUNTIME)
    @Target(java.lang.annotation.ElementType.FIELD)
    public @interface Desensitize {
        DesensitizeType type();
    }

    /**
     * 脱敏类型
     */
    public enum DesensitizeType {
        PHONE,      // 手机号
        EMAIL,      // 邮箱
        ID_CARD,    // 身份证
        NAME,       // 姓名
        BANK_CARD   // 银行卡
    }

}
