package com.water.supply.adapter;
import com.water.supply.entity.FieldMapping;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.ResultCode;
import com.water.supply.service.FieldMappingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
@RequiredArgsConstructor
public class FieldMappingApplier {
 private final FieldMappingService service;
 public Map<String,Object> apply(String protocol,String dataType,Map<String,Object> source){
  Map<String,Object> out=new LinkedHashMap<>();
  if(source==null) return out;
  List<FieldMapping> maps=service.lambdaQuery().eq(FieldMapping::getProtocol,protocol==null?"http-json":protocol).eq(FieldMapping::getDataType,dataType).eq(FieldMapping::getEnabled,1).list();
  Set<String> mappedSrc=new HashSet<>();
  for(FieldMapping m:maps){ Object v=source.get(m.getSourceField()); mappedSrc.add(m.getSourceField()); if(!source.containsKey(m.getSourceField())) continue; String target=m.getTargetField()==null||m.getTargetField().isBlank()?m.getSourceField():m.getTargetField(); out.put(target,convert(m.getTransform(),v)); }
  for(Map.Entry<String,Object> e:source.entrySet()){ if(!mappedSrc.contains(e.getKey())) out.put(e.getKey(),e.getValue()); }
  return out;
 }
 private Object convert(String transform,Object v){
  if(v==null||transform==null||transform.isBlank()||"none".equals(transform)) return v;
  String s=String.valueOf(v);
  switch(transform){case "trim": return s.trim(); case "upper": return s.trim().toUpperCase(); case "lower": return s.trim().toLowerCase();
   case "number": try { return Double.parseDouble(s.trim()); } catch(NumberFormatException e){ throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"字段数值转换失败:"+s); }
   default: return v; }
 }
}
