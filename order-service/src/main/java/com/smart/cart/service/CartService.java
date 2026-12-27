package com.smart.cart.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.cart.controller.request.AddCartItemRequest;
import com.smart.cart.controller.request.UpdateCartItemRequest;
import com.smart.cart.controller.response.CartAddResult;
import com.smart.cart.controller.response.CartItemResponse;
import com.smart.cart.controller.response.CartResponse;
import com.smart.cart.infrastructure.mapper.CartItemMapper;
import com.smart.cart.infrastructure.po.CartItemEntity;
import com.smart.product.api.ProductClient;
import com.smart.product.api.dto.SkuDTO;
import com.smart.order.service.RemoteCallExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CartService {

    private final CartItemMapper cartItemMapper;
    private final ProductClient productClient;
    private final RemoteCallExecutor remoteCallExecutor;

    public CartService(
            CartItemMapper cartItemMapper,
            ProductClient productClient,
            RemoteCallExecutor remoteCallExecutor
    ) {
        this.cartItemMapper = cartItemMapper;
        this.productClient = productClient;
        this.remoteCallExecutor = remoteCallExecutor;
    }

    @Transactional(rollbackFor = Exception.class)
    public CartResponse addItem(Long memberId, AddCartItemRequest request) {
        SkuDTO sku = getAvailableSku(request.skuId());
        CartItemEntity existing = findByMemberAndSku(memberId, request.skuId());
        if (existing != null) {
            existing.setQuantity(Math.min(99, existing.getQuantity() + request.quantity()));
            existing.setSelected(true);
            cartItemMapper.updateById(existing);
        } else {
            CartItemEntity entity = new CartItemEntity();
            entity.setId(IdWorker.getId());
            entity.setMemberId(memberId);
            entity.setSkuId(sku.id());
            entity.setSkuName(sku.skuName());
            entity.setSkuPrice(sku.price());
            entity.setImageUrl(sku.imageUrl());
            entity.setQuantity(request.quantity());
            entity.setSelected(true);
            entity.setVersion(0);
            cartItemMapper.insert(entity);
        }
        return getCart(memberId);
    }

    @Transactional(rollbackFor = Exception.class)
    public CartAddResult addItemOnce(Long memberId, AddCartItemRequest request) {
        if (findByMemberAndSku(memberId, request.skuId()) != null) {
            return new CartAddResult(false, getCart(memberId));
        }
        SkuDTO sku = getAvailableSku(request.skuId());
        CartItemEntity entity = new CartItemEntity();
        entity.setId(IdWorker.getId());
        entity.setMemberId(memberId);
        entity.setSkuId(sku.id());
        entity.setSkuName(sku.skuName());
        entity.setSkuPrice(sku.price());
        entity.setImageUrl(sku.imageUrl());
        entity.setQuantity(request.quantity());
        entity.setSelected(true);
        entity.setVersion(0);
        cartItemMapper.insert(entity);
        return new CartAddResult(true, getCart(memberId));
    }

    @Transactional(rollbackFor = Exception.class)
    public CartResponse updateItem(Long memberId, Long itemId, UpdateCartItemRequest request) {
        CartItemEntity entity = getOwnedItem(itemId, memberId);
        entity.setQuantity(request.quantity());
        entity.setSelected(request.selected());
        entity.setVersion(request.version());
        if (cartItemMapper.updateById(entity) == 0) {
            throw new BusinessException("CART_VERSION_CONFLICT", "购物车商品已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }
        return getCart(memberId);
    }

    @Transactional(rollbackFor = Exception.class)
    public CartResponse deleteItem(Long memberId, Long itemId) {
        getOwnedItem(itemId, memberId);
        cartItemMapper.deleteById(itemId);
        return getCart(memberId);
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long memberId) {
        List<CartItemResponse> items = cartItemMapper.selectList(
                        Wrappers.lambdaQuery(CartItemEntity.class)
                                .eq(CartItemEntity::getMemberId, memberId)
                                .orderByDesc(CartItemEntity::getCreatedAt)
                ).stream()
                .map(CartItemResponse::fromEntity)
                .toList();
        int totalQuantity = items.stream().mapToInt(CartItemResponse::quantity).sum();
        int selectedQuantity = items.stream()
                .filter(CartItemResponse::selected)
                .mapToInt(CartItemResponse::quantity)
                .sum();
        BigDecimal totalAmount = items.stream()
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal selectedAmount = items.stream()
                .filter(CartItemResponse::selected)
                .map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartResponse(items, totalQuantity, totalAmount, selectedQuantity, selectedAmount);
    }

    @Transactional(readOnly = true)
    public List<CartItemResponse> getSelectedForOrder(Long memberId) {
        return cartItemMapper.selectList(
                        Wrappers.lambdaQuery(CartItemEntity.class)
                                .eq(CartItemEntity::getMemberId, memberId)
                                .eq(CartItemEntity::getSelected, true)
                                .orderByAsc(CartItemEntity::getId)
                ).stream()
                .map(CartItemResponse::fromEntity)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeOrderedItems(Long memberId, List<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        cartItemMapper.delete(
                Wrappers.lambdaQuery(CartItemEntity.class)
                        .eq(CartItemEntity::getMemberId, memberId)
                        .in(CartItemEntity::getId, itemIds)
        );
    }

    private SkuDTO getAvailableSku(Long skuId) {
        SkuDTO sku = remoteCallExecutor.call(() -> productClient.getSku(skuId), "商品服务");
        if (!"ON_SHELF".equals(sku.spuStatus()) || !"ENABLED".equals(sku.status())) {
            throw new BusinessException("SKU_UNAVAILABLE", "该商品当前不可购买", HttpStatus.CONFLICT);
        }
        return sku;
    }

    private CartItemEntity findByMemberAndSku(Long memberId, Long skuId) {
        return cartItemMapper.selectOne(
                Wrappers.lambdaQuery(CartItemEntity.class)
                        .eq(CartItemEntity::getMemberId, memberId)
                        .eq(CartItemEntity::getSkuId, skuId)
        );
    }

    private CartItemEntity getOwnedItem(Long itemId, Long memberId) {
        CartItemEntity entity = cartItemMapper.selectOne(
                Wrappers.lambdaQuery(CartItemEntity.class)
                        .eq(CartItemEntity::getId, itemId)
                        .eq(CartItemEntity::getMemberId, memberId)
        );
        if (entity == null) {
            throw new BusinessException("CART_ITEM_NOT_FOUND", "购物车商品不存在", HttpStatus.NOT_FOUND);
        }
        return entity;
    }
}
