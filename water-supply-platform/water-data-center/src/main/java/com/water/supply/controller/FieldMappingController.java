package com.water.supply.controller;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.water.supply.entity.FieldMapping;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.Result;
import com.water.supply.result.ResultCode;
import com.water.supply.service.FieldMappingService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/field-mapping")
@RequiredArgsConstructor
public class FieldMappingController {
    private static final Set<String> TRANSFORMS = Set.of("none","trim","upper","lower","number");
    private final FieldMappingService service;

    @Operation(summary="分页查询字段映射")
    @GetMapping("/page")
    public Result<Page<FieldMapping>> page(@RequestParam(defaultValue="1") long current,
                                           @RequestParam(defaultValue="10") long size,
                                           @RequestParam(required=false) String protocol,
                                           @RequestParam(required=false) String dataType) {
        return Result.success(service.lambdaQuery()
                .eq(protocol!=null&&!protocol.isBlank(), FieldMapping::getProtocol, protocol)
                .eq(dataType!=null&&!dataType.isBlank(), FieldMapping::getDataType, dataType)
                .orderByDesc(FieldMapping::getId)
                .page(new Page<>(current, size)));
    }

    @Operation(summary="查询启用的字段映射(按protocol+dataType)")
    @GetMapping("/enabled")
    public Result<List<FieldMapping>> enabled(@RequestParam String protocol, @RequestParam String dataType) {
        return Result.success(service.lambdaQuery()
                .eq(FieldMapping::getProtocol, protocol)
                .eq(FieldMapping::getDataType, dataType)
                .eq(FieldMapping::getEnabled, 1)
                .list());
    }

    @Operation(summary="新增字段映射")
    @PostMapping
    public Result<Long> create(@RequestBody FieldMapping m) { validate(m,true); m.setId(null); m.setVersion(1); m.setDeleted(0); m.setEnabled(m.getEnabled()==null?1:m.getEnabled()); service.save(m); return Result.success(m.getId()); }

    @Operation(summary="修改字段映射")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id,@RequestBody FieldMapping m) { validate(m,false); m.setId(id); service.updateById(m); return Result.success(); }

    @Operation(summary="物理删除字段映射")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) { service.remove(new QueryWrapper<FieldMapping>().eq("id",id)); return Result.success(); }

    @Operation(summary="启停字段映射")
    @PutMapping("/{id}/enabled")
    public Result<Void> toggle(@PathVariable Long id,@RequestParam Integer enabled) { service.lambdaUpdate().eq(FieldMapping::getId,id).set(FieldMapping::getEnabled, enabled.equals(1)?1:0).update(); return Result.success(); }

    private void validate(FieldMapping m, boolean required) {
        if (m==null) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"参数不能为空");
        if(required||m.getProtocol()!=null) if(m.getProtocol()==null||m.getProtocol().isBlank()) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"protocol 不能为空");
        if(required||m.getDataType()!=null) if(m.getDataType()==null||m.getDataType().isBlank()) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"dataType 不能为空");
        if(required||m.getSourceField()!=null) if(m.getSourceField()==null||m.getSourceField().isBlank()) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"sourceField 不能为空");
        if(m.getTargetField()!=null&&m.getTargetField().isBlank()) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"targetField 不能为空");
        if(m.getTransform()!=null&&!TRANSFORMS.contains(m.getTransform())) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"非法 transform，仅支持:"+TRANSFORMS);
    }
}