package com.water.supply.adapter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
@RequiredArgsConstructor
public class HttpJsonAdapter implements ProtocolAdapter {
 private final ObjectMapper mapper;
 public String protocol(){return "http-json";}
 public StandardRecord parse(String raw, Map<String,Object> context) throws Exception {
  StandardRecord r=new StandardRecord(); r.setProtocol(protocol()); r.setRaw(raw==null?null:(raw.length()>10000?raw.substring(0,10000):raw));
  r.setDataType(context==null?null:String.valueOf(context.get("dataType")));
  r.setFields(mapper.readValue(raw,new TypeReference<Map<String,Object>>(){})); return r;
 }
}
