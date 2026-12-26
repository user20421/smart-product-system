package com.smart.product.domain;

import com.smart.product.common.exception.BusinessException;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.infrastructure.po.BrandEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class BrandDomainService {

    public BrandEntity createBrand(
            Long id,
            String name,
            String englishName,
            String logoUrl,
            String firstLetter,
            String description,
            Integer sort,
            BrandStatus status
    ) {
        validateFirstLetter(englishName, firstLetter);

        BrandEntity entity = new BrandEntity();
        entity.setId(id);
        entity.setName(name);
        entity.setEnglishName(englishName);
        entity.setLogoUrl(logoUrl);
        entity.setFirstLetter(firstLetter);
        entity.setDescription(description);
        entity.setSort(sort);
        entity.setStatus(status);
        entity.setVersion(0);
        entity.setDeleted(0);
        return entity;
    }

    public void validateFirstLetter(String englishName, String firstLetter) {
        String expectedLetter = englishName.substring(0, 1).toUpperCase();
        if (!firstLetter.equals(expectedLetter)) {
            throw new BusinessException(
                    "BRAND_FIRST_LETTER_MISMATCH",
                    "品牌首字母应与英文品牌名首字母一致",
                    HttpStatus.BAD_REQUEST
            );
        }
    }
}
