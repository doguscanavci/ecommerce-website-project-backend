package com.bandage.ecommerce.service;

import com.bandage.ecommerce.PostgresContainerConfig;
import com.bandage.ecommerce.entity.Address;
import com.bandage.ecommerce.entity.Category;
import com.bandage.ecommerce.entity.CreditCard;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.Role;
import com.bandage.ecommerce.entity.User;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.AddressRepository;
import com.bandage.ecommerce.repository.CategoryRepository;
import com.bandage.ecommerce.repository.CreditCardRepository;
import com.bandage.ecommerce.repository.ProductRepository;
import com.bandage.ecommerce.repository.RoleRepository;
import com.bandage.ecommerce.repository.UserRepository;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.bandage.ecommerce.support.TestFixtures.line;
import static com.bandage.ecommerce.support.TestFixtures.orderRequest;
import static com.bandage.ecommerce.support.TestFixtures.validExpiry;

/**
 * Concurrent orders for the same product must never sell more than its stock.
 * Each test creates its own user, address, card, category and product (stock 5) and deletes them afterwards.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresContainerConfig.class)
class OrderConcurrencyIntegrationTest {

    private static final int INITIAL_STOCK = 5;

    @Autowired private OrderService orderService;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AddressRepository addressRepository;
    @Autowired private CreditCardRepository creditCardRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long userId;
    private Long addressId;
    private Long cardId;
    private Long categoryId;
    private Long productId;

    @BeforeEach
    void createTestData() {
        String suffix = UUID.randomUUID().toString();
        Role customer = roleRepository.findByCode("customer").orElseThrow();

        User user = userRepository.save(User.builder()
                .name("Concurrency Test")
                .email("concurrency-" + suffix + "@example.com")
                .password("not-used")
                .role(customer)
                .build());
        userId = user.getId();

        addressId = addressRepository.save(Address.builder()
                .title("Ev").name("Ad").surname("Soyad").phone("05000000000")
                .city("İstanbul").district("Kadıköy").neighborhood("Moda")
                .user(user)
                .build()).getId();

        YearMonth expiry = validExpiry();
        cardId = creditCardRepository.save(CreditCard.builder()
                .cardLast4("4242")
                .nameOnCard("Kart Sahibi")
                .expireMonth(expiry.getMonthValue())
                .expireYear(expiry.getYear())
                .user(user)
                .build()).getId();

        Category category = categoryRepository.save(Category.builder()
                .title("Concurrency " + suffix).img("test.png").gender("k")
                .build());
        categoryId = category.getId();

        productId = productRepository.save(Product.builder()
                .name("Concurrency product " + suffix)
                .price(new BigDecimal("10.00"))
                .stock(INITIAL_STOCK)
                .category(category)
                .build()).getId();
    }

    @AfterEach
    void deleteTestData() {
        jdbcTemplate.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE user_id = ?)", userId);
        jdbcTemplate.update("DELETE FROM orders WHERE user_id = ?", userId);
        jdbcTemplate.update("DELETE FROM credit_cards WHERE id = ?", cardId);
        jdbcTemplate.update("DELETE FROM addresses WHERE id = ?", addressId);
        jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
    }

    @Test
    void twoSimultaneousOrdersForTheWholeStockOnlyOneSucceeds() throws Exception {
        Outcomes outcomes = placeOrdersConcurrently(2, 5);

        assertNoOverselling(outcomes, 1, 1);
    }

    @Test
    void eightSimultaneousSingleItemOrdersSellExactlyTheStock() throws Exception {
        Outcomes outcomes = placeOrdersConcurrently(8, 1);

        assertNoOverselling(outcomes, 5, 3);
    }

    // ---------- helpers ----------

    private record Outcomes(int successes, int conflicts, List<String> unexpected) {
    }

    /** Starts all orders at the same moment (start gate) and sorts the results. */
    private Outcomes placeOrdersConcurrently(int threads, int countPerOrder) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Object> task = () -> {
                    ready.countDown();
                    start.await();
                    return orderService.createOrder(userId, orderRequest(addressId, cardId, line(productId, countPerOrder)));
                };
                futures.add(executor.submit(task));
            }
            ready.await(10, TimeUnit.SECONDS);
            start.countDown();

            int successes = 0;
            int conflicts = 0;
            List<String> unexpected = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(30, TimeUnit.SECONDS);
                    successes++;
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof ApiException api && api.getStatus() == HttpStatus.CONFLICT) {
                        conflicts++;
                    } else {
                        unexpected.add(cause.getClass().getName() + ": " + cause.getMessage());
                    }
                }
            }
            return new Outcomes(successes, conflicts, unexpected);
        } finally {
            executor.shutdownNow();
        }
    }

    /** Checks the outcomes and the database together, so a failure shows every mismatch at once. */
    private void assertNoOverselling(Outcomes outcomes, int expectedSuccesses, int expectedConflicts) {
        Integer stock = jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE id = ?", Integer.class, productId);
        Integer soldItems = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(count), 0) FROM order_items WHERE product_id = ?", Integer.class, productId);
        Integer orders = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM orders WHERE user_id = ?", Integer.class, userId);

        SoftAssertions softly = new SoftAssertions();
        softly.assertThat(outcomes.unexpected()).as("unexpected exceptions").isEmpty();
        softly.assertThat(outcomes.successes()).as("successful orders").isEqualTo(expectedSuccesses);
        softly.assertThat(outcomes.conflicts()).as("409 CONFLICT responses").isEqualTo(expectedConflicts);
        softly.assertThat(soldItems).as("SUM(order_items.count): items sold for a stock of %d", INITIAL_STOCK)
                .isEqualTo(INITIAL_STOCK);
        softly.assertThat(stock).as("products.stock").isZero();
        softly.assertThat(orders).as("orders in the database").isEqualTo(outcomes.successes());
        softly.assertAll();
    }
}
