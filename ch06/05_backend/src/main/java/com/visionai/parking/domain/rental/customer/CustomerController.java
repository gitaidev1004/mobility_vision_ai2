package com.visionai.parking.domain.rental.customer;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.customer.dto.CustomerRequest;
import com.visionai.parking.domain.rental.customer.dto.CustomerResponse;

/** 고객 관리 API. */
@RestController
@RequestMapping("/api/v1/rental/customers")
public class CustomerController {

    private final CustomerService service;

    public CustomerController(CustomerService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<CustomerResponse> register(@Valid @RequestBody CustomerRequest request) {
        return ApiResponse.ok(service.register(request), "고객을 등록했습니다.");
    }

    @GetMapping
    public ApiResponse<List<CustomerResponse>> search(
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(service.search(keyword));
    }
}
