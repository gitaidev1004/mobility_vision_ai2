package com.visionai.parking.domain.rental.customer;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.customer.dto.CustomerRequest;
import com.visionai.parking.domain.rental.customer.dto.CustomerResponse;

/** 고객 관리 서비스. */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository repository;

    public CustomerService(CustomerRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CustomerResponse register(CustomerRequest request) {
        Customer customer = new Customer(request.name(), request.phone(),
                request.licenseNo(), request.licenseExpireOn());
        return CustomerResponse.of(repository.save(customer));
    }

    public List<CustomerResponse> search(String keyword) {
        List<Customer> found = (keyword == null || keyword.isBlank())
                ? repository.findAll() : repository.findByNameContaining(keyword);
        return found.stream().map(CustomerResponse::of).toList();
    }

    public Customer getById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(RentalErrorCode.CUSTOMER_NOT_FOUND,
                        "고객을 찾을 수 없다: " + id));
    }
}
