package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.CreateOrderRequest;
import com.bandage.ecommerce.dto.response.OrderResponse;
import com.bandage.ecommerce.entity.*;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    // Same shipping rule as the frontend's CreateOrderPage.
    private static final BigDecimal SHIPPING_COST = new BigDecimal("29.99");
    private static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("150");

    private final OrderRepository orderRepository;
    private final AddressRepository addressRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<OrderResponse> getUserOrders(Long userId) {
        return orderRepository.findByUserIdOrderByOrderDateDesc(userId).stream()
                .map(OrderResponse::from)
                .collect(Collectors.toList());
    }

    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        User user = userRepository.getReferenceById(userId);

        Address address = addressRepository.findById(request.getAddress_id())
                .orElseThrow(() -> new ApiException("Adres bulunamadı", HttpStatus.NOT_FOUND));

        if (!address.getUser().getId().equals(userId)) {
            throw new ApiException("Bu adres size ait değil", HttpStatus.FORBIDDEN);
        }

        // card_ccv is validated by CreateOrderRequest (@Pattern) and is never persisted or logged.
        if (YearMonth.of(request.getCard_expire_year(), request.getCard_expire_month())
                .isBefore(YearMonth.now(ZoneOffset.UTC))) {
            throw new ApiException("Kartın son kullanma tarihi geçmiş", HttpStatus.BAD_REQUEST);
        }

        // Only the last 4 digits of the card number are stored.
        String cardNo = request.getCard_no();
        Order order = Order.builder()
                .user(user)
                .address(address)
                .cardLast4(cardNo.substring(cardNo.length() - 4))
                .cardName(request.getCard_name())
                .cardExpireMonth(request.getCard_expire_month())
                .cardExpireYear(request.getCard_expire_year())
                .build();

        List<OrderItem> items = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (CreateOrderRequest.OrderProductItem item : request.getProducts()) {
            Product product = productRepository.findById(item.getProduct_id())
                    .orElseThrow(() -> new ApiException(
                            "Ürün bulunamadı: " + item.getProduct_id(), HttpStatus.NOT_FOUND));

            if (product.getStock() < item.getCount()) {
                throw new ApiException(
                        "\"" + product.getName() + "\" için yeterli stok yok (mevcut: " + product.getStock() + ")",
                        HttpStatus.CONFLICT);
            }

            // Decrement stock and bump sell count
            product.setStock(product.getStock() - item.getCount());
            product.setSellCount(product.getSellCount() + item.getCount());
            productRepository.save(product);

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .product(product)
                    .count(item.getCount())
                    .unitPrice(product.getPrice())
                    .detail(item.getDetail())
                    .build();

            items.add(orderItem);
            subtotal = subtotal.add(product.getPrice().multiply(BigDecimal.valueOf(item.getCount())));
        }

        BigDecimal total = (subtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0 ? subtotal : subtotal.add(SHIPPING_COST))
                .setScale(2, RoundingMode.HALF_UP);

        if (request.getPrice() != null && request.getPrice().compareTo(total) != 0) {
            log.warn("Client-sent order price differs from server total (userId={}, clientPrice={}, serverTotal={})",
                    userId, request.getPrice(), total);
        }

        order.setPrice(total);
        order.setItems(items);

        Order saved = orderRepository.save(order);
        return OrderResponse.from(saved);
    }
}