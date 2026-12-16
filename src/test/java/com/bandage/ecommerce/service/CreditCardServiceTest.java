package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.CreditCardRequest;
import com.bandage.ecommerce.dto.response.CreditCardResponse;
import com.bandage.ecommerce.entity.CreditCard;
import com.bandage.ecommerce.entity.User;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.CreditCardRepository;
import com.bandage.ecommerce.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.YearMonth;
import java.util.Optional;

import static com.bandage.ecommerce.support.TestFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditCardServiceTest {

    private static final long USER_ID = 1L;
    private static final long CARD_ID = 20L;

    @Mock private CreditCardRepository creditCardRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private CreditCardService creditCardService;

    private static CreditCardRequest request(Long id, String cardNo, YearMonth expiry) {
        CreditCardRequest request = new CreditCardRequest();
        request.setId(id);
        request.setCard_no(cardNo);
        request.setExpire_month(expiry.getMonthValue());
        request.setExpire_year(expiry.getYear());
        request.setName_on_card("Kart Sahibi");
        return request;
    }

    private void givenSaveReturnsArgument() {
        when(creditCardRepository.save(any(CreditCard.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((ApiException) t).getStatus();
    }

    // ---------- create ----------

    @Test
    void createStoresOnlyTheLastFourDigits() {
        when(userRepository.getReferenceById(USER_ID)).thenReturn(user(USER_ID));
        givenSaveReturnsArgument();

        CreditCardResponse response = creditCardService.createCard(USER_ID,
                request(null, "1111222233334321", validExpiry()));

        ArgumentCaptor<CreditCard> saved = ArgumentCaptor.forClass(CreditCard.class);
        verify(creditCardRepository).save(saved.capture());
        assertThat(saved.getValue().getCardLast4()).isEqualTo("4321");
        assertThat(response.getCard_last4()).isEqualTo("4321");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void createWithoutCardNumberReturns400(String cardNo) {
        assertThatThrownBy(() -> creditCardService.createCard(USER_ID, request(null, cardNo, validExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart numarası zorunludur")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(creditCardRepository, never()).save(any());
    }

    @Test
    void createWithExpiredDateReturns400() {
        assertThatThrownBy(() -> creditCardService.createCard(USER_ID,
                request(null, "1111222233334321", expiredExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kartın son kullanma tarihi geçmiş")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(creditCardRepository, never()).save(any());
    }

    // ---------- update ----------

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void updateWithoutCardNumberKeepsStoredLastFour(String cardNo) {
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.of(card(CARD_ID, user(USER_ID), "4242", validExpiry())));
        givenSaveReturnsArgument();

        CreditCardResponse response = creditCardService.updateCard(USER_ID, request(CARD_ID, cardNo, validExpiry()));

        assertThat(response.getCard_last4()).isEqualTo("4242");
    }

    @Test
    void updateWithNewCardNumberReplacesLastFour() {
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.of(card(CARD_ID, user(USER_ID), "4242", validExpiry())));
        givenSaveReturnsArgument();

        CreditCardResponse response = creditCardService.updateCard(USER_ID,
                request(CARD_ID, "5555666677778888", validExpiry()));

        assertThat(response.getCard_last4()).isEqualTo("8888");
    }

    @Test
    void updateWithExpiredDateReturns400AndLeavesCardUnchanged() {
        YearMonth originalExpiry = validExpiry();
        CreditCard card = card(CARD_ID, user(USER_ID), "4242", originalExpiry);
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.of(card));

        assertThatThrownBy(() -> creditCardService.updateCard(USER_ID,
                request(CARD_ID, "5555666677778888", expiredExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kartın son kullanma tarihi geçmiş")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));

        assertThat(card.getCardLast4()).isEqualTo("4242");
        assertThat(card.getExpireYear()).isEqualTo(originalExpiry.getYear());
        verify(creditCardRepository, never()).save(any());
    }

    @Test
    void updateOfAnotherUsersCardReturns404() {
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.of(card(CARD_ID, user(2L))));

        assertThatThrownBy(() -> creditCardService.updateCard(USER_ID, request(CARD_ID, null, validExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart bulunamadı veya size ait değil")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(creditCardRepository, never()).save(any());
    }

    @Test
    void updateOfMissingCardReturns404() {
        when(creditCardRepository.findById(CARD_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> creditCardService.updateCard(USER_ID, request(CARD_ID, null, validExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart bulunamadı veya size ait değil")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void updateCannotTellAnotherUsersCardFromAMissingOne() {
        long otherUsersCardId = 21L;
        long missingCardId = 22L;
        when(creditCardRepository.findById(otherUsersCardId)).thenReturn(Optional.of(card(otherUsersCardId, user(2L))));
        when(creditCardRepository.findById(missingCardId)).thenReturn(Optional.empty());

        Throwable otherUsersCard = catchThrowable(() ->
                creditCardService.updateCard(USER_ID, request(otherUsersCardId, null, validExpiry())));
        Throwable missingCard = catchThrowable(() ->
                creditCardService.updateCard(USER_ID, request(missingCardId, null, validExpiry())));

        assertThat(otherUsersCard).hasMessage(missingCard.getMessage());
        assertThat(statusOf(otherUsersCard)).isEqualTo(statusOf(missingCard));
    }

    @Test
    void updateWithoutIdReturns400() {
        assertThatThrownBy(() -> creditCardService.updateCard(USER_ID, request(null, null, validExpiry())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Güncelleme için id zorunludur")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    // ---------- delete ----------

    @Test
    void deleteOfAnotherUsersCardReturns404AndDeletesNothing() {
        when(creditCardRepository.existsByIdAndUserId(CARD_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> creditCardService.deleteCard(USER_ID, CARD_ID))
                .isInstanceOf(ApiException.class)
                .hasMessage("Kart bulunamadı veya size ait değil")
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));

        verify(creditCardRepository, never()).deleteById(anyLong());
    }
}
