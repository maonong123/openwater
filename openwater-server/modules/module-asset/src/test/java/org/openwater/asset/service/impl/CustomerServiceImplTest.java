package org.openwater.asset.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.asset.dto.CustomerSaveRequest;
import org.openwater.asset.dto.CustomerUpdateRequest;
import org.openwater.asset.entity.Customer;
import org.openwater.asset.mapper.CustomerApplyMapper;
import org.openwater.asset.mapper.CustomerMapper;
import org.openwater.asset.mapper.MeterChangeMapper;
import org.openwater.asset.mapper.MeterInfoMapper;
import org.openwater.asset.service.CustomerCrossDomainReader;
import org.openwater.asset.service.impl.CustomerServiceImpl;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.MeterReadRecord;
import org.openwater.metering.mapper.MeterReadRecordMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Customer 域 service 单测（plan §Task 4，7 case；port 基线=旧 water-data-center
 * CustomerServiceImpl；Mockito-only——禁 Redis/DB/HTTP）。
 */
@ExtendWith(MockitoExtension.class)
class CustomerServiceImplTest {

    @Mock
    private CustomerMapper customerMapper;
    @Mock
    private MeterInfoMapper meterInfoMapper;
    @Mock
    private MeterChangeMapper meterChangeMapper;
    @Mock
    private CustomerApplyMapper customerApplyMapper;
    @Mock
    private MeterReadRecordMapper meterReadRecordMapper;
    @Mock
    private CustomerCrossDomainReader crossDomainReader;
    @Captor
    private ArgumentCaptor<Customer> customerCaptor;

    private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerServiceImpl(customerMapper, meterInfoMapper, meterChangeMapper,
                customerApplyMapper, meterReadRecordMapper, crossDomainReader);
    }

    private static Customer existingCustomer() {
        Customer c = new Customer();
        c.setId(9L);
        c.setCustomerNo("C20250009");
        c.setCustomerName("旧户名");
        c.setPhone("13600000009");
        c.setAddress("旧地址");
        c.setCustomerType(2);
        c.setWaterUseType(3);
        c.setCompanyCode("GC01");
        c.setStatus(Customer.STATUS_NORMAL);
        c.setRemark("旧备注");
        return c;
    }

    @Test
    @DisplayName("save: 编号已被占用 -> 409 拒并停笔")
    void saveRejectsDuplicateNo409() {
        when(customerMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveCustomer(
                new CustomerSaveRequest("C20260001", "张三", "13800000001", null, null, null, null, null)));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        assertEquals("客户编号已存在：C20260001", ex.getMessage());
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    @Test
    @DisplayName("save: 新编号 -> insert 实体全字段平射 + 默认值 type 1/1 + status=0")
    void savePersistsNewCustomer() {
        when(customerMapper.selectCount(any())).thenReturn(0L);

        service.saveCustomer(new CustomerSaveRequest("C20260002", "李四", "13900000002",
                "某路1号", null, null, "GC02", "备注备注"));

        verify(customerMapper).insert(customerCaptor.capture());
        Customer saved = customerCaptor.getValue();
        assertEquals("C20260002", saved.getCustomerNo());
        assertEquals("李四", saved.getCustomerName());
        assertEquals("13900000002", saved.getPhone());
        assertEquals("某路1号", saved.getAddress());
        assertEquals("GC02", saved.getCompanyCode());
        assertEquals("备注备注", saved.getRemark());
        assertEquals(Integer.valueOf(1), saved.getCustomerType());
        assertEquals(Integer.valueOf(1), saved.getWaterUseType());
        assertEquals(Integer.valueOf(Customer.STATUS_NORMAL), saved.getStatus());
    }

    @Test
    @DisplayName("update: hasText 三字段覆写 + null 数值字段保留库中值")
    void updateAppliesProvidedValues() {
        Customer existing = existingCustomer();
        when(customerMapper.selectById(9L)).thenReturn(existing);
        when(customerMapper.selectCount(any())).thenReturn(0L);

        service.updateCustomer(new CustomerUpdateRequest(9L, "C20260008", "王五", "13700000009",
                null, null, null, null, null));

        verify(customerMapper).updateById(customerCaptor.capture());
        Customer saved = customerCaptor.getValue();
        assertEquals("C20260008", saved.getCustomerNo());
        assertEquals("王五", saved.getCustomerName());
        assertEquals("13700000009", saved.getPhone());
        assertEquals(Integer.valueOf(2), saved.getCustomerType());
        assertEquals(Integer.valueOf(3), saved.getWaterUseType());
    }

    @Test
    @DisplayName("update: id 不存在 -> 404 拒并停笔")
    void updateRejectedWhenIdMissing400() {
        when(customerMapper.selectById(99L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.updateCustomer(
                new CustomerUpdateRequest(99L, "C20269999", "赵六", "13500000099", null, null, null, null, null)));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("客户不存在：99", ex.getMessage());
        verify(customerMapper, never()).updateById(any(Customer.class));
    }

    @Test
    @DisplayName("updateStatus: status=3 -> 400 值域拒；status=2 落 updateById")
    void updateStatusAcceptedAndValidated() {
        Customer existing = existingCustomer();
        existing.setId(31L);
        when(customerMapper.selectById(31L)).thenReturn(existing);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.updateStatus(31L, 3));

        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("状态值非法", ex.getMessage());
        verify(customerMapper, never()).updateById(any(Customer.class));

        service.updateStatus(31L, Customer.STATUS_CLOSED);

        verify(customerMapper).updateById(customerCaptor.capture());
        assertEquals(Integer.valueOf(2), customerCaptor.getValue().getStatus());
    }

    @Test
    @DisplayName("delete: 逻辑删（deleted=1 由 @TableLogic 承担）")
    void deleteLogicRemovesCustomer() {
        service.deleteCustomer(7L);

        verify(customerMapper).deleteById(7L);
    }

    @Test
    @DisplayName("profile 返回资产域四段+跨域五段（D-A2 第二波 SPI：bills/payments/icCards/icTrans 回装）")
    void profileReturnsAssetSections() {
        Customer c = new Customer(); c.setId(31L); c.setCustomerNo("C20260001");
        when(customerMapper.selectById(31L)).thenReturn(c);
        when(meterInfoMapper.selectList(any())).thenReturn(List.of());
        when(meterChangeMapper.selectList(any())).thenReturn(List.of());
        when(customerApplyMapper.selectList(any())).thenReturn(List.of());
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of(new MeterReadRecord()));
        Map<String, Object> cross = new LinkedHashMap<>();
        cross.put("bills", List.of(new Object()));
        cross.put("payments", List.of());
        cross.put("icCards", List.of(new Object()));
        cross.put("icTrans", List.of());
        when(crossDomainReader.readSections("C20260001")).thenReturn(cross);

        Map<String, Object> profile = service.profile(31L);

        assertTrue(profile.containsKey("customer"));
        assertTrue(profile.containsKey("meters"));
        assertTrue(profile.containsKey("changes"));
        assertTrue(profile.containsKey("applies"));
        assertTrue(profile.containsKey("meterReads"));
        assertEquals(c, profile.get("customer"));
        assertEquals(1, ((List<?>) profile.get("meterReads")).size());
        // D-A2 第二波（SPI 方案 A）：跨域四段回装断言
        assertTrue(profile.containsKey("bills"));
        assertTrue(profile.containsKey("payments"));
        assertTrue(profile.containsKey("icCards"));
        assertTrue(profile.containsKey("icTrans"));
        assertEquals(1, ((List<?>) profile.get("bills")).size());
        assertEquals(1, ((List<?>) profile.get("icCards")).size());
        verify(crossDomainReader).readSections("C20260001");
    }

    @Test
    @DisplayName("profile 空数据：meterReads 段为空列表而非异常（段缺失零异常口径）")
    void profileEmptyCrossDomainSectionsNoError() {
        Customer c = new Customer(); c.setId(31L); c.setCustomerNo("C20260099");
        when(customerMapper.selectById(31L)).thenReturn(c);
        when(meterInfoMapper.selectList(any())).thenReturn(List.of());
        when(meterChangeMapper.selectList(any())).thenReturn(List.of());
        when(customerApplyMapper.selectList(any())).thenReturn(List.of());
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(crossDomainReader.readSections("C20260099")).thenReturn(Map.of());

        Map<String, Object> profile = service.profile(31L);

        assertTrue(profile.containsKey("meterReads"));
        assertEquals(0, ((List<?>) profile.get("meterReads")).size());
    }

    @Test
    @DisplayName("profile SPI 防御：reader 返回 null 零异常且五段照常返回（契约 null 视为无跨域段）")
    void profileToleratesNullCrossSections() {
        Customer c = new Customer(); c.setId(31L); c.setCustomerNo("C20260088");
        when(customerMapper.selectById(31L)).thenReturn(c);
        when(meterInfoMapper.selectList(any())).thenReturn(List.of());
        when(meterChangeMapper.selectList(any())).thenReturn(List.of());
        when(customerApplyMapper.selectList(any())).thenReturn(List.of());
        when(meterReadRecordMapper.selectList(any())).thenReturn(List.of());
        when(crossDomainReader.readSections("C20260088")).thenReturn(null);

        Map<String, Object> profile = service.profile(31L);

        assertEquals(5, profile.size());
        assertTrue(profile.containsKey("customer"));
        assertFalse(profile.containsKey("bills"));
    }
}
