#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../../.." && pwd)"
SCHEDULE_ROOT="$REPO_ROOT/agentforge-service/agentforge-service-backend/agentforge-service-schedule"
MAVEN_ARGS=()

if [[ "${1:-}" == "--offline" ]]; then
  MAVEN_ARGS+=("-o")
fi

echo "[1/5] 构建 AgentForge 调度模块"
mvn "${MAVEN_ARGS[@]}" -q -f "$SCHEDULE_ROOT/pom.xml" clean package -DskipTests

echo "[2/5] 构建 AgentForge Web 应用"
mvn "${MAVEN_ARGS[@]}" -q -f "$REPO_ROOT/pom.xml" \
  -pl agentforge-service/agentforge-service-backend/agentforge-service-web \
  -am package -DskipTests

echo "[3/5] 验证 DAO Jar 中的 Mapper 资源"
DAO_JAR="$(find "$SCHEDULE_ROOT/agentforge-service-schedule-dao/target" -maxdepth 1 -name 'agentforge-service-schedule-dao-*.jar' | head -1)"
[[ -n "$DAO_JAR" ]] || { echo "未找到 schedule-dao Jar" >&2; exit 1; }

MYSQL_COUNT="$(jar tf "$DAO_JAR" | grep -Ec '^mapper/schedule/.*Mapper\.xml$')"
SQLITE_COUNT="$(jar tf "$DAO_JAR" | grep -Ec '^sqlliteMapper/schedule/.*Mapper\.xml$')"
[[ "$MYSQL_COUNT" -eq 5 ]] || { echo "MySQL Mapper 数量异常: $MYSQL_COUNT" >&2; exit 1; }
[[ "$SQLITE_COUNT" -eq 5 ]] || { echo "SQLite Mapper 数量异常: $SQLITE_COUNT" >&2; exit 1; }

echo "[4/5] 验证数据库 Starter 与最终 Web 包"
AUTO_JAR="$(find "$SCHEDULE_ROOT/agentforge-service-schedule-spring-boot-starter/agentforge-service-schedule-spring-boot-autoconfigure/target" -maxdepth 1 -name 'agentforge-service-schedule-spring-boot-autoconfigure-*.jar' | sort -V | tail -1)"
MYSQL_STARTER_JAR="$(find "$SCHEDULE_ROOT/agentforge-service-schedule-spring-boot-starter/agentforge-service-schedule-mysql-spring-boot-starter/target" -maxdepth 1 -name 'agentforge-service-schedule-mysql-spring-boot-starter-*.jar' | sort -V | tail -1)"
SQLITE_STARTER_JAR="$(find "$SCHEDULE_ROOT/agentforge-service-schedule-spring-boot-starter/agentforge-service-schedule-sqlite-spring-boot-starter/target" -maxdepth 1 -name 'agentforge-service-schedule-sqlite-spring-boot-starter-*.jar' | sort -V | tail -1)"
WEB_JAR="$(find "$REPO_ROOT/agentforge-service/agentforge-service-backend/agentforge-service-web/target" -maxdepth 1 -name 'agentforge-service-web-*.jar' ! -name 'original-*' | sort -V | tail -1)"
[[ -n "$AUTO_JAR" && -n "$MYSQL_STARTER_JAR" && -n "$SQLITE_STARTER_JAR" && -n "$WEB_JAR" ]] || {
  echo "未找到调度自动配置、数据库 Starter 或 Web Jar" >&2
  exit 1
}

AUTO_IMPORTS="$(unzip -p "$AUTO_JAR" META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports)"
MYSQL_IMPORTS="$(unzip -p "$MYSQL_STARTER_JAR" META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports)"
SQLITE_IMPORTS="$(unzip -p "$SQLITE_STARTER_JAR" META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports)"
grep -q 'ScheduleRuntimeAutoConfiguration' <<< "$AUTO_IMPORTS"
grep -q 'MySqlScheduleMapperAutoConfiguration' <<< "$MYSQL_IMPORTS"
grep -q 'SqliteScheduleMapperAutoConfiguration' <<< "$SQLITE_IMPORTS"
jar tf "$WEB_JAR" | grep -q 'BOOT-INF/lib/agentforge-service-schedule-spring-boot-autoconfigure-'

echo "[5/5] 验证 Git diff 格式"
cd "$REPO_ROOT"
git diff --check

echo "AgentForge 调度模块打包验证通过：MySQL Mapper=$MYSQL_COUNT, SQLite Mapper=$SQLITE_COUNT"
