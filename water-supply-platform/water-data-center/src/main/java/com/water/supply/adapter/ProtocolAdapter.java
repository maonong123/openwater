package com.water.supply.adapter;
import java.util.*;
public interface ProtocolAdapter {
    String protocol();
    StandardRecord parse(String raw, Map<String,Object> context) throws Exception;
    default List<StandardRecord> parseMulti(String raw, Map<String,Object> context) throws Exception { return Collections.singletonList(parse(raw, context)); }
}
