package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * PriceTier 域 service 单测（plan §Task 5，10 case；port 基线=旧 water-service-billing
 * PriceTierServiceImpl；Mockito-only；同 scope=Objects.equals 内存过滤逐字保真）。
 */
@ExtendWith(MockitoExtension.class)
class PriceTierServiceImplTest {

    @Mock
    private WaterPriceTierMapper mapper;

    private PriceTierServiceImpl service;

    @BeforeAll
    static void initTableMeta() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                WaterPriceTier.class);
    }

    @BeforeEach
    void setUp() {
        service = new PriceTierServiceImpl(mapper);
        // 陷阱预防（spec §9「按实际陷阱现场选用并留预防案」）：MP 3.5.7 的 ServiceImpl
        // .getEntityClass() 懒解析需从 baseMapper 解包真 MybatisMapperProxy
        // （MybatisUtils.getMybatisMapperProxy），Mockito 纯 mock 无此 Proxy 必抛
        // MybatisPlusException；懒字段直注 entityClass 后 lambdaQuery() 链沿
        // Wrappers.lambdaQuery(Class) 纯内存构造，SFunction 列解仍依 @BeforeAll
        // initTableInfo 元数据桩（MeterReadServiceImplTest 同款先例）。
        ReflectionTestUtils.setField(service, "entityClass", WaterPriceTier.class);
    }

    private static WaterPriceTier tier(String name, int min, Integer max, String price, String companyCode) {
        WaterPriceTier t = new WaterPriceTier();
        t.setTierName(name);
        t.setMinTon(BigDecimal.valueOf(min));
        if (max != null) t.setMaxTon(BigDecimal.valueOf(max));
        t.setPricePerTon(BigDecimal.valueOf(Double.parseDouble(price)));
        t.setCompanyCode(companyCode);
        t.setStatus(WaterPriceTier.STATUS_ENABLED);
        return t;
    }

    @Test
    @DisplayName("saveOrUpdate null 档位→400「档位信息不能为空」")
    void saveOrUpdate_null() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(null));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertEquals("档位信息不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate 档位名空→400 逐字")
    void saveOrUpdate_blankName() {
        WaterPriceTier t = tier(" ", 0, 10, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("档位名不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate minTon 空/负→400「起始水量不能为空且必须>=0」")
    void saveOrUpdate_minTon() {
        WaterPriceTier t = tier("第一档", -1, 10, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("起始水量不能为空且必须>=0", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate maxTon<=minTon→400「截止水量必须大于起始水量」")
    void saveOrUpdate_maxTon() {
        WaterPriceTier t = tier("第一档", 100, 100, "2.0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("截止水量必须大于起始水量", ex.getMessage());
    }

    @Test
    @DisplayName("saveOrUpdate 单价空/非正→400「单价必须大于0」")
    void saveOrUpdate_price() {
        WaterPriceTier t = tier("第一档", 0, 10, "0", null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals("单价必须大于0", ex.getMessage());
    }

    @Test
    @DisplayName("同 scope 重叠→400 报文含档位名与∞记号")
    void saveOrUpdate_overlapSameScope() {
        WaterPriceTier existing = tier("第一档", 0, 180, "2.8", null);
        existing.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("新档", 100, 300, "3.0", null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.saveOrUpdate(t));
        assertEquals(ResultCode.VALIDATE_FAILED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("与现有档位["));
        assertTrue(ex.getMessage().contains("（档位：第一档）"));
    }

    @Test
    @DisplayName("不同 scope（NULL vs SEC001）不误伤（Objects.equals 内存过滤）")
    void saveOrUpdate_differentScope_noConflict() {
        WaterPriceTier existing = tier("公司档", 0, 180, "2.8", "SEC001");
        existing.setId(2L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("通用档", 0, 180, "2.8", null);

        // MP 3.5.7 实测备案（spec §9 现场授权）：ServiceImpl.saveOrUpdate 仅委托
        // baseMapper.insertOrUpdate(entity)（旧 getById/save-vs-updateById 路由已不存在），
        // Mockito mock 不执行 default 方法体，桩 insertOrUpdate 透传。
        when(mapper.insertOrUpdate(any(WaterPriceTier.class))).thenReturn(true);
        assertTrue(service.saveOrUpdate(t));
    }

    @Test
    @DisplayName("端点相接 [0,180)+[180,260) 合法（区间不含右端）")
    void saveOrUpdate_adjacent_noConflict() {
        WaterPriceTier existing = tier("第一档", 0, 180, "2.8", null);
        existing.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(existing));
        WaterPriceTier t = tier("第二档", 180, 260, "3.8", null);

        // MP 3.5.7 实测备案（spec §9 现场授权）：saveOrUpdate → baseMapper.insertOrUpdate，桩透传。
        when(mapper.insertOrUpdate(any(WaterPriceTier.class))).thenReturn(true);
        assertTrue(service.saveOrUpdate(t));
    }

    @Test
    @DisplayName("∞ 边际：新档 max NULL 与现存有限档重叠→400；现存∞与有限新档重叠→400")
    void saveOrUpdate_infinityOverlaps() {
        WaterPriceTier finite = tier("第一档", 0, 180, "2.8", null);
        finite.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of(finite));
        WaterPriceTier openNew = tier("第四档", 100, null, "9.0", null);
        assertThrows(BusinessException.class, () -> service.saveOrUpdate(openNew));

        WaterPriceTier endless = tier("第三档", 260, null, "5.6", null);
        endless.setId(3L);
        when(mapper.selectList(any())).thenReturn(List.of(endless));
        WaterPriceTier t2 = tier("中档", 300, 400, "4.0", null);
        assertThrows(BusinessException.class, () -> service.saveOrUpdate(t2));
    }

    @Test
    @DisplayName("update 场景 ne(id) 自身排除（桩按 DB 过滤口径返他人档位→无冲突）")
    void saveOrUpdate_updateExcludesSelf() {
        WaterPriceTier self = tier("第一档", 0, 180, "2.8", null);
        self.setId(1L);
        when(mapper.selectList(any())).thenReturn(List.of()); // DB 侧 ne(1) 过滤后结果
        // MP 3.5.7 实测备案（spec §9 现场授权）：saveOrUpdate → baseMapper.insertOrUpdate(entity)，
        // 无 getById/updateById 中间路由（javadoc 桩注释随实测修正）；自身排除仍由 DB 侧 ne(id) 承担。
        when(mapper.insertOrUpdate(any(WaterPriceTier.class))).thenReturn(true);
        assertTrue(service.saveOrUpdate(self));
    }

    @Test
    @DisplayName("delete→removeById 逻辑删除透传")
    void deleteByIdDelegates() {
        when(mapper.deleteById(3L)).thenReturn(1);
        assertTrue(service.deleteById(3L));
    }

    @Test
    @DisplayName("listEnabled status=null（缺省）→仅启用档（兼容现行为，eq status=1）")
    void listEnabled_defaultOnlyEnabled() {
        WaterPriceTier enabled = tier("第一档", 0, 180, "2.8", null);
        when(mapper.selectList(any())).thenReturn(List.of(enabled));

        List<WaterPriceTier> result = service.listEnabled(null, null);

        assertEquals(1, result.size());
        assertEquals(WaterPriceTier.STATUS_ENABLED, result.get(0).getStatus());
    }

    @Test
    @DisplayName("listEnabled status=0→停用档可见（P4-A2 读扩展，B2-5 收口）")
    void listEnabled_disabledVisible() {
        WaterPriceTier disabled = tier("旧档", 0, 100, "2.0", null);
        disabled.setStatus(WaterPriceTier.STATUS_DISABLED);
        when(mapper.selectList(any())).thenReturn(List.of(disabled));

        List<WaterPriceTier> result = service.listEnabled(null, WaterPriceTier.STATUS_DISABLED);

        assertEquals(1, result.size());
        assertEquals(WaterPriceTier.STATUS_DISABLED, result.get(0).getStatus());
    }
}
