package com.bandage.ecommerce.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
public class CreateOrderRequest {

    @NotNull(message = "address_id is required")
    private Long address_id;

    // Full number is required for payment, but only its last 4 digits are stored.
    @NotBlank(message = "card_no is required")
    @Pattern(regexp = "^\\d{16}$", message = "card_no must be exactly 16 digits")
    private String card_no;

    @NotBlank(message = "card_name is required")
    private String card_name;

    @NotNull(message = "card_expire_month is required")
    @Min(value = 1, message = "card_expire_month must be between 1 and 12")
    @Max(value = 12, message = "card_expire_month must be between 1 and 12")
    private Integer card_expire_month;

    @NotNull(message = "card_expire_year is required")
    @Min(value = 2000, message = "card_expire_year must be between 2000 and 2100")
    @Max(value = 2100, message = "card_expire_year must be between 2000 and 2100")
    private Integer card_expire_year;

    // Validated only; never persisted or logged.
    @NotBlank(message = "card_ccv is required")
    @Pattern(regexp = "^\\d{3,4}$", message = "card_ccv must be 3 or 4 digits")
    private String card_ccv;

    private BigDecimal price; // ignored: the server calculates the total

    @NotEmpty(message = "products list cannot be empty")
    @Valid
    private List<OrderProductItem> products;

    @Getter
    @Setter
    public static class OrderProductItem {
        @NotNull(message = "product_id is required")
        private Long product_id;
        @NotNull
        @Min(value = 1, message = "count must be at least 1")
        private Integer count;
        private String detail;
    }
}
