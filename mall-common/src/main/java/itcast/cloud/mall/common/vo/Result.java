package itcast.cloud.mall.common.vo;

import itcast.cloud.mall.common.constant.ResultCodeEnum;
import lombok.Data;

@Data
public class Result<T> {
    private Integer code;
    private String msg;
    private T data;

    /**
     * 构建统一的响应结果对象
     */
    private static <T> Result<T> build(Integer code, String msg, T data) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMsg(msg);
        result.setData(data);
        return result;
    }

    // 成功重载方法
    public static <T> Result<T> success() {
        return build(ResultCodeEnum.SUCCESS.getCode(), ResultCodeEnum.SUCCESS.getMsg(), null);
    }
    public static <T> Result<T> success(T data) {
        return build(ResultCodeEnum.SUCCESS.getCode(), ResultCodeEnum.SUCCESS.getMsg(), data);
    }
    // 失败重载
    public static <T> Result<T> fail(Integer code, String msg) {
        return build(code, msg, null);
    }
    public static <T> Result<T> fail(ResultCodeEnum enums) {
        return build(enums.getCode(), enums.getMsg(), null);
    }
}