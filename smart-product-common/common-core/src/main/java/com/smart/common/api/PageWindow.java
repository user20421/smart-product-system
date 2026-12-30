package com.smart.common.api;

import com.smart.common.exception.BusinessException;
import org.springframework.http.HttpStatus;

public final class PageWindow {

    public static final int PUBLIC_MAX_RESULTS = 10_000;
    public static final int ADMIN_MAX_RESULTS = 100_000;

    private PageWindow() {
    }

    public static long validate(long pageNum, long pageSize, long maxResults) {
        if (pageNum < 1 || pageSize < 1 || pageSize > 100) {
            throw new BusinessException("PAGE_SIZE_INVALID", "分页参数不合法", HttpStatus.BAD_REQUEST);
        }
        try {
            long offset = Math.multiplyExact(pageNum - 1, pageSize);
            long end = Math.addExact(offset, pageSize);
            if (end > maxResults) {
                throw new BusinessException("PAGE_TOO_DEEP", "访问页码过深，请缩小筛选范围", HttpStatus.BAD_REQUEST);
            }
            return offset;
        } catch (ArithmeticException exception) {
            throw new BusinessException("PAGE_TOO_DEEP", "访问页码过深，请缩小筛选范围", HttpStatus.BAD_REQUEST);
        }
    }
}
