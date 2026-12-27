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
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductQueryService {

    private static final Set<String> PRODUCT_TERMS = Set.of(
            "商品", "产品", "spu", "sku", "华为", "苹果", "小米", "索尼", "联想", "膳魔师", "迪卡侬",
            "海尔", "海信", "美的", "格力", "李宁", "亿健", "兰蔻", "欧莱雅", "香奈儿", "迪奥",
            "雀巢", "意利", "良品铺子", "三只松鼠", "西湖", "武夷", "好孩子", "博格步", "乐高", "布鲁可",
            "手机", "电脑", "耳机", "电视", "冰箱", "空调", "跑鞋", "跑步机", "登山包", "面膜",
            "香水", "咖啡", "坚果", "茶叶", "推车", "积木"
    );
    private static final Set<String> DETAIL_TERMS = Set.of("详情", "规格", "多少钱", "价格", "售价", "值得买", "怎么样", "如何");
    private static final Set<String> LIST_TERMS = Set.of("有什么商品", "商品列表", "推荐商品", "商品推荐", "最新商品", "看看商品", "有哪些商品");
    private static final List<String> INTENT_PHRASES = List.of(
            "请告诉我", "帮我查一下", "帮我查", "我想知道", "我想了解", "我想查", "我要查", "帮我", "请",
            "查询", "查一下", "查看", "搜索", "找一下", "找找", "了解", "一下", "商品", "产品", "多少钱",
            "什么价格", "价格", "售价", "规格", "详情", "怎么样", "如何", "值得买吗", "值得买", "有没有",
            "有吗", "是否", "呢", "吗", "啊", "呀"
    );

    private final StorefrontProductClient storefrontProductClient;
    private final PromotionClient promotionClient;

    public ProductQueryService(StorefrontProductClient storefrontProductClient, PromotionClient promotionClient) {
        this.storefrontProductClient = storefrontProductClient;
        this.promotionClient = promotionClient;
    }

    public boolean isProductRelated(String text) {
        String normalized = text.toLowerCase();
        return PRODUCT_TERMS.stream().anyMatch(normalized::contains);
    }

    public boolean isDetailRequest(String text) {
        return DETAIL_TERMS.stream().anyMatch(text::contains);
    }

    public boolean isProductListRequest(String text) {
        return LIST_TERMS.stream().anyMatch(text::contains);
    }

    public String extractKeyword(String text) {
        String keyword = text;
        for (String phrase : INTENT_PHRASES) {
            keyword = keyword.replace(phrase, " ");
        }
        keyword = keyword.replaceAll("[？?。！!，,、]", " ").replaceAll("\\s+", " ").trim();
        return keyword.length() > 128 ? keyword.substring(0, 128) : keyword;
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
