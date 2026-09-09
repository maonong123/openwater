package com.water.supply.controller;
import com.water.supply.entity.DataLineage;
import com.water.supply.result.Result;
import com.water.supply.service.DataLineageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/data-lineage")
@RequiredArgsConstructor
public class DataLineageController {
 private final DataLineageService service;
 @GetMapping
 public Result<List<DataLineage>> list(@RequestParam(required=false) String batchNo,@RequestParam(required=false) String companyCode){
  return Result.success(service.lambdaQuery().eq(batchNo!=null&&!batchNo.isBlank(),DataLineage::getBatchNo,batchNo).eq(companyCode!=null&&!companyCode.isBlank(),DataLineage::getCompanyCode,companyCode).orderByAsc(DataLineage::getNodeNo).orderByAsc(DataLineage::getId).list());
 }
}
