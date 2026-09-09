package com.water.supply.adapter;
import com.water.supply.exception.BusinessException;
import com.water.supply.result.ResultCode;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
public class AdapterRegistry {
 private final Map<String,ProtocolAdapter> adapters=new HashMap<>();
 public AdapterRegistry(List<ProtocolAdapter> list){for(ProtocolAdapter a:list) adapters.put(a.protocol(),a);}
 public List<StandardRecord> parse(String protocol,String raw,Map<String,Object> context) throws Exception { ProtocolAdapter a=adapters.get(protocol==null||protocol.isBlank()?"http-json":protocol); if(a==null) throw new BusinessException(ResultCode.DATA_ACCESS_FAILED,"未知协议适配器："+protocol); return a.parseMulti(raw,context); }
}
