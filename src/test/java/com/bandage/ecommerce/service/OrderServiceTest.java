package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.CreateOrderRequest;
import com.bandage.ecommerce.dto.response.OrderResponse;
import com.bandage.ecommerce.entity.Address;
import com.bandage.ecommerce.entity.CreditCard;
import com.bandage.ecommerce.entity.Order;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.User;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.AddressRepository;
import com.bandage.ecommerce.repository.CreditCardRepository;
import com.bandage.ecommerce.repository.OrderRepository;
import com.bandage.ecommerce.repository.ProductRepository;
import com.bandage.ecommerce.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static com.bandage.ecommerce.support.TestFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final long USER_ID = 1L;
    private static final long OTHER_USER_ID = 2L;
    private static final long ADDRESS_ID = 10L;
    private static final long CARD_ID = 20L;

    @Mock private OrderRepository orderRepository;
    @Mock private AddressRepository addressRepository;
    @Mock private CreditCardRepository creditCardRepository;
    @Mock private ProductRepository productRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private OrderService orderService;

    private User user;

    @BeforeEach
    void setUp() {
        user = user(USER_ID);
        when(userRepository.getReferenceById(USER_ID)).thenReturn(user);
    }

    private void givenOwnAddress() {
        when(addressRepository.findById(ADDRESS_ID)).thenReturn(Optional.of(address(ADDRESS_ID, user)));
    }

    private void givenCard(CreditCard card) {
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.of(card));
    }

    /** The products returned by the locking load (SELECT ... FOR UPDATE), whatever ids are asked for. */
    private void givenProduct(Product... products) {
        when(productRepository.findAllByIdForUpdate(anyCollection())).thenReturn(List.of(products));
    }

    private void givenOrderSaveReturnsArgument() {
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** Address, valid own card and order saving: everything a successful order needs except products. */
    private void givenValidCheckout() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user));
        givenOrderSaveReturnsArgument();
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((ApiException) t).getStatus();
    }

    @Test
    void totalIsSumOfUnitPriceTimesCountPlusShipping() {
        givenValidCheckout();
        givenProduct(product(100L, "10.00", 10), product(101L, "5.50", 10));

        OrderResponse response = orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 2), line(101L, 3)));

        // 2 x 10.00 + 3 x 5.50 = 36.50, + 29.99 shipping
        assertThat(response.getPrice()).isEqualByComparingTo("66.49");
    }

    @Test
    void subtotalOf149_99AddsShipping() {
        givenValidCheckout();
        givenProduct(product(100L, "149.99", 5));

        OrderResponse response = orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1)));

        assertThat(response.getPrice()).isEqualByComparingTo("179.98");
    }

    @Test
    void subtotalOfExactly150HasFreeShipping() {
        givenValidCheckout();
        givenProduct(product(100L, "75.00", 5));

        OrderResponse response = orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 2)));

        assertThat(response.getPrice()).isEqualByComparingTo("150.00");
    }

    @Test
    void clientSentPriceIsIgnored() {
        givenValidCheckout();
        givenProduct(product(100L, "20.00", 5));
        CreateOrderRequest request = orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1));
        request.setPrice(new BigDecimal("0.01"));

        OrderResponse response = orderService.createOrder(USER_ID, request);

        assertThat(response.getPrice()).isEqualByComparingTo("49.99");
    }

    @Test
    void stockIsDecrementedAndSellCountIncreased() {
        givenValidCheckout();
        Product product = product(100L, "20.00", 5);
        givenProduct(product);

        orderService.createOrder(USER_ID, orderRequest(ADDRESS_ID, CARD_ID, line(100L, 2)));

        assertThat(product.getStock()).isEqualTo(3);
        assertThat(product.getSellCount()).isEqualTo(2);
    }

    @Test
    void insufficientStockReturns409AndSavesNothing() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user));
        givenProduct(product(100L, "20.00", 1));

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 2))))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));

        verify(productRepository, never()).save(any());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void unknownProductIdReturns404() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user));
        givenProduct(); // locking load finds nothing for id 999

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(999L, 1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("Ürün bulunamadı: 999")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(orderRepository, never()).save(any());
    }

    @Test
    void sameProductOnTwoLinesIsCheckedAgainstTheCombinedCount() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user));
        givenProduct(product(100L, "20.00", 5));

        // 3 + 3 = 6 > 5: the second line sees the stock left by the first one (2).
        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 3), line(100L, 3))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("mevcut: 2")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));

        verify(orderRepository, never()).save(any());
    }

    @Test
    void addressOfAnotherUserReturns404() {
        when(addressRepository.findById(ADDRESS_ID))
                .thenReturn(Optional.of(address(ADDRESS_ID, user(OTHER_USER_ID))));

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("Adres bulunamadı")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verifyNoInteractions(creditCardRepository, productRepository, orderRepository);
    }

    @Test
    void anotherUsersAddressCannotBeToldFromAMissingOne() {
        long missingAddressId = 11L;
        when(addressRepository.findById(ADDRESS_ID))
                .thenReturn(Optional.of(address(ADDRESS_ID, user(OTHER_USER_ID))));
        when(addressRepository.findById(missingAddressId)).thenReturn(Optional.empty());

        Throwable otherUsersAddress = catchThrowable(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))));
        Throwable missingAddress = catchThrowable(() -> orderService.createOrder(USER_ID,
                orderRequest(missingAddressId, CARD_ID, line(100L, 1))));

        assertThat(otherUsersAddress).hasMessage(missingAddress.getMessage());
        assertThat(statusOf(otherUsersAddress)).isEqualTo(statusOf(missingAddress));
    }

    @Test
    void missingCardReturns404() {
        givenOwnAddress();
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart bulunamadı")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verifyNoInteractions(productRepository, orderRepository);
    }

    @Test
    void cardOfAnotherUserReturns404() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user(OTHER_USER_ID)));

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart bulunamadı")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verifyNoInteractions(productRepository, orderRepository);
    }

    @Test
    void anotherUsersCardCannotBeToldFromAMissingOne() {
        long missingCardId = 21L;
        givenOwnAddress();
        givenCard(card(CARD_ID, user(OTHER_USER_ID)));
        when(creditCardRepository.findById(missingCardId)).thenReturn(Optional.empty());

        Throwable otherUsersCard = catchThrowable(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))));
        Throwable missingCard = catchThrowable(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, missingCardId, line(100L, 1))));

        assertThat(otherUsersCard).hasMessage(missingCard.getMessage());
        assertThat(statusOf(otherUsersCard)).isEqualTo(statusOf(missingCard));
    }

    @Test
    void expiredCardReturns400() {
        givenOwnAddress();
        givenCard(card(CARD_ID, user, "4242", expiredExpiry()));

        assertThatThrownBy(() -> orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kartın son kullanma tarihi geçmiş")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(productRepository, orderRepository);
    }

    @Test
    void savedCardValuesAreCopiedToTheOrder() {
        YearMonth expiry = validExpiry();
        CreditCard card = card(CARD_ID, user, "9876", expiry);
        givenOwnAddress();
        givenCard(card);
        givenOrderSaveReturnsArgument();
        givenProduct(product(100L, "20.00", 5));

        OrderResponse response = orderService.createOrder(USER_ID,
                orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1)));

        ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(saved.capture());
        assertThat(saved.getValue().getCardLast4()).isEqualTo("9876");
        assertThat(saved.getValue().getCardName()).isEqualTo(card.getNameOnCard());
        assertThat(saved.getValue().getCardExpireMonth()).isEqualTo(expiry.getMonthValue());
        assertThat(saved.getValue().getCardExpireYear()).isEqualTo(expiry.getYear());
        assertThat(response.getCard_last4()).isEqualTo("9876");
    }

    @Test
    void cvvIsNotStoredOnTheOrderOrReturned() throws IllegalAccessException {
        givenValidCheckout();
        givenProduct(product(100L, "20.00", 5));
        CreateOrderRequest request = orderRequest(ADDRESS_ID, CARD_ID, line(100L, 1));
        request.setCard_ccv("7319");

        OrderResponse response = orderService.createOrder(USER_ID, request);

        ArgumentCaptor<Order> saved = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(saved.capture());
        assertThat(stringFieldValues(saved.getValue())).doesNotContain("7319");
        assertThat(stringFieldValues(response)).doesNotContain("7319");
    }

    private static java.util.List<String> stringFieldValues(Object target) throws IllegalAccessException {
        java.util.List<String> values = new java.util.ArrayList<>();
        for (Field field : target.getClass().getDeclaredFields()) {
            if (field.getType() == String.class) {
                field.setAccessible(true);
                values.add((String) field.get(target));
            }
        }
        return values;
    }
}
