#!/usr/bin/env bash
# =============================================================
# 水务数据资源整合平台 - 一键打包启动脚本
# 前置: JDK17, Maven3.6+, 已启动 docker compose 基础设施
# =============================================================
set -e

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
echo "工程根目录: ${ROOT_DIR}"

echo ">>> 1. 打包工程 (跳过测试)"
cd "${ROOT_DIR}"
mvn -q clean package -DskipTests

echo ">>> 2. 依次启动服务 (后台运行, 日志写入 logs/)"
mkdir -p "${ROOT_DIR}/logs"

start_jar() {
  local NAME=$1
  local JAR=$2
  local PORT=$3
  echo ">>> 启动 ${NAME} (port=${PORT}) ..."
  nohup java -jar "${JAR}" > "${ROOT_DIR}/logs/${NAME}.log" 2>&1 &
  echo ">>> PID=$! ${NAME}"
}

# 依次启动: 网关、数据接入中心、6 个业务服务
start_jar "water-gateway"       "${ROOT_DIR}/water-gateway/target/water-gateway-1.0.0-SNAPSHOT.jar" 8080
start_jar "water-data-center"    "${ROOT_DIR}/water-data-center/target/water-data-center-1.0.0-SNAPSHOT.jar" 8081
start_jar "water-service-meter"  "${ROOT_DIR}/water-service-meter/target/water-service-meter-1.0.0-SNAPSHOT.jar" 8082
start_jar "water-service-reconcile" "${ROOT_DIR}/water-service-reconcile/target/water-service-reconcile-1.0.0-SNAPSHOT.jar" 8083
start_jar "water-service-payment" "${ROOT_DIR}/water-service-payment/target/water-service-payment-1.0.0-SNAPSHOT.jar" 8084
start_jar "water-service-iccard"  "${ROOT_DIR}/water-service-iccard/target/water-service-iccard-1.0.0-SNAPSHOT.jar" 8085
start_jar "water-service-billing" "${ROOT_DIR}/water-service-billing/target/water-service-billing-1.0.0-SNAPSHOT.jar" 8086
start_jar "water-service-user"    "${ROOT_DIR}/water-service-user/target/water-service-user-1.0.0-SNAPSHOT.jar" 8087

echo ">>> 完成! 服务已后台启动, 日志见 logs/ 目录"
