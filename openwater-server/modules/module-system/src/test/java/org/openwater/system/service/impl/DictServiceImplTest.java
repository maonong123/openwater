package org.openwater.system.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.system.dto.DictSaveRequest;
import org.openwater.system.entity.SysDict;
import org.openwater.system.mapper.SysDictMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * R37 + Step 0 M-3 口径单测：字符串字段（dictType/label/value）空串 = 未提供，
 * 与 (dict_type,value) 生效二元组查重同 hasText 口径，禁写入 NOT NULL 列。
 */
@ExtendWith(MockitoExtension.class)
class DictServiceImplTest {

    @Mock
    private SysDictMapper dictMapper;
    @Captor
    private ArgumentCaptor<SysDict> dictCaptor;

    private DictServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DictServiceImpl(dictMapper);
    }

    private static DictSaveRequest req(Long id, String dictType, String label, String value) {
        return new DictSaveRequest(id, dictType, label, value, null, null);
    }

    private SysDict existing() {
        SysDict d = new SysDict();
        d.setId(9L);
        d.setDictType("water_usage");
        d.setLabel("居民用水");
        d.setValue("residential");
        d.setSort(3);
        d.setStatus(1);
        return d;
    }

    @Test
    @DisplayName("update: 空串/null patch 不覆写库中值（M-3 hasText 口径统一）")
    void updateBlankFieldsKeepExistingValues() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(0L);

        service.update(req(9L, null, "", "  "));

        verify(dictMapper).updateById(dictCaptor.capture());
        SysDict saved = dictCaptor.getValue();
        assertEquals("water_usage", saved.getDictType());
        assertEquals("居民用水", saved.getLabel());
        assertEquals("residential", saved.getValue());
    }

    @Test
    @DisplayName("update: hasText 字段覆写生效")
    void updateAppliesProvidedValues() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(0L);

        service.update(req(9L, "water_usage2", "非居民用水", "nonresidential"));

        verify(dictMapper).updateById(dictCaptor.capture());
        SysDict saved = dictCaptor.getValue();
        assertEquals("water_usage2", saved.getDictType());
        assertEquals("非居民用水", saved.getLabel());
        assertEquals("nonresidential", saved.getValue());
    }

    @Test
    @DisplayName("update: (生效类型,生效值) 已被他人占用 -> 409 拒并停笔")
    void updateDuplicateValueRejected409() {
        when(dictMapper.selectById(9L)).thenReturn(existing());
        when(dictMapper.selectCount(any())).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.update(req(9L, "water_usage", "改名", "residential")));

        assertEquals(ResultCode.DATA_ALREADY_EXISTS.getCode(), ex.getCode());
        verify(dictMapper, never()).updateById(any(SysDict.class));
    }
}
