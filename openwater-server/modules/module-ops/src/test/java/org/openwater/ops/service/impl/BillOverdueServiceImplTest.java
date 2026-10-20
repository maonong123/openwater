package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 账单逾期标记直测（30 天未缴→状态 2，逐条 updateById 款）。
 *
 * <p>备案（AlarmServiceImplTest ③ 同类口径）：30 天阈值由 SQL lt(generate_time) 下推，
 * Mockito 内存桩无 SQL 语义——桩仅含逾期行，阈值本体由 Gate 冒烟/DB 层验证（spec §9 R-O1）。
 */
class BillOverdueServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Bill.class);
    }

    private BillOverdueServiceImpl service;
    private BillMapper billMapper;

    @BeforeEach
    void setUp() {
        billMapper = mock(BillMapper.class);
        service = new BillOverdueServiceImpl(billMapper);
    }

    @Test
    void marksOnlyUnpaidBillsOlderThanThreshold() {
        Bill b1 = new Bill();
        b1.setId(1L);
        Bill b2 = new Bill();
        b2.setId(2L);
        when(billMapper.selectList(any())).thenReturn(List.of(b1, b2));
        when(billMapper.updateById(any(Bill.class))).thenReturn(1);

        int count = service.markOverdue();

        assertEquals(2, count);
        ArgumentCaptor<Bill> captor = ArgumentCaptor.forClass(Bill.class);
        verify(billMapper, times(2)).updateById(captor.capture());
        assertEquals(2, captor.getAllValues().get(0).getStatus());
        assertEquals(1L, captor.getAllValues().get(0).getId());
        assertEquals(2L, captor.getAllValues().get(1).getId());
    }

    @Test
    void returnsZeroWhenNothingOverdue() {
        when(billMapper.selectList(any())).thenReturn(List.of());
        assertEquals(0, service.markOverdue());
        verify(billMapper, never()).updateById(any(Bill.class));
    }
}
