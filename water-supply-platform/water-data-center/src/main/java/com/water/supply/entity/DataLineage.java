package com.water.supply.entity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;
@Data
@TableName("t_data_lineage")
public class DataLineage { private Long id; private String batchNo; private String companyCode; private String dataType; private String protocol; private Long syncRecordId; private String targetEntity; private String targetBizNo; private Integer status; private String failReason; private Integer nodeNo; private LocalDateTime createTime; }
