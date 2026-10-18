package org.openwater.asset.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.asset.dto.ApplyAuditRequest;
import org.openwater.asset.dto.CustomerApplyCreateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.entity.CustomerApply;
import org.openwater.asset.mapper.CustomerApplyMapper;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CustomerApply 域 service 单测（plan §Task 5，8 case；port 基线=旧 water-data-center
 * CustomerApplyServiceImpl；Mockito-only——禁 Redis/DB/HTTP；SecurityContext 用
 * ThreadLocal 注入后即清）。
 */
@ExtendWith(MockitoExtension.class)
class CustomerApplyServiceImplTest {

    @Mock
    private CustomerApplyMapper customerApplyMapper;
    @Mock
    private CustomerMapper customerMapper;
    @Captor
    private ArgumentCaptor<Customer> customerCaptor;
    @Captor
    private ArgumentCaptor<CustomerApply> applyCaptor;

    private CustomerApplyServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerApplyServiceImpl(customerApplyMapper, customerMapper);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, "admin", List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static Customer existingCustomer() {
        Customer c = new Customer();
        c.setId(31L);
        c.setCustomerNo("C20260001");
        c.setCustomerName("旧户名");
        c.setPhone("13600000001");
        c.setStatus(Customer.STATUS_NORMAL);
        return c;
    }

    private static CustomerApply pendingTransferApply() {
        CustomerApply apply = new CustomerApply();
        apply.setId(101L);
        apply.setApplyNo("CA2026101700001");
        apply.setCustomerId(31L);
        apply.setCustomerNo("C20260001");
        apply.setApplyType(CustomerApply.TYPE_TRANSFER);
        apply.setOldOwner("旧户名");
        apply.setNewOwner("新户名");
        apply.setNewPhone("13900000003");
        apply.setStatus(CustomerApply.ST_PENDING);
        return apply;
    }

    @Test
    @DisplayName("create: applyType=3 -> 400 申请类型非法")
    void createRejectsInvalidType400() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(
                new CustomerApplyCreateRequest(31L, 3, "新户名", "13900000003", "申请原因")));

        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("申请类型非法", ex.getMessage());
        verify(customerApplyMapper, never()).insert(any(CustomerApply.class));
    }

    @Test
    @DisplayName("create: 过户未填新户名 -> 400 拒并停笔")
    void createTransferRequiresNewOwner400() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(
                new CustomerApplyCreateRequest(31L, CustomerApply.TYPE_TRANSFER, "", "13900000003", "申请原因")));

        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("过户必须填写新户名", ex.getMessage());
        verify(customerApplyMapper, never()).insert(any(CustomerApply.class));
    }

    @Test
    @DisplayName("create: 同客户已有待审核申请 -> 409 拒并停笔")
    void createRejectsDuplicatePending409() {
        when(customerApplyMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(
                new CustomerApplyCreateRequest(31L, CustomerApply.TYPE_TRANSFER, "新户名", "13900000003", "申请原因")));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        assertEquals("该客户已有待审核的变更申请", ex.getMessage());
        verify(customerApplyMapper, never()).insert(any(CustomerApply.class));
    }

    @Test
    @DisplayName("create: 单号=CA+当日+%05d（计数+1）+ applicant=admin + status=待审核")
    void createGeneratesSequenceNo() {
        // 首个 selectCount=pending 检查(0 次冲突)，第二个=当日单号计数(2) -> 序数 3
        when(customerApplyMapper.selectCount(any())).thenReturn(0L, 2L);
        when(customerMapper.selectById(31L)).thenReturn(existingCustomer());

        service.create(new CustomerApplyCreateRequest(31L, CustomerApply.TYPE_TRANSFER,
                "新户名", "13900000003", "申请原因"));

        verify(customerApplyMapper).insert(applyCaptor.capture());
        CustomerApply saved = applyCaptor.getValue();
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertEquals("CA" + today + "00003", saved.getApplyNo());
        assertEquals("admin", saved.getApplicant());
        assertEquals(Integer.valueOf(CustomerApply.ST_PENDING), saved.getStatus());
        assertEquals("旧户名", saved.getOldOwner());
        assertEquals("C20260001", saved.getCustomerNo());
    }

    @Test
    @DisplayName("audit: 过户通过 -> customer 改户名/电话 + apply=已通过/audit 落列")
    void auditTransferUpdatesOwner() {
        CustomerApply apply = pendingTransferApply();
        when(customerApplyMapper.selectById(101L)).thenReturn(apply);

        service.audit(101L, new ApplyAuditRequest(true, "同意过户"));

        verify(customerMapper).updateById(customerCaptor.capture());
        Customer updated = customerCaptor.getValue();
        assertEquals("新户名", updated.getCustomerName());
        assertEquals("13900000003", updated.getPhone());

        verify(customerApplyMapper).updateById(applyCaptor.capture());
        CustomerApply audited = applyCaptor.getValue();
        assertEquals(Integer.valueOf(CustomerApply.ST_APPROVED), audited.getStatus());
        assertEquals("admin", audited.getAuditor());
        assertEquals("同意过户", audited.getAuditRemark());
        assertNotNull(audited.getAuditTime());
    }

    @Test
    @DisplayName("audit: 销户通过 -> customer.status=2(销户) + apply=已通过")
    void auditCloseSetsCustomerClosed() {
        CustomerApply apply = pendingTransferApply();
        apply.setApplyType(CustomerApply.TYPE_CLOSE);
        when(customerApplyMapper.selectById(101L)).thenReturn(apply);
        when(customerMapper.selectById(31L)).thenReturn(existingCustomer());

        service.audit(101L, new ApplyAuditRequest(true, "同意销户"));

        verify(customerMapper).updateById(customerCaptor.capture());
        assertEquals(Integer.valueOf(Customer.STATUS_CLOSED), customerCaptor.getValue().getStatus());

        verify(customerApplyMapper).updateById(applyCaptor.capture());
        assertEquals(Integer.valueOf(CustomerApply.ST_APPROVED), applyCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("audit: 非 pending -> 409 拒并停笔（先于驳回分支复核同分支）")
    void auditRejectedWhenNotPending409() {
        CustomerApply apply = pendingTransferApply();
        apply.setStatus(CustomerApply.ST_APPROVED);
        when(customerApplyMapper.selectById(101L)).thenReturn(apply);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.audit(101L, new ApplyAuditRequest(false, "重复审核")));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        assertEquals("该申请已审核", ex.getMessage());
        verify(customerApplyMapper, never()).updateById(any(CustomerApply.class));
        verify(customerMapper, never()).updateById(any(Customer.class));
    }

    @Test
    @DisplayName("audit: 驳回 -> 仅 apply=已驳回，customer 不动")
    void auditRejectedMarksRejected() {
        CustomerApply apply = pendingTransferApply();
        when(customerApplyMapper.selectById(101L)).thenReturn(apply);

        service.audit(101L, new ApplyAuditRequest(false, "资料不全"));

        verify(customerApplyMapper).updateById(applyCaptor.capture());
        CustomerApply audited = applyCaptor.getValue();
        assertEquals(Integer.valueOf(CustomerApply.ST_REJECTED), audited.getStatus());
        assertEquals("admin", audited.getAuditor());
        assertEquals("资料不全", audited.getAuditRemark());
        assertNotNull(audited.getAuditTime());
        verify(customerMapper, never()).updateById(any(Customer.class));
    }
}
