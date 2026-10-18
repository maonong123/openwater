package org.openwater.asset.dto;

/**
 * 审核（id 由路径传入）。
 */
public record ApplyAuditRequest(Boolean approved, String auditRemark) { }
