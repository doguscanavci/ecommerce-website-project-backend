package com.bandage.ecommerce.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreditCardRequest {
    private Long id; // used for PUT (update)

    // Required on POST (checked in CreditCardService); optional on PUT: if omitted, the stored last 4 digits are kept.
    @Pattern(regexp = "^(\\d{16})?$", message = "card_no must be exactly 16 digits")
    private String card_no;

    @NotNull(message = "expire_month is required")
    @Min(value = 1, message = "expire_month must be between 1 and 12")
    @Max(value = 12, message = "expire_month must be between 1 and 12")
    private Integer expire_month;

    @NotNull(message = "expire_year is required")
    @Min(value = 2000, message = "expire_year must be between 2000 and 2100")
    @Max(value = 2100, message = "expire_year must be between 2000 and 2100")
    private Integer expire_year;

    @NotBlank(message = "name_on_card is required")
    private String name_on_card;
}
