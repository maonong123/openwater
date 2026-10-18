package org.openwater.asset.dto;

/**
 * 表务动作（changeType 1换表 2维修 3拆表；operator 服务端取）。
 */
public record MeterChangeRequest(Integer changeType, String oldMeterNo, String newMeterNo,
        String customerNo, String companyCode, String reason) { }
