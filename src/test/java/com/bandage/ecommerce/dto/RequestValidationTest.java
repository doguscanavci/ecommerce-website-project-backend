package com.bandage.ecommerce.dto;

import com.bandage.ecommerce.dto.request.CreateOrderRequest;
import com.bandage.ecommerce.dto.request.CreditCardRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.bandage.ecommerce.support.TestFixtures.line;
import static com.bandage.ecommerce.support.TestFixtures.orderRequest;
import static org.assertj.core.api.Assertions.assertThat;

class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    /** Property paths of all violations, e.g. "card_no" or "products[0].count". */
    private static <T> Set<String> violatedFields(T bean) {
        Set<ConstraintViolation<T>> violations = validator.validate(bean);
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    // ---------- CreditCardRequest ----------

    private static CreditCardRequest validCard() {
        CreditCardRequest request = new CreditCardRequest();
        request.setCard_no("1111222233334444");
        request.setExpire_month(12);
        request.setExpire_year(2030);
        request.setName_on_card("Kart Sahibi");
        return request;
    }

    @Test
    void validCardRequestHasNoViolations() {
        assertThat(violatedFields(validCard())).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "1111222233334444")
    void cardNumberMayBe16DigitsEmptyOrMissing(String cardNo) {
        CreditCardRequest request = validCard();
        request.setCard_no(cardNo);

        assertThat(violatedFields(request)).doesNotContain("card_no");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "111122223333444", "11112222333344445", "1111-2222-3333-4444", "abcdabcdabcdabcd", " "})
    void cardNumberThatIsNot16DigitsIsRejected(String cardNo) {
        CreditCardRequest request = validCard();
        request.setCard_no(cardNo);

        assertThat(violatedFields(request)).contains("card_no");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 12})
    void expireMonthWithinRangeIsAccepted(int month) {
        CreditCardRequest request = validCard();
        request.setExpire_month(month);

        assertThat(violatedFields(request)).doesNotContain("expire_month");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 13})
    void expireMonthOutOfRangeIsRejected(int month) {
        CreditCardRequest request = validCard();
        request.setExpire_month(month);

        assertThat(violatedFields(request)).contains("expire_month");
    }

    @ParameterizedTest
    @ValueSource(ints = {2000, 2100})
    void expireYearWithinRangeIsAccepted(int year) {
        CreditCardRequest request = validCard();
        request.setExpire_year(year);

        assertThat(violatedFields(request)).doesNotContain("expire_year");
    }

    @ParameterizedTest
    @ValueSource(ints = {1999, 2101, 28})
    void expireYearOutOfRangeIsRejected(int year) {
        CreditCardRequest request = validCard();
        request.setExpire_year(year);

        assertThat(violatedFields(request)).contains("expire_year");
    }

    // ---------- CreateOrderRequest ----------

    private static CreateOrderRequest validOrder() {
        return orderRequest(1L, 2L, line(3L, 1));
    }

    @Test
    void validOrderRequestHasNoViolations() {
        assertThat(violatedFields(validOrder())).isEmpty();
    }

    @Test
    void cardIdIsRequired() {
        CreateOrderRequest request = validOrder();
        request.setCard_id(null);

        assertThat(violatedFields(request)).contains("card_id");
    }

    @ParameterizedTest
    @ValueSource(strings = {"012", "123", "1234"})
    void cvvOfThreeOrFourDigitsIsAccepted(String cvv) {
        CreateOrderRequest request = validOrder();
        request.setCard_ccv(cvv);

        assertThat(violatedFields(request)).doesNotContain("card_ccv");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"12", "12345", "abc", "12a"})
    void cvvThatIsNotThreeOrFourDigitsIsRejected(String cvv) {
        CreateOrderRequest request = validOrder();
        request.setCard_ccv(cvv);

        assertThat(violatedFields(request)).contains("card_ccv");
    }

    @Test
    void productsMustNotBeEmpty() {
        CreateOrderRequest request = validOrder();
        request.setProducts(new ArrayList<>());

        assertThat(violatedFields(request)).contains("products");
    }

    @Test
    void productCountMustBeAtLeastOne() {
        CreateOrderRequest request = validOrder();
        request.setProducts(new ArrayList<>(List.of(line(3L, 0))));

        assertThat(violatedFields(request)).contains("products[0].count");
    }
}
