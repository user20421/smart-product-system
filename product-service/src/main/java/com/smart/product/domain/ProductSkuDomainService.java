package com.smart.product.domain;

import com.smart.product.common.exception.BusinessException;
import com.smart.product.domain.model.SkuSpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class ProductSkuDomainService {

    public List<SkuSpec> normalizeSpecs(List<SkuSpec> specs) {
        Set<String> specNames = new HashSet<>();
        List<SkuSpec> normalizedSpecs = specs.stream()
                .map(spec -> new SkuSpec(spec.specName().trim(), spec.specValue().trim()))
                .sorted(Comparator.comparing(SkuSpec::specName).thenComparing(SkuSpec::specValue))
                .toList();

        for (SkuSpec spec : normalizedSpecs) {
            if (!specNames.add(spec.specName().toLowerCase(Locale.ROOT))) {
                throw new BusinessException(
                        "SKU_SPEC_NAME_DUPLICATED",
                        "同一SKU中规格名称不能重复：" + spec.specName(),
                        HttpStatus.BAD_REQUEST
                );
            }
        }
        return normalizedSpecs;
    }

    public String fingerprint(List<SkuSpec> specs) {
        String canonicalSpecs = specs.stream()
                .map(spec -> spec.specName() + "=" + spec.specValue())
                .collect(Collectors.joining("|"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalSpecs.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public String buildSkuName(String spuName, List<SkuSpec> specs) {
        return spuName + " " + specs.stream()
                .map(SkuSpec::specValue)
                .collect(Collectors.joining(" / "));
    }

    public void validatePrices(BigDecimal price, BigDecimal marketPrice) {
        if (marketPrice != null && marketPrice.compareTo(price) < 0) {
            throw new BusinessException(
                    "SKU_PRICE_INVALID",
                    "市场价不能低于销售价格",
                    HttpStatus.BAD_REQUEST
            );
        }
    }
}
