package com.smart.order.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.security.InternalServiceSecurity;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.atomic.AtomicBoolean;

public final class InventoryStubServer implements AutoCloseable {

    private final HttpServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, List<InventoryReserveRequest>> reservations = new ConcurrentHashMap<>();
    private final Set<String> deductedOrders = new CopyOnWriteArraySet<>();
    private final List<InventoryReserveRequest> reserveRequests = new CopyOnWriteArrayList<>();
    private final List<String> releasedOrders = new CopyOnWriteArrayList<>();
    private final List<String> deductionRequests = new CopyOnWriteArrayList<>();
    private final List<InventoryRestockRequest> restockRequests = new CopyOnWriteArrayList<>();
    private final AtomicBoolean failReservations = new AtomicBoolean();
    private final AtomicBoolean failReleases = new AtomicBoolean();
    private final AtomicBoolean failRestocks = new AtomicBoolean();

    public InventoryStubServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/api/internal/inventory/reservations", this::handle);
            server.createContext("/api/internal/inventory/restocks", this::handle);
            server.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot start inventory contract stub", exception);
        }
    }

    public String getUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        reservations.clear();
        deductedOrders.clear();
        reserveRequests.clear();
        releasedOrders.clear();
        deductionRequests.clear();
        restockRequests.clear();
        failReservations.set(false);
        failReleases.set(false);
        failRestocks.set(false);
    }

    public void setFailRestocks(boolean fail) {
        failRestocks.set(fail);
    }

    public void setFailReservations(boolean fail) {
        failReservations.set(fail);
    }

    public void setFailReleases(boolean fail) {
        failReleases.set(fail);
    }

    public long reservationCount(String orderNo) {
        return reservations.getOrDefault(orderNo, List.of()).size();
    }

    public void addReservation(InventoryReserveRequest request) {
        reserveRequests.add(request);
        reservations.compute(request.orderNo(), (orderNo, existing) -> {
            List<InventoryReserveRequest> items = existing == null ? new ArrayList<>() : existing;
            items.add(request);
            return items;
        });
    }

    public long reserveCount() {
        return reserveRequests.size();
    }

    public long releaseCount(String orderNo) {
        return releasedOrders.stream().filter(orderNo::equals).count();
    }

    public long deductCount(String orderNo) {
        return deductionRequests.stream().filter(orderNo::equals).count();
    }

    public long restockCount(String afterSaleNo) {
        return restockRequests.stream().filter(request -> request.afterSaleNo().equals(afterSaleNo)).count();
    }

    public long restockQuantity(String orderNo) {
        return restockRequests.stream()
                .filter(request -> request.orderNo().equals(orderNo))
                .mapToLong(InventoryRestockRequest::quantity)
                .sum();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"integration-internal-token".equals(exchange.getRequestHeaders().getFirst(InternalServiceSecurity.TOKEN_HEADER))
                    || !"order-service".equals(exchange.getRequestHeaders().getFirst(InternalServiceSecurity.SERVICE_HEADER))) {
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if ("POST".equals(method) && path.endsWith("/restocks")) {
                restock(exchange);
            } else if ("POST".equals(method) && path.endsWith("/reservations")) {
                reserve(exchange);
            } else if ("DELETE".equals(method) && path.startsWith("/api/internal/inventory/reservations/")) {
                String orderNo = path.substring("/api/internal/inventory/reservations/".length());
                if (failReleases.get()) {
                    exchange.sendResponseHeaders(503, -1);
                } else {
                    reservations.remove(orderNo);
                    releasedOrders.add(orderNo);
                    exchange.sendResponseHeaders(200, -1);
                }
            } else if ("POST".equals(method) && path.endsWith("/deduction")) {
                String orderNo = path.substring(
                        "/api/internal/inventory/reservations/".length(),
                        path.length() - "/deduction".length()
                );
                deductionRequests.add(orderNo);
                if (reservations.remove(orderNo) != null) {
                    deductedOrders.add(orderNo);
                    exchange.sendResponseHeaders(200, -1);
                } else if (deductedOrders.contains(orderNo)) {
                    exchange.sendResponseHeaders(200, -1);
                } else {
                    exchange.sendResponseHeaders(409, -1);
                }
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
        }
    }

    private void restock(HttpExchange exchange) throws IOException {
        if (failRestocks.get()) {
            exchange.sendResponseHeaders(503, -1);
            return;
        }
        InventoryRestockRequest request = objectMapper.readValue(exchange.getRequestBody(), InventoryRestockRequest.class);
        boolean exists = restockRequests.stream().anyMatch(item ->
                item.afterSaleNo().equals(request.afterSaleNo()) && item.skuId().equals(request.skuId())
        );
        if (!exists) {
            restockRequests.add(request);
        }
        exchange.sendResponseHeaders(200, -1);
    }

    private void reserve(HttpExchange exchange) throws IOException {
        InventoryReserveRequest request = objectMapper.readValue(exchange.getRequestBody(), InventoryReserveRequest.class);
        reserveRequests.add(request);
        if (failReservations.get()) {
            exchange.sendResponseHeaders(503, -1);
            return;
        }
        reservations.compute(request.orderNo(), (orderNo, existing) -> {
            List<InventoryReserveRequest> items = existing == null ? new ArrayList<>() : existing;
            for (InventoryReserveRequest item : items) {
                if (item.skuId().equals(request.skuId())) {
                    if (!item.quantity().equals(request.quantity())) {
                        throw new IllegalArgumentException("Conflicting reservation");
                    }
                    return items;
                }
            }
            items.add(request);
            return items;
        });
        exchange.sendResponseHeaders(200, -1);
    }
}
