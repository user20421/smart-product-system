package com.smart.ai.chat.intent;

import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class GuideService {

    private static final Guide DEFAULT_GUIDE = new Guide(
            "目前可以帮你查询商品、最近订单或确认加购，其他操作请到商城页面处理。",
            "/storefront"
    );
    private static final Map<String, Guide> GUIDES = Map.of(
            "ORDER", new Guide("支付、取消、确认收货和售后请到“我的订单”处理。", "/orders"),
            "CART", new Guide("修改数量、删除商品或结算请到购物车页面处理。", "/cart"),
            "ADDRESS", new Guide("收货地址请在会员中心维护。", "/member/center"),
            "PROFILE", new Guide("会员资料请在会员中心查看和修改。", "/member/center"),
            "ADMIN", new Guide("后台管理请使用管理员账号进入管理后台。", "/admin")
    );

    public Guide resolve(String topic) {
        return GUIDES.getOrDefault(topic, DEFAULT_GUIDE);
    }

    public record Guide(String answer, String viewAllUrl) {
    }
}
