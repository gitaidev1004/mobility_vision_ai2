package com.visionai.parking.domain.rental.confirm;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;

/** 인수·반납 확인서 API. */
@RestController
@RequestMapping("/api/v1/rental/contracts/{contractNo}/confirmation")
public class ConfirmationController {

    private final ConfirmationAssembler assembler;

    public ConfirmationController(ConfirmationAssembler assembler) {
        this.assembler = assembler;
    }

    @GetMapping
    public ApiResponse<HandoverConfirmation> confirmation(@PathVariable String contractNo) {
        return ApiResponse.ok(assembler.assemble(contractNo));
    }
}
