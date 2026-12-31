package com.seatlock.controller;

import com.seatlock.dto.BookingResponse;
import com.seatlock.dto.PaymentRequest;
import com.seatlock.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/webhooks")
public class WebhookController {

    private final PaymentService service;

    public WebhookController(PaymentService service) { this.service = service; }

    @PostMapping("/payment")
    public BookingResponse payment(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key,
            @Valid @RequestBody PaymentRequest request) {
        return service.confirm(request.getBookingId(), key);
    }
}
