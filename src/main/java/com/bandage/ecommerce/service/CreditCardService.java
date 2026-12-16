package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.CreditCardRequest;
import com.bandage.ecommerce.dto.response.CreditCardResponse;
import com.bandage.ecommerce.entity.CreditCard;
import com.bandage.ecommerce.entity.User;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.CreditCardRepository;
import com.bandage.ecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CreditCardService {

    private final CreditCardRepository creditCardRepository;
    private final UserRepository userRepository;

    public List<CreditCardResponse> getUserCards(Long userId) {
        return creditCardRepository.findByUserId(userId).stream()
                .map(CreditCardResponse::from)
                .collect(Collectors.toList());
    }

    @Transactional
    public CreditCardResponse createCard(Long userId, CreditCardRequest request) {
        if (request.getCard_no() == null || request.getCard_no().isBlank()) {
            throw new ApiException("Kart numarası zorunludur", HttpStatus.BAD_REQUEST);
        }
        validateNotExpired(request.getExpire_month(), request.getExpire_year());

        User user = userRepository.getReferenceById(userId);

        CreditCard card = CreditCard.builder()
                .cardLast4(lastFour(request.getCard_no()))
                .expireMonth(request.getExpire_month())
                .expireYear(request.getExpire_year())
                .nameOnCard(request.getName_on_card())
                .user(user)
                .build();

        return CreditCardResponse.from(creditCardRepository.save(card));
    }

    @Transactional
    public CreditCardResponse updateCard(Long userId, CreditCardRequest request) {
        if (request.getId() == null) {
            throw new ApiException("Güncelleme için id zorunludur", HttpStatus.BAD_REQUEST);
        }

        // Same 404 as deleteCard for a missing card and for another user's card, so card ids cannot be probed.
        CreditCard card = creditCardRepository.findById(request.getId())
                .filter(c -> c.getUser().getId().equals(userId))
                .orElseThrow(() -> new ApiException("Kart bulunamadı veya size ait değil", HttpStatus.NOT_FOUND));

        validateNotExpired(request.getExpire_month(), request.getExpire_year());

        // No new number sent: keep the stored last 4 digits.
        if (request.getCard_no() != null && !request.getCard_no().isBlank()) {
            card.setCardLast4(lastFour(request.getCard_no()));
        }
        card.setExpireMonth(request.getExpire_month());
        card.setExpireYear(request.getExpire_year());
        card.setNameOnCard(request.getName_on_card());

        return CreditCardResponse.from(creditCardRepository.save(card));
    }

    @Transactional
    public void deleteCard(Long userId, Long cardId) {
        if (!creditCardRepository.existsByIdAndUserId(cardId, userId)) {
            throw new ApiException("Kart bulunamadı veya size ait değil", HttpStatus.NOT_FOUND);
        }
        creditCardRepository.deleteById(cardId);
    }

    private static String lastFour(String cardNo) {
        return cardNo.substring(cardNo.length() - 4);
    }

    private static void validateNotExpired(int month, int year) {
        if (YearMonth.of(year, month).isBefore(YearMonth.now(ZoneOffset.UTC))) {
            throw new ApiException("Kartın son kullanma tarihi geçmiş", HttpStatus.BAD_REQUEST);
        }
    }
}
