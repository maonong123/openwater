package org.openwater.asset.dto;

/**
 * 过户/销户申请。applicant 由服务端取 SecurityContext username（spec §1）。
 */
public record CustomerApplyCreateRequest(Long customerId, Integer applyType,
        String newOwner, String newPhone, String reason) { }
