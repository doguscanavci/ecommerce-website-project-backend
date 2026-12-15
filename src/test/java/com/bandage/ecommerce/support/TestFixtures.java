package com.bandage.ecommerce.support;

import com.bandage.ecommerce.dto.request.CreateOrderRequest;
import com.bandage.ecommerce.entity.Address;
import com.bandage.ecommerce.entity.CreditCard;
import com.bandage.ecommerce.entity.Order;
import com.bandage.ecommerce.entity.OrderItem;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.User;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** Small builders for entities and requests used by the unit tests. */
public final class TestFixtures {

    private TestFixtures() {
    }

    /** An expiry safely in the future (one year ahead), independent of the current date. */
    public static YearMonth validExpiry() {
        return YearMonth.now(ZoneOffset.UTC).plusYears(1);
    }

    /** An expiry safely in the past: two months back, so a UTC month change during the test cannot flip it. */
    public static YearMonth expiredExpiry() {
        return YearMonth.now(ZoneOffset.UTC).minusMonths(2);
    }

    public static User user(long id) {
        return User.builder()
                .id(id)
                .name("User " + id)
                .email("user" + id + "@example.com")
                .password("hashed")
                .build();
    }

    public static Address address(long id, User owner) {
        return Address.builder()
                .id(id)
                .title("Ev")
                .name("Ad")
                .surname("Soyad")
                .phone("05000000000")
                .city("İstanbul")
                .district("Kadıköy")
                .neighborhood("Moda")
                .user(owner)
                .build();
    }

    public static CreditCard card(long id, User owner, String last4, YearMonth expiry) {
        return CreditCard.builder()
                .id(id)
                .cardLast4(last4)
                .nameOnCard("Kart Sahibi")
                .expireMonth(expiry.getMonthValue())
                .expireYear(expiry.getYear())
                .user(owner)
                .build();
    }

    public static CreditCard card(long id, User owner) {
        return card(id, owner, "4242", validExpiry());
    }

    public static Product product(long id, String price, int stock) {
        return Product.builder()
                .id(id)
                .name("Product " + id)
                .price(new BigDecimal(price))
                .stock(stock)
                .build();
    }

    public static OrderItem orderItem(Order order, Product product, int count) {
        return OrderItem.builder()
                .order(order)
                .product(product)
                .count(count)
                .unitPrice(product.getPrice())
                .build();
    }

    public static CreateOrderRequest.OrderProductItem line(long productId, int count) {
        CreateOrderRequest.OrderProductItem item = new CreateOrderRequest.OrderProductItem();
        item.setProduct_id(productId);
        item.setCount(count);
        return item;
    }

    public static CreateOrderRequest orderRequest(long addressId, long cardId,
                                                  CreateOrderRequest.OrderProductItem... lines) {
        CreateOrderRequest request = new CreateOrderRequest();
        request.setAddress_id(addressId);
        request.setCard_id(cardId);
        request.setCard_ccv("123");
        request.setProducts(new ArrayList<>(List.of(lines)));
        return request;
    }
}
