export interface ApiResult<T = any> {
  code: number
  message: string
  data: T
  timestamp: number
}

export interface PageResult<T = any> {
  total: number
  current: number
  size: number
  records: T[]
}

export interface WaterCompany {
  id?: string
  companyCode: string
  companyName: string
  companyLevel: number
  parentCode?: string
  province?: string
  city?: string
  manager?: string
  phone?: string
  status?: number
}

export interface DataAccessDTO {
  batchNo: string
  companyCode: string
  companyLevel: number
  dataType: string
  reportTime?: string
  protocol?: string
  dataList?: string[]
}

export interface DataSyncRecord {
  id?: string
  batchNo: string
  companyCode: string
  companyLevel?: number
  dataType: string
  dataCount?: number
  status?: number
  failReason?: string
  syncStartTime?: string
  syncEndTime?: string
  createTime?: string
}

export interface MeterReadRecord {
  id?: string
  customerNo: string
  customerName?: string
  companyCode: string
  meterNo: string
  lastRead: number
  currentRead: number
  usageAmount?: number
  readTime?: string
  status?: number
  readType?: string
}

export interface Bill {
  id?: string
  billNo: string
  customerNo: string
  customerName?: string
  companyCode: string
  billMonth?: string
  usageAmount?: number
  waterFee: number
  sewageFee?: number
  extraFee?: number
  totalAmount?: number
  paidAmount?: number
  status?: number
  generateTime?: string
}

export interface PaymentOrder {
  id?: string
  paymentNo?: string
  billNo: string
  customerNo: string
  companyCode: string
  payAmount: number
  payChannel?: string
  payStatus?: number
  tradeNo?: string
  payTime?: string
}

export interface IcCard {
  id?: string
  cardNo: string
  customerNo: string
  companyCode: string
  balance?: number
  totalRecharge?: number
  status?: number
  lastRechargeTime?: string
}

export interface IcCardTrans {
  id?: string
  cardNo: string
  transType: string
  amount: number
  balanceBefore?: number
  balanceAfter?: number
  operatorName?: string
  remark?: string
  createTime?: string
}

export interface ReconcileRecord {
  id?: string
  batchNo?: string
  billNo?: string
  paymentNo?: string
  customerNo: string
  companyCode: string
  billAmount?: number
  paidAmount?: number
  diffAmount?: number
  status?: number
  reconcileTime?: string
  remark?: string
}
