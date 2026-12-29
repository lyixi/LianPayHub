import collections
import concurrent.futures
import csv
import hashlib
import hmac
import http.client
import http.server
import json
import math
import os
import random
import re
import sys
import threading
import time
import uuid
from pathlib import Path

MIX = {"home": 45, "products": 20, "models": 10, "sync": 15, "chat": 8, "trend": 2}
TRACE_ROUTES = {
    ("GET", "/"): "home",
    ("GET", "/product"): "products",
    ("GET", "/api/ai/models"): "models",
    ("GET", "/api/sync/list"): "sync",
    ("POST", "/api/ai/chat"): "chat",
    ("GET", "/admin/api/reports/trend"): "trend",
}
BUDGET = {"home": 150, "products": 150, "models": 250, "sync": 150, "chat": 650, "trend": 2000}
PROVIDER_BODY = json.dumps({
    "id": "fixture", "status": "completed",
    "output": [{"type": "message", "content": [{"type": "output_text", "text": "OK"}]}],
    "usage": {"input_tokens": 100, "output_tokens": 50},
}).encode()
PROVIDER_DELAY_MARKER = re.compile(rb'Hi lyixi-mock-([0-9]+)-delay-ms=([0-9]+)"')


class Provider(http.server.BaseHTTPRequestHandler):
    calls = 0
    profiled_calls = 0
    timings = {}
    lock = threading.Lock()

    def do_POST(self):
        if self.path != "/v1/responses":
            self.send_error(404)
            return
        body = self.rfile.read(int(self.headers["Content-Length"]))
        profile = PROVIDER_DELAY_MARKER.search(body)
        delay = int(profile[2]) / 1000 if profile else 0.2
        with self.lock:
            type(self).calls += 1
            type(self).profiled_calls += profile is not None
        entered = time.monotonic()
        time.sleep(delay)
        if profile is not None:
            with self.lock:
                type(self).timings[int(profile[1])] = (entered, time.monotonic())
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(PROVIDER_BODY)))
        self.end_headers()
        self.wfile.write(PROVIDER_BODY)

    def log_message(self, *_):
        pass


class Load:
    def __init__(self, port, fixture):
        self.port = port
        self.fixture = fixture
        self.local = threading.local()
        self.prefix = uuid.uuid4().hex
        self.routes = {
            "home": "/", "products": "/product",
            "models": f'/api/ai/models?appId={fixture["appId"]}&platformId={fixture["platform"]}',
            "sync": f'/api/sync/list?appId={fixture["appId"]}',
            "chat": "/api/ai/chat", "trend": "/admin/api/reports/trend?days=90",
        }
        self.chat_body = {
            "appId": fixture["appId"], "platformId": fixture["platform"],
            "model": "model-a", "message": "Hi", "stream": False,
        }
        result = self.http("/admin/api/auth/login", "POST", {
            "Content-Type": "application/json",
        }, json.dumps({"username": "admin", "password": "PerfSandbox-Only123"}))
        self.admin = json.loads(result)["data"]["token"]

    def http(self, path, method, headers, body):
        connection = getattr(self.local, "connection", None)
        if connection is None:
            connection = self.local.connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=8)
        try:
            connection.request(method, path, body, headers)
            response = connection.getresponse()
            data = response.read()
            if response.status != 200:
                raise ValueError(f"HTTP {response.status} at {path}: {data[:150]!r}")
            return data
        except BaseException:
            connection.close()
            raise

    def request(self, route, index, user, upstream_ms=None):
        path = self.routes[route]
        headers = {"Accept-Encoding": "gzip"}
        method = "POST" if route == "chat" else "GET"
        if route == "trend":
            headers["Authorization"] = f"Bearer {self.admin}"
        if route in ("chat", "sync"):
            app = self.fixture["appId"]
            timestamp = str(int(time.time()))
            nonce = f"{self.prefix}-{index}"
            payload = "\n".join([app, timestamp, nonce, method, path.split("?")[0]]).encode()
            signature = hmac.digest(self.fixture["key"].encode(), payload, "sha256").hex()
            headers.update({"Authorization": "Bearer " + self.fixture["tokens"][user],
                            "X-App-Id": app, "X-App-Timestamp": timestamp, "X-App-Nonce": nonce,
                            "X-App-Signature": signature})
        body = None
        if route == "chat":
            headers.update({"Content-Type": "application/json", "Idempotency-Key": nonce})
            message = "Hi" if upstream_ms is None else f"Hi lyixi-mock-{index}-delay-ms={upstream_ms}"
            body = json.dumps(dict(self.chat_body, message=message))
        if route not in ("home", "products"):
            headers["Accept-Encoding"] = "identity"
        data = self.http(path, method, headers, body)
        if route in ("home", "products"):
            if not data:
                raise ValueError("empty HTML")
            return None
        result = json.loads(data)
        if result["code"] != 0:
            raise ValueError(f"code {result['code']}: {result['message']}")
        result = result["data"]
        if route == "chat" and result.get("content") != "OK":
            raise ValueError("unexpected chat content")
        if route == "models" and len(result["data"]) != 128:
            raise ValueError("unexpected catalog size")
        if route == "trend" and len(result) != 90:
            raise ValueError("unexpected trend length")
        if route != "chat":
            canonical = json.dumps(result, sort_keys=True, separators=(",", ":")).encode()
            return hashlib.sha256(canonical).hexdigest()
        return None


def cpu(pid):
    stats = Path(f"/proc/{pid}/stat").read_text().rsplit(") ", 1)[1].split()
    return (int(stats[11]) + int(stats[12])) / os.sysconf("SC_CLK_TCK")


def percentile(values, p):
    return round(values[math.ceil(p * len(values)) - 1], 1) if values else None


def host_pressure_totals():
    totals = {}
    for resource in ("cpu", "io", "memory"):
        try:
            stats = Path(f"/proc/pressure/{resource}").read_text().splitlines()
        except OSError:
            continue
        for line in stats:
            label, *fields = line.split()
            if label == "some":
                totals[resource] = int(next(field[6:] for field in fields if field.startswith("total=")))
    return totals


def read_trace(file):
    counts = collections.defaultdict(collections.Counter)
    rows = csv.DictReader(file)
    required = {"second", "method", "route", "count"}
    fields = set(rows.fieldnames or [])
    if not required <= fields <= required | {"wallet", "upstream_ms"} or len(fields) != len(rows.fieldnames):
        raise ValueError("arrival CSV requires second,method,route,count and accepts wallet,upstream_ms")
    for row in rows:
        try:
            second, count = int(row["second"]), int(row["count"])
        except (ValueError, TypeError):
            raise ValueError(f"arrival CSV line {rows.line_num} requires integer second and count") from None
        if second < 0 or count < 1 or None in row:
            raise ValueError(f"invalid arrival CSV line {rows.line_num}")
        route = TRACE_ROUTES.get((row["method"], row["route"]))
        if route is None:
            raise ValueError(f"no fixture for method and route at arrival CSV line {rows.line_num}")
        wallet = row.get("wallet") or None
        latency = row.get("upstream_ms") or None
        if (wallet is not None or latency is not None) and route != "chat":
            raise ValueError(f"AI profile is only supported for chat at arrival CSV line {rows.line_num}")
        if latency is not None:
            try:
                latency = int(latency)
            except ValueError:
                raise ValueError(f"upstream_ms must be an integer at arrival CSV line {rows.line_num}") from None
            if not 0 <= latency <= threading.TIMEOUT_MAX * 1000:
                raise ValueError(f"invalid upstream_ms at arrival CSV line {rows.line_num}")
        counts[second][(route, wallet, latency)] += count
    if not counts:
        raise ValueError("arrival CSV has no requests")
    return counts


def trace_wallets(counts):
    wallets = sorted({wallet for requests in counts.values() for _, wallet, _ in requests if wallet is not None})
    return {wallet: index for index, wallet in enumerate(wallets)}


def fixed_arrivals(rate, seconds, randomizer):
    weighted = [route for route, count in MIX.items() for _ in range(count)]
    slot = 1.0 / rate
    for index in range(rate * seconds):
        if index % len(weighted) == 0:
            randomizer.shuffle(weighted)
        yield weighted[index % len(weighted)], index * slot, slot, None, None


def trace_arrivals(counts, randomizer):
    start = min(counts)
    wallets = trace_wallets(counts)
    for second, requests in sorted(counts.items()):
        ordered = sorted(requests, key=lambda item: (item[0], item[1] or "", item[2] if item[2] is not None else -1))
        arrivals = [request for request in ordered for _ in range(requests[request])]
        randomizer.shuffle(arrivals)
        slot = 1.0 / len(arrivals)
        for index, (route, wallet, latency) in enumerate(arrivals):
            yield route, second - start + index * slot, slot, wallets.get(wallet), latency


def window(load, seconds, pids, sequence, arrivals):
    randomizer = random.Random(43923)
    inflight = threading.BoundedSemaphore(120)
    future_rows = []
    pressure_start = host_pressure_totals()
    start_unix_ms = round(time.time() * 1000)
    start, cpu_start = time.monotonic(), [cpu(pid) for pid in pids]
    provider_start = Provider.calls
    profiled_provider_start = Provider.profiled_calls
    max_dispatch_lag = 0.0
    scheduler_misses = 0

    def at_arrival(route, index, user, upstream_ms):
        dispatched = time.monotonic()
        try:
            load.request(route, index, user, upstream_ms)
            return None, dispatched, time.monotonic()
        except (OSError, ValueError, KeyError, http.client.HTTPException) as failure:
            return str(failure), dispatched, time.monotonic()
        finally:
            inflight.release()

    with concurrent.futures.ThreadPoolExecutor(120) as workers:
        for index, (route, offset, slot, wallet, upstream_ms) in enumerate(arrivals(randomizer)):
            user = randomizer.randrange(len(load.fixture["tokens"]))
            if wallet is not None:
                user = wallet
            scheduled = start + offset
            delay = scheduled - time.monotonic()
            if delay > 0:
                time.sleep(delay)
            lag = time.monotonic() - scheduled
            max_dispatch_lag = max(max_dispatch_lag, lag)
            rejection = None
            if lag >= slot:
                scheduler_misses += 1
                future = None
                rejection = "driver missed arrival slot"
            elif inflight.acquire(blocking=False):
                future = workers.submit(at_arrival, route, sequence + index, user, upstream_ms)
            else:
                future = None
                rejection = "inflight limit"
            future_rows.append((route, sequence + index, scheduled, future, rejection))
    elapsed = time.monotonic() - start
    pressure_end = host_pressure_totals()
    groups = collections.defaultdict(list)
    errors = collections.defaultdict(collections.Counter)
    ai_phases = collections.defaultdict(list)
    in_window = 0
    for route, index, scheduled, future, rejection in future_rows:
        if future is None:
            errors[route][rejection] += 1
            continue
        error, dispatched, finished = future.result()
        if error is not None:
            errors[route][error] += 1
        else:
            groups[route].append((finished - scheduled) * 1000)
            in_window += finished <= start + seconds
            if route == "chat":
                with Provider.lock:
                    timing = Provider.timings.get(index)
                if timing is not None:
                    entered, ready = timing
                    ai_phases["beforeUpstream"].append((entered - dispatched) * 1000)
                    ai_phases["upstreamWait"].append((ready - entered) * 1000)
                    ai_phases["afterUpstreamWait"].append((finished - ready) * 1000)
    out = {"offeredRps": len(future_rows) / seconds, "offeredRequests": len(future_rows),
           "windowStartUnixMs": start_unix_ms, "windowSeconds": seconds, "elapsedWithDrain": round(elapsed, 2),
           "schedulerMisses": scheduler_misses, "maxDispatchLagMs": round(max_dispatch_lag * 1000, 2),
           "completedInWindow": in_window, "providerCalls": Provider.calls - provider_start,
           "profiledProviderCalls": Provider.profiled_calls - profiled_provider_start,
           "aiPhaseLatencyMs": {phase: {"samples": len(values), "p50": percentile(sorted(values), 0.5),
                                        "p95": percentile(sorted(values), 0.95)}
                                for phase, values in ai_phases.items()},
           "hostPressureSomePct": {resource: round((total - pressure_start[resource]) / elapsed / 10_000, 1)
                                   for resource, total in pressure_end.items() if resource in pressure_start},
           "cpuSeconds": [round(cpu(pid) - initial, 2) for pid, initial in zip(pids, cpu_start)], "routes": {}}
    for route in MIX:
        latencies = sorted(groups[route])
        out["routes"][route] = {"offered": len(latencies) + sum(errors[route].values()),
                                 "ok": len(latencies), "errors": dict(errors[route]),
                                 "p50": percentile(latencies, 0.5), "p95": percentile(latencies, 0.95),
                                 "p99": percentile(latencies, 0.99),
                                 "metBudget": sum(value <= BUDGET[route] for value in latencies)}
    return out


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--wallet-count":
        with open(sys.argv[2], encoding="utf-8-sig", newline="") as file:
            print(max(16, len(trace_wallets(read_trace(file)))))
        sys.exit(0)
    port, app_pid, mysql_pid = map(int, sys.argv[1:4])
    fixture = json.loads(Path(sys.argv[4]).read_text())
    seconds = int(os.environ.get("LYIXI_PERF_WINDOW_SECONDS", "15"))
    cooldown = int(os.environ.get("LYIXI_PERF_COOLDOWN_SECONDS", "0"))
    if seconds <= 0 or cooldown < 0:
        raise ValueError("duration must be positive and cooldown must be nonnegative")
    trace_path = os.environ.get("LYIXI_PERF_TRAFFIC_CSV")
    counts = None
    if trace_path:
        if sys.argv[5:]:
            raise ValueError("omit fixed RPS arguments when using LYIXI_PERF_TRAFFIC_CSV")
        with open(trace_path, encoding="utf-8-sig", newline="") as file:
            counts = read_trace(file)
        if len(trace_wallets(counts)) > len(fixture["tokens"]):
            raise ValueError("fixture does not contain enough distinct wallets for the trace")
    with http.server.ThreadingHTTPServer(("127.0.0.1", 33394), Provider) as provider:
        threading.Thread(target=provider.serve_forever, daemon=True).start()
        load = Load(port, fixture)
        pids = [app_pid, mysql_pid]
        if counts is not None:
            seconds = max(counts) - min(counts) + 1
            print(json.dumps({"traceStartSecond": min(counts), "traceEndSecond": max(counts),
                              "tracePeakRps": max(sum(routes.values()) for routes in counts.values()),
                              "traceWallets": len(trace_wallets(counts)),
                              "latencyBudgetsMs": BUDGET}), flush=True)
            time.sleep(cooldown)
            print(json.dumps(window(load, seconds, pids, 0,
                                    lambda rng: trace_arrivals(counts, rng))), flush=True)
        else:
            reference = {route: load.request(route, index, 0) for index, route in enumerate(MIX)}
            print(json.dumps({"reference": reference, "mix": MIX, "latencyBudgetsMs": BUDGET}), flush=True)
            sequence = len(MIX)
            warmup = window(load, 8, pids, sequence, lambda rng: fixed_arrivals(12, 8, rng))
            if any(item["errors"] for item in warmup["routes"].values()):
                raise RuntimeError(warmup)
            sequence += 96
            for rate in map(int, sys.argv[5:] or ("20", "50", "90")):
                time.sleep(cooldown)
                result = window(load, seconds, pids, sequence, lambda rng: fixed_arrivals(rate, seconds, rng))
                print(json.dumps(result), flush=True)
                sequence += result["offeredRequests"]
