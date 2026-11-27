package com.lianpayhub.domain.ai;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class AiPointAmount {
    public static final int SCALE = 6;
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE);

    private AiPointAmount() {}

    public static BigDecimal require(BigDecimal value) {
        if (value == null) throw new BusinessException(ErrorCode.BAD_REQUEST, "点数不能为空");
        try {
            BigDecimal normalized = value.setScale(SCALE, RoundingMode.UNNECESSARY);
            if (normalized.precision() - normalized.scale() > 18)
                throw new BusinessException(ErrorCode.BAD_REQUEST, "点数超出允许范围");
            return normalized;
        } catch (ArithmeticException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "点数最多保留 6 位小数");
        }
    }

    public static BigDecimal charge(BigDecimal value) {
        if (value == null || value.signum() < 0)
            throw new BusinessException(ErrorCode.BAD_REQUEST, "AI 计费金额无效");
        return require(value.setScale(SCALE, RoundingMode.CEILING));
    }
}
