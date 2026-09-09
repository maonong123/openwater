package com.water.supply.entity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data
@TableName("t_field_mapping")
public class FieldMapping {
 private Long id; private String protocol; private String dataType; private String sourceField; private String targetField;
 private String transform; private Integer enabled; private Integer version; private LocalDateTime createTime; private LocalDateTime updateTime; private Integer deleted;
}
