package com.smart.product.service;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.smart.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
public class CatalogReadProtector {

    public <T> T execute(String resource, Supplier<T> loader) {
        try (Entry ignored = SphU.entry(resource)) {
            return loader.get();
        } catch (BlockException exception) {
            throw new BusinessException("CATALOG_READ_BUSY", "查询人数较多，请稍后重试", HttpStatus.TOO_MANY_REQUESTS);
        }
    }
}
