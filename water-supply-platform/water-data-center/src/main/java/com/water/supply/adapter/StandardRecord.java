package com.water.supply.adapter;
import java.util.LinkedHashMap;
import java.util.Map;
public class StandardRecord {
    private String dataType;
    private Map<String,Object> fields = new LinkedHashMap<>();
    private String raw;
    private String protocol;
    public String getDataType(){ return dataType; }
    public void setDataType(String dataType){ this.dataType = dataType; }
    public Map<String,Object> getFields(){ return fields; }
    public void setFields(Map<String,Object> fields){ this.fields = fields; }
    public String getRaw(){ return raw; }
    public void setRaw(String raw){ this.raw = raw; }
    public String getProtocol(){ return protocol; }
    public void setProtocol(String protocol){ this.protocol = protocol; }
}
