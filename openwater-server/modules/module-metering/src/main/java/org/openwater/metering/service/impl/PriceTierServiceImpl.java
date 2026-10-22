package org.openwater.metering.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.common.exception.BusinessException;
import org.openwater.common.result.ResultCode;
import org.openwater.metering.entity.WaterPriceTier;
import org.openwater.metering.mapper.WaterPriceTierMapper;
import org.openwater.metering.service.PriceTierService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 阶梯水价配置服务实现（port 自 water-service-billing PriceTierServiceImpl 逐字；
 * ResultCode 换 org.openwater 同源对位（VALIDATE_FAILED=400 现成）；spec §6.3）。
 */
@Service
public class PriceTierServiceImpl extends ServiceImpl<WaterPriceTierMapper, WaterPriceTier>
        implements PriceTierService {

    public PriceTierServiceImpl(WaterPriceTierMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    public boolean saveOrUpdate(WaterPriceTier tier) {
        validateTier(tier);
        return super.saveOrUpdate(tier);
    }

    /**
     * 档位校验：区间合法性 + 与同 scope 启用档位不重叠（port 逐字）。
     */
    private void validateTier(WaterPriceTier tier) {
        if (tier == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "档位信息不能为空");
        }
        if (tier.getTierName() == null || tier.getTierName().isBlank()) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "档位名不能为空");
        }
        if (tier.getMinTon() == null || tier.getMinTon().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "起始水量不能为空且必须>=0");
        }
        if (tier.getMaxTon() != null && tier.getMaxTon().compareTo(tier.getMinTon()) <= 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "截止水量必须大于起始水量");
        }
        if (tier.getPricePerTon() == null || tier.getPricePerTon().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "单价必须大于0");
        }
        // 与同 scope（companyCode 相同视为同 scope，NULL 通用与具体公司互相独立）启用档位重叠校验。
        // 注意：不按 companyCode 条件查库（NULL 与具体值无法用等值条件统一表达），
        // 先查该表所有启用档位，再在内存中按 companyCode 相等过滤。
        List<WaterPriceTier> existing = this.lambdaQuery()
                .eq(WaterPriceTier::getStatus, WaterPriceTier.STATUS_ENABLED)
                .eq(WaterPriceTier::getDeleted, 0)
                .ne(tier.getId() != null, WaterPriceTier::getId, tier.getId())
                .list();
        existing = existing.stream()
                .filter(t -> Objects.equals(t.getCompanyCode(), tier.getCompanyCode()))
                .collect(Collectors.toList());
        for (WaterPriceTier t : existing) {
            if (t.getMinTon() == null) {
                continue;
            }
            boolean overlap = (tier.getMaxTon() == null || t.getMinTon().compareTo(tier.getMaxTon()) < 0)
                    && (t.getMaxTon() == null || tier.getMinTon().compareTo(t.getMaxTon()) < 0);
            if (overlap) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED,
                        "水价区间[" + tier.getMinTon() + "," + (tier.getMaxTon() == null ? "∞" : tier.getMaxTon())
                                + ")与现有档位[" + t.getMinTon() + "," + (t.getMaxTon() == null ? "∞" : t.getMaxTon())
                                + ")重叠（档位：" + t.getTierName() + "）");
            }
        }
    }

    @Override
    public List<WaterPriceTier> listEnabled(String companyCode, Integer status) {
        // P4-A2 读扩展：status=null→仅启用（兼容现行为）；0/1=按值过滤（停用档可见，UI 再启用收口）
        return this.lambdaQuery()
                .eq(WaterPriceTier::getStatus,
                        status != null ? status : WaterPriceTier.STATUS_ENABLED)
                .and(companyCode != null && !companyCode.isBlank(),
                        w -> w.isNull(WaterPriceTier::getCompanyCode)
                                .or().eq(WaterPriceTier::getCompanyCode, companyCode))
                .orderByAsc(WaterPriceTier::getMinTon)
                .list();
    }

    @Override
    public boolean deleteById(Long id) {
        return this.removeById(id);
    }
}
