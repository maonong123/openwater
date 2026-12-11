package org.openwater.ops.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openwater.billing.entity.Bill;
import org.openwater.billing.mapper.BillMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * 账单逾期标记直测（30 天未缴→状态 2，单条批量 UPDATE 款）。
 *
 * <p>备案（AlarmServiceImplTest ③ 同类口径）：30 天阈值由 SQL lt(generate_time) 下推，
 * Mockito 内存桩无 SQL 语义——阈值与 status=0 谓词本体由 Gate 冒烟/DB 层验证（spec §9 R-O1）。
 * 本测试仅验证：走单条 update(null, wrapper) 批量路径、返回受影响行数、空批返回 0。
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
    @SuppressWarnings("unchecked")
    void marksOverdueBillsViaSingleBatchUpdate() {
        when(billMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(2);

        int count = service.markOverdue();

        assertEquals(2, count);
        // 单条批量 UPDATE，而非逐条 updateById
        verify(billMapper, times(1)).update(isNull(), any(LambdaUpdateWrapper.class));
        verify(billMapper, never()).updateById(any(Bill.class));
        verify(billMapper, never()).selectList(any());
    }

    @Test
    void returnsZeroWhenNothingOverdue() {
        when(billMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);
        assertEquals(0, service.markOverdue());
    }
}
