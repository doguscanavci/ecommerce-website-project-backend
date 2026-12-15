package com.bandage.ecommerce.dto.request;

import jakarta.validation.Valid;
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

    // Saved card: its stored last 4 digits, name and expiry are copied to the order.
    @NotNull(message = "card_id is required")
    private Long card_id;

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
