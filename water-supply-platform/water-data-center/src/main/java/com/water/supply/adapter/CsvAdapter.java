package com.water.supply.adapter;
import org.springframework.stereotype.Component;
import java.util.*;
@Component
public class CsvAdapter implements ProtocolAdapter {
 public String protocol(){return "csv";}
 public StandardRecord parse(String raw, Map<String,Object> context) throws Exception { return parseMulti(raw,context).get(0); }
 public List<StandardRecord> parseMulti(String raw, Map<String,Object> context) throws Exception {
  if(raw==null||raw.trim().isEmpty()) throw new IllegalArgumentException("CSV 内容为空");
  String[] lines=raw.replace("\r\n","\n").replace('\r','\n').split("\n"); List<String> headers=null; List<StandardRecord> out=new ArrayList<>();
  for(String line:lines){ if(line.trim().isEmpty()) continue; List<String> cols=parseLine(line); if(headers==null){headers=cols; if(headers.isEmpty()) throw new IllegalArgumentException("CSV 表头缺失"); continue;} if(cols.size()!=headers.size()) throw new IllegalArgumentException("CSV 列数不匹配");
   Map<String,Object> f=new LinkedHashMap<>(); for(int i=0;i<headers.size();i++) f.put(headers.get(i).trim(),cols.get(i)); StandardRecord r=new StandardRecord(); r.setProtocol(protocol()); r.setDataType(context==null?null:String.valueOf(context.get("dataType"))); r.setFields(f); r.setRaw(line.length()>10000?line.substring(0,10000):line); out.add(r); }
  if(headers==null) throw new IllegalArgumentException("CSV 表头缺失"); return out;
 }
 private List<String> parseLine(String s){ List<String> r=new ArrayList<>(); StringBuilder b=new StringBuilder(); boolean q=false; for(int i=0;i<s.length();i++){char c=s.charAt(i); if(c=='"'){if(q&&i+1<s.length()&&s.charAt(i+1)=='"'){b.append('"');i++;}else q=!q;}else if(c==','&&!q){r.add(b.toString());b.setLength(0);}else b.append(c);} r.add(b.toString()); return r; }
}
