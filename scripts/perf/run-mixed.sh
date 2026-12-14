#!/usr/bin/env bash
set -euo pipefail
umask 077

if (( $# < 7 )); then
    echo "Usage: bash $0 CLASSES DEPENDENCY_CLASSPATH_FILE MYSQL_PORT MYSQL_PID SCHEMA APP_PORT CACHE_ENABLED [RPS ...]" >&2
    exit 2
fi
classes=$1
classpath_file=$2
mysql_port=$3
mysql_pid=$4
schema=$5
app_port=$6
cache=$7
shift 7

if [[ ! $schema =~ ^lyixi_mix_[a-z0-9_]+$ || ! $mysql_port =~ ^[0-9]+$ ||
      $mysql_port == 3306 || ! $mysql_pid =~ ^[0-9]+$ || ! $app_port =~ ^[0-9]+$ ||
      ! $cache =~ ^(true|false)$ ]]; then
    echo "Use a separate local MySQL instance, a lyixi_mix_* schema, and a local app port." >&2
    exit 2
fi
for rate in "$@"; do
    if [[ ! $rate =~ ^[1-9][0-9]{0,2}$ ]]; then
        echo "RPS must be an integer from 1 to 999." >&2
        exit 2
    fi
done

script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
wallet_count=16
if [[ -n ${LYIXI_PERF_TRAFFIC_CSV:-} ]]; then
    if (( $# != 0 )); then
        echo "Omit fixed RPS arguments when using LYIXI_PERF_TRAFFIC_CSV." >&2
        exit 2
    fi
    wallet_count=$(python3 "$script_dir/mixed-load.py" --wallet-count "$LYIXI_PERF_TRAFFIC_CSV")
fi
work=$(mktemp -d "${TMPDIR:-/tmp}/lyixi-mixed.XXXXXXXX")
manifest="$work/fixture.json"
app_pid=
cleanup() {
    if [[ -n $app_pid ]]; then
        kill -TERM "$app_pid" 2>/dev/null || true
        wait "$app_pid" || true
    fi
    rm -f -- "$manifest"
}
trap cleanup EXIT
echo "Results directory $work" >&2
classpath="$classes:$(cat "$classpath_file")"
javac -cp "$classpath" -d "$work" "$script_dir/MixedFixture.java"
java -XX:ActiveProcessorCount=2 -Xms96m -Xmx320m \
    -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=1 \
    -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=1 \
    -Dlyixi.perf.manifest="$manifest" -Dlyixi.perf.wallet-count="$wallet_count" -cp "$work:$classpath" MixedFixture \
    --server.port="$app_port" --server.address=127.0.0.1 --spring.profiles.active=prod \
    "--spring.datasource.url=jdbc:mysql://127.0.0.1:$mysql_port/$schema?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" \
    --spring.datasource.username=root --spring.datasource.password= \
    --lianpayhub.security.jwt-secret=isolated-local-perf-dummy-value-2026 \
    --lianpayhub.admin.default-password=PerfSandbox-Only123 \
    --lianpayhub.storage.backend=local "--lianpayhub.storage.local-path=$work/storage" \
    --lianpayhub.payment.shop-reconciliation-enabled=false \
    --lianpayhub.payment.order-auto-close-enabled=false \
    --lianpayhub.website.page-cache-enabled="$cache" >"$work/app.log" 2>&1 &
app_pid=$!

for (( i = 0; i < 240; i++ )); do
    if [[ -s $manifest ]]; then break; fi
    if ! kill -0 "$app_pid" 2>/dev/null; then
        echo "Application exited during setup. See $work/app.log." >&2
        exit 1
    fi
    sleep 1
done
if [[ ! -s $manifest ]]; then
    echo "Application setup timed out. See $work/app.log." >&2
    exit 1
fi
python3 "$script_dir/mixed-load.py" "$app_port" "$app_pid" "$mysql_pid" "$manifest" "$@" |
    tee "$work/results.jsonl"
