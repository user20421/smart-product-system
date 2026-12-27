package com.smart.ai.tool;

import com.smart.common.api.PageResponse;
import com.smart.product.api.PromotionClient;
import com.smart.product.api.StorefrontProductClient;
import com.smart.product.api.dto.ProductSearchDTO;
import com.smart.product.api.dto.PromotionProductDTO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductQueryService {

    private final StorefrontProductClient storefrontProductClient;
    private final PromotionClient promotionClient;

    public ProductQueryService(StorefrontProductClient storefrontProductClient, PromotionClient promotionClient) {
        this.storefrontProductClient = storefrontProductClient;
        this.promotionClient = promotionClient;
    }

    public ProductSearchResult search(String keyword) {
        String normalized = normalizeKeyword(keyword);
        PageResponse<ProductSearchDTO> page = storefrontProductClient.search(
                1, 5, normalized, null, null, null, null, null, null
        ).data();
        if (page.total() == 0 && !normalized.isBlank()) {
            String alternative = normalizeSpacedKeyword(normalized);
            if (!alternative.equals(normalized)) {
                page = storefrontProductClient.search(
                        1, 5, alternative, null, null, null, null, null, null
                ).data();
            }
        }
        return new ProductSearchResult(page.records(), page.total());
    }

    public ProductSearchResult getById(Long productId) {
        ProductSearchDTO product = storefrontProductClient.getById(productId).data();
        return new ProductSearchResult(List.of(product), 1);
    }

    public String formatAnswer(List<ProductSearchDTO> products, long total, boolean detail) {
        if (products.isEmpty()) {
            return "没有找到匹配的商品，可以换个商品名称或编号试试。";
        }
        Map<Long, PromotionProductDTO> promotions = currentPromotions(products);
        if (detail && products.size() == 1) {
            ProductSearchDTO product = products.get(0);
            PriceView price = priceView(product, promotions.get(product.id()));
            return product.name() + "的" + price.label() + "为" + formatPrice(price.minPrice(), price.maxPrice())
                    + "，分类是" + product.categoryName() + "，品牌是" + product.brandName()
                    + "，共有" + product.skus().size() + "个可选规格。";
        }
        StringBuilder answer = new StringBuilder("找到").append(total).append("件相关商品");
        if (total > products.size()) {
            answer.append("，先展示").append(products.size()).append("件");
        }
        answer.append("：");
        for (ProductSearchDTO product : products) {
            PriceView price = priceView(product, promotions.get(product.id()));
            answer.append("\n- ").append(product.name()).append("（")
                    .append(price.label()).append("：")
                    .append(formatPrice(price.minPrice(), price.maxPrice())).append("）");
        }
        return answer.toString();
    }

    private Map<Long, PromotionProductDTO> currentPromotions(List<ProductSearchDTO> products) {
        try {
            return promotionClient.getCurrentPromotion().data().products().stream()
                    .filter(promotion -> products.stream().anyMatch(product -> product.id().equals(promotion.id())))
                    .collect(Collectors.toMap(PromotionProductDTO::id, Function.identity()));
        } catch (RuntimeException exception) {
            return Map.of();
        }
    }

    private PriceView priceView(ProductSearchDTO product, PromotionProductDTO promotion) {
        if (promotion != null) {
            return new PriceView(promotion.minPromotionPrice(), promotion.maxPromotionPrice(), "活动价");
        }
        return new PriceView(product.minPrice(), product.maxPrice(), "价格");
    }

    private String formatPrice(BigDecimal minPrice, BigDecimal maxPrice) {
        if (minPrice.compareTo(maxPrice) == 0) {
            return "¥" + minPrice.setScale(2);
        }
        return "¥" + minPrice.setScale(2) + " - ¥" + maxPrice.setScale(2);
    }

    private String normalizeKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    private String normalizeSpacedKeyword(String keyword) {
        return keyword.replaceAll("(?<=[\\p{IsHan}])(?=[A-Za-z])", " ")
                .replaceAll("(?<=[A-Za-z])(?=[0-9])", " ");
    }

    public record ProductSearchResult(List<ProductSearchDTO> products, long total) {
    }

    private record PriceView(BigDecimal minPrice, BigDecimal maxPrice, String label) {
    }
}
