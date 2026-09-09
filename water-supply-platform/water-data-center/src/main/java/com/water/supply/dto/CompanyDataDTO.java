package com.water.supply.dto;

import lombok.Data;
import java.io.Serializable;
import java.util.List;

@Data
public class CompanyDataDTO implements Serializable {
    private static final long serialVersionUID = 1L;
    private String batchNo;
    private String companyCode;
    private Integer companyLevel;
    private String dataType;
    private String reportTime;
    private String protocol = "http-json";
    private List<String> dataList;
}
